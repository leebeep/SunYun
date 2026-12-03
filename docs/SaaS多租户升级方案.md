# 隼云ERP（SunYun）SaaS 多租户升级方案

> 版本：v1.2  
> 日期：2026-12-03  
> 本项目路径：`D:\Filez\app\development\SunYun`（**所有代码、SQL、配置与文档仅在本项目内处理，严禁修改参考项目 `BondedRepair` 的任何资产**）  
> 目标规模：当前 3 家，未来 10~30 家保税维修企业

---

## 一、背景与改造目标

### 1.1 现状痛点
参考单机版（`BondedRepair`）采用 **“一企一栈”单机部署模式**（每家企业 1 台 ECS + 1 套 JVM + 1 套 MySQL/Redis），存在以下问题：
- **部署与升级繁琐**：每新增一家企业需重走整套服务器初始化、Nginx、Docker、数据库脚本流程；发版时需逐台升级。
- **硬件资源浪费**：每家企业空载即占用独立 ECS 与 ~500MB JVM 内存，10~30 家企业时基础设施与运维成本成倍放大。
- **集中管控缺失**：缺乏统一的租户启停、有效期控制、账号配额及运维看板。

### 1.2 升级目标
1. **统一部署**：1 套前端 + 1 套后端 + 1 套 Redis + 1 套 MySQL 实例承载全部 10~30 家企业，一次发版全量生效。
2. **强数据隔离**：兼顾保税维修合规与海关客户端直连安全，杜绝跨租户数据泄露与串推。
3. **平滑演进**：最大限度复用单机版已验证的 37 个 MyBatis Mapper XML 与业务逻辑，老客户（如 HNTF）数据无损迁移。
4. **平台化运营**：内置平台管理后台，支持租户一键开通（自动建库、初始化、生成海关镜像库账号）、启停与有效期管理。

---

## 二、核心架构选型：共享应用 + 租户独立库（业务/镜像双库分离）

### 2.1 为什么不选“单库 + `tenant_id`”？
1. **海关客户端硬约束**：企业本地 `erp-sign-client` 通过 SSH 隧道直连云端 MySQL 读写 5 张固定表名的镜像表（`epd101_data`、`pto2_data`、`rrd2_data`、`mso2_data`、`sdo2_data`）。MySQL 权限无法做行级隔离，共享表会导致企业间互相读取或误签对方报关单。
2. **代码改造风险高**：项目使用**原生 MyBatis**（非 MyBatis-Plus），40 张表无 `tenant_id`，且存在大量全局唯一索引和 `SELECT MAX(...)` 编号查询。全量改写 37 个 XML 的数百条 SQL，漏改一处即引发越权事故。

### 2.2 推荐架构：三层分库模型（同 MySQL 实例）

在同一个 MySQL 8.0 实例下，划分三类数据库：

```text
MySQL 8.0 实例（单实例，4C8G/8C16G 云服务器或阿里云 RDS）
├── sy_platform               # 平台管理库（仅 1 个）：租户清单、海关客户端配置、平台超管、审计日志
├── sy_tenant_<ent>           # 企业业务库（每企业 1 个，如 sy_tenant_hntf）：35 张系统+业务表
└── sy_mirror_<ent>           # 企业海关镜像库（每企业 1 个，如 sy_mirror_hntf）：仅 5 张海关镜像表
```

> **为什么推荐“业务库 + 镜像库”双库分离？**
> - **极致安全隔离**：为企业海关客户端分配的 MySQL 账号 `ct_<ent>@%` **仅授权访问 `sy_mirror_<ent>`**，对 `sy_tenant_<ent>` 零权限（连业务库名、员工表、`sys_config` 中的 RSA 私钥都完全不可见）。即使某家企业的隧道密钥或本地电脑被攻破，攻击面也被死死锁死在它自己的 5 张镜像表内，绝不影响业务库和其他企业。
> - **保留本地 ACID 事务（无分布式事务复杂度）**：因为 `sy_tenant_<ent>` 和 `sy_mirror_<ent>` 位于**同一个 MySQL 实例**，后端在审核单据并写入镜像表时，使用同一个数据库连接即可原生执行跨库本地事务（`@Transactional` 完全生效），无需引入 Seata/XA。
> - **运维与迁移友好**：单租户备份、恢复、审计、大客户迁私有化均可直接按库 `mysqldump`。

---

## 三、海关客户端接入与安全设计（专题）

### 3.1 接入拓扑
沿用已验证稳定的 **SSH 隧道 + 最小权限 MySQL 账号**方案，企业本地 `erp-sign-client` **零代码改造**：

```text
企业本地 Windows PC                              云端 SaaS 服务器
┌────────────────────────┐                      ┌───────────────────────────────────────┐
│ erp-sign-client        │                      │ OpenSSH (nologin 隧道用户 ct_<ent>)    │
│  └─ jdbc:mysql://      │   SSH 端口转发        │   PermitOpen 127.0.0.1:3307           │
│     localhost:3307/    │ ═══════════════════► │                │                      │
│     sy_mirror_<ent>    │   (独立 ed25519 密钥)  │                ▼                      │
└────────────────────────┘                      │ MySQL 8.0 (127.0.0.1:3307, 仅回环监听) │
                                                │   账号 'ct_<ent>'@'%'                  │
                                                │   仅授权 sy_mirror_<ent>.*             │
                                                │   (SELECT, INSERT, UPDATE)            │
                                                └───────────────────────────────────────┘
```

### 3.2 四重安全防线
1. **网络层**：MySQL 严格绑定 `127.0.0.1:3307`，不暴露公网端口。
2. **传输与身份层**：每家企业独立 Linux 隧道账号 `ct_<ent>` + 独立 `ed25519` 密钥，SSH 配置 `ForceCommand /usr/sbin/nologin` 与 `PermitOpen 127.0.0.1:3307`，无法登录 Shell，随时可单企业吊销（`revoke-tunnel-user.sh`）。
3. **数据库权限层**：`ct_<ent>@%` 仅对 `sy_mirror_<ent>` 下的 5 张表拥有 `SELECT, INSERT, UPDATE` 权限（无 `DELETE`/`DROP`/`ALTER`，无业务库权限，无平台库权限）。
4. **业务校验层**：后端写入镜像表时，强校验当前 `TenantContextHolder` 与目标镜像库名 `sy_mirror_<ent>` 一致，且回执轮询（`BrReceiptPollTask`）按租户逐一独立执行，彻底避免推送错乱或回执串库。

### 3.3 客户端配置变更（老客户迁移极简）
老客户（如 HNTF）只需做 2 处微小配置调整即可接入 SaaS：
1. 替换隧道一键包中的服务器 IP 与密钥（指向 SaaS 网关）。
2. `erp-sign-client` 的 JDBC URL 库名从 `bonded_repair` 改为 `sy_mirror_hntf`。

---

## 四、后端核心模块改造设计

### 4.1 平台管理库 `sy_platform` 表结构设计
新建 `sy_platform` 库，核心表：

1. **`sys_tenant`（租户主表）**
   > **编码设计原则**：`tenant_code`（租户简码）、`credit_code`（18 位统一社会信用代码）、`enterp_cd`（10 位海关企业编码）**三者分开存储、各司其职**。简码用于库名/隧道账号/Redis 前缀/日常登录；统一社会信用代码设唯一索引用于法定防重开户；登录入口同时兼容输入简码或统一社会信用代码。

   | 字段 | 类型 | 说明 |
   | :--- | :--- | :--- |
   | `tenant_id` | BIGINT PK | 主键 |
   | `tenant_code` | VARCHAR(32) UK | 租户简码（3~16 位小写字母+数字，如 `hntf`），用于库名后缀、隧道账号、Redis 前缀 |
   | `credit_code` | VARCHAR(32) UK | 18 位统一社会信用代码（法定唯一标识，防重复开户，登录兼容识别） |
   | `tenant_name` | VARCHAR(128) | 企业名称 |
   | `enterp_cd` | VARCHAR(32) | 10 位海关企业编码（初始化同步写入租户 `sys_config`） |
   | `biz_db_name` | VARCHAR(64) | 业务库名，默认 `sy_tenant_<tenant_code>` |
   | `mirror_db_name` | VARCHAR(64) | 镜像库名，默认 `sy_mirror_<tenant_code>` |
   | `status` | CHAR(1) | `0` 正常 / `1` 停用 |
   | `expire_time` | DATETIME | 到期时间（为空表示永久） |
   | `max_users` | INT | 最大用户数配额（0 不限制） |
   | `create_time` / `update_time` / `remark` | ... | 审计与备注 |

2. **`sys_tenant_customs_client`（租户海关客户端接入配置表）**
   > 集中纳管每家企业的海关客户端账号、密钥与运行状态，避免配置散落在运维文档或手工脚本中。

   | 字段 | 类型 | 说明 |
   | :--- | :--- | :--- |
   | `id` | BIGINT PK | 主键 |
   | `tenant_id` | BIGINT UK | 关联 `sys_tenant.tenant_id` |
   | `tenant_code` | VARCHAR(32) UK | 冗余租户简码 |
   | `mirror_db_name` | VARCHAR(64) | 镜像库名（`sy_mirror_<tenant_code>`） |
   | `mirror_db_user` | VARCHAR(64) | 镜像库最小权限账号（`ct_<tenant_code>`） |
   | `mirror_db_password_enc` | VARCHAR(256) | 镜像库密码（AES-256 密文存储，界面默认脱敏） |
   | `tunnel_user` | VARCHAR(64) | SSH 隧道 Linux 账号（`ct_<tenant_code>`） |
   | `tunnel_host` | VARCHAR(128) | 隧道网关地址（默认 SaaS 网关域名/IP） |
   | `tunnel_port` | INT | 隧道 SSH 端口（默认 22） |
   | `ssh_key_fingerprint` | VARCHAR(128) | `ed25519` 公钥指纹（便于核对与吊销） |
   | `tunnel_status` | CHAR(1) | `0` 未签发 / `1` 已启用 / `2` 已吊销 |
   | `last_issued_time` | DATETIME | 最近签发隧道包时间 |
   | `last_heartbeat_time` | DATETIME | 最近检测到客户端回执/采集时间（用于掉线预警） |
   | `remark` | VARCHAR(500) | 备注（如企业客户端安装主机说明、联系人） |

3. **`sys_platform_user`（平台超级管理员表）**
   - 仅用于登录平台运营后台，与各租户内的 `sys_user` 完全隔离。

### 4.2 动态数据源路由（针对 10~30 家规模的最优实现）
- **方案**：基于 `ruoyi-framework` 中的 `DynamicDataSource`（继承 `AbstractRoutingDataSource`），扩展为 `TenantRoutingDataSource`：
  - 维护 `ConcurrentHashMap<String, DataSource>`，Key 为 `platform` 或 `tenantCode`。
  - **懒加载 + 轻量级连接池**：10~30 家企业规模下，每个租户独立 DruidDataSource，配置轻量参数（`initialSize=1, minIdle=1, maxActive=10`），30 家企业总连接数上限仅 ~300（实际活跃常驻仅 30~50），MySQL 默认 `max_connections=500` 轻松承载，且完全兼容 MyBatis 与 Spring `@Transactional`。
  - **镜像库访问方式**：在 MyBatis 镜像表 Mapper XML（5 个 `*DataMapper.xml`）中，通过 `${mirrorDb}.epd101_data` 动态路由（库名严格从 `TenantContextHolder` 白名单校验获取，杜绝 SQL 注入）。这样业务 SQL 与镜像 SQL 共用同一个租户数据库连接，天然保持本地事务原子性。
- **上下文管理**：新增 `TenantContextHolder`（`ThreadLocal<TenantContext>`，包含 `tenantCode`、`bizDbName`、`mirrorDbName`、`isPlatform`）。

### 4.3 租户登录与鉴权改造
- **登录入口（统一域名 + 企业编码）**：
  - `POST /login` 的 `LoginBody` 增加 `tenantCode` 字段（后端同时兼容按 `tenant_code` 或 `credit_code` 查询）。
  - 前端登录页增加「企业编码」输入框：
    - 支持 URL 参数自动带入（如 `https://erp.xxx.com/login?tenant=hntf`），用户收藏链接后下次免输；
    - 登录成功后将 `tenantCode` 持久化到 `localStorage`，下次打开自动回填；
    - 平台管理员登录入口可通过独立路径 `/platform/login` 或特定保留编码（如 `platform`）进入。
- **校验链**：
  1. 收到登录请求 -> 切到 `sy_platform` 查询 `sys_tenant` -> 校验租户是否存在、状态是否正常、是否已过 `expire_time`。
  2. 校验通过 -> 切换到 `sy_tenant_<tenantCode>` 执行原 Spring Security 认证逻辑。
  3. 生成 JWT 时，在 Claims 和 Redis `LoginUser` 中写入 `tenantCode` 与 `isPlatform`。
- **请求过滤器（`JwtAuthenticationTokenFilter`）**：
  - 解析 Token -> 从 `LoginUser` 取出 `tenantCode` -> 校验租户实时状态（走短缓存，停用后立即生效）-> 写入 `TenantContextHolder` -> `try { filterChain.doFilter(...) } finally { TenantContextHolder.clear(); }`。

### 4.4 Redis 缓存命名空间隔离
- 改造 `CacheConstants` 与 `RedisCache`：
  - 所有租户级 Key 统一格式为 `br:{tenantCode}:{module}:{key}`：
    - `login_tokens` -> `br:{tenantCode}:login_tokens:{uuid}`
    - `sys_config` -> `br:{tenantCode}:sys_config:{configKey}`
    - `sys_dict` -> `br:{tenantCode}:sys_dict:{dictType}`
    - `pwd_err_cnt` -> `br:{tenantCode}:pwd_err_cnt:{username}`
    - `repeat_submit` -> `br:{tenantCode}:repeat_submit:{url}{token}`
  - 平台级 Key 使用 `br:platform:...`（如租户元数据缓存 `br:platform:tenant:{tenantCode}`）。
- **移除启动全局预热**：`SysConfigServiceImpl` 与 `SysDictTypeServiceImpl` 的 `@PostConstruct` 改为按租户首次访问时懒加载。
- **修复缓存清理越权**：`CacheController` 禁用租户侧的 `KEYS *` 全局清理，仅允许清理 `br:{currentTenantCode}:*`。

### 4.5 定时任务多租户化
改造 3 个 `@Scheduled` 任务（`BrPendingSyncTask`、`BrReceiptPollTask`、`CustomsQueryService`）：
- 统一封装 `TenantTaskRunner.runForAllActiveTenants(Consumer<SysTenant> action)`：
  1. 使用 Redis `setIfAbsent` 加短期分布式锁（防止未来多节点部署重复执行）。
  2. 从 `sy_platform` 查询所有 `status = '0'` 且未过期的租户列表。
  3. 遍历租户 -> 设置 `TenantContextHolder` -> `try { action.accept(tenant); } catch (Exception e) { log.error("租户[{}]任务异常", tenantCode, e); } finally { TenantContextHolder.clear(); }`。
- `CustomsQueryService` 严格从当前租户库的 `sys_config` 读取 `br.query.api.url`、`appKey`、`privateKey`，移除 `application.yml` 中的单企业兜底配置。

### 4.6 文件存储与历史安全隐患修复
1. **上传文件隔离**：`FileUploadUtils` 上传路径在 `ruoyi.profile` 下自动拼接 `/{tenantCode}/` 子目录，下载与静态资源访问校验当前登录租户归属。
2. **封堵角色越权**：修复单机版 `ent_admin`（企业管理员）可能分配平台超管（`roleId=1`）的隐患。
3. **清理硬编码**：清理前端 `DeclarePreviewDialog.vue` 中硬编码的兜底企业编码 `'4600AA0001'`；所有 SQL 初始化脚本移除硬编码的 `USE bonded_repair;`。

### 4.7 企业租户内多账号与 RBAC 体系
- **天然支持每企业多账号**：每个企业租户的独立业务库 `sy_tenant_<ent>` 完整保留了 RuoYi 的部门（`sys_dept`）、岗位（`sys_post`）、角色（`sys_role`）、菜单（`sys_menu`）与用户（`sys_user`）体系。
- **账号互不冲突**：企业管理员可按需创建多个员工账号（如企业管理员、报关员、仓管员、维修员、只读审计等）；不同企业之间**允许存在相同用户名**（如都叫 `admin` 或 `zhangsan`），登录时通过 `tenantCode + username` 唯一确定。
- **配额控制**：租户内新增用户时校验平台库 `sys_tenant.max_users`（`0` 表示不限制），超限则拦截提示。

---

## 五、数据安全与全链路防护体系

针对保税维修业务数据敏感、多企业共部署的特点，方案从 6 个层面构建纵深防御：

1. **库级物理隔离（防跨租户越权）**
   - 业务库 `sy_tenant_<ent>` + 镜像库 `sy_mirror_<ent>` 双库隔离，彻底规避“共享表漏写 `tenant_id` 导致串数据”的风险。
   - JWT Token 与 Redis 会话强绑定 `tenantCode`，每次请求由 `JwtAuthenticationTokenFilter` 校验归属，请求结束在 `finally` 中强制清理 `ThreadLocal`，杜绝线程池复用串租户。
2. **敏感凭证加密与脱敏**
   - `sys_tenant_customs_client.mirror_db_password_enc`（镜像库密码）及各租户 `sys_config` 中的海关 API `privateKey` 均使用 **AES-256 密文存储**；前端与日志默认脱敏，严禁明文落盘或打印。
3. **网络与传输安全**
   - Web 端全站强制 HTTPS（TLS 1.2+）；MySQL（3307）与 Redis（6380）严格监听 `127.0.0.1`，不对外暴露端口。
   - 海关客户端通过独立 `ed25519` 密钥 SSH 隧道接入，`nologin` + `PermitOpen` 端口白名单，支持单企业随时吊销。
4. **权限防越权与文件隔离**
   - 封堵单机版 `ent_admin` 可分配超管（`roleId=1`）的权限漏洞。
   - 禁用租户侧 `CacheController` 的全局 `KEYS *` 清理，仅允许清理本租户命名空间缓存。
   - 上传文件按 `ruoyi.profile/{tenantCode}/` 分目录存储，下载接口校验当前登录租户归属，防止通过拼接路径越权下载其他企业附件。
5. **备份、容灾与单租户恢复**
   - 升级 `deploy/backup-db.sh`：每日定时自动按库备份 `sy_platform` 与所有租户库/镜像库，并同步归档至阿里云 OSS（支持单企业独立恢复，不影响其他租户）。
   - 成长期切换至阿里云 RDS MySQL 后，具备主备高可用与任意时间点恢复（PITR）能力。
6. **全链路操作审计**
   - 租户内保留独立的 `sys_oper_log`（业务操作日志）与 `sys_logininfor`（登录日志）；平台库 `sy_platform` 单独记录平台敏感操作日志（租户开通、停用、续费、重置镜像库密码等）。

---

## 六、平台运营后台（Boss 端）功能设计

在 Vue 3 前端中新增平台管理视角（平台超管登录后展示），核心模块：

1. **租户管理（CRUD）**
   - 列表展示：企业简码、统一社会信用代码、企业名称、海关编码、状态、到期时间、用户数/配额、业务库/镜像库状态。
   - **一键开通向导**：填写企业简码、统一社会信用代码、名称、海关企业编码、到期时间、初始管理员密码 -> 后端自动执行：
     1. 创建业务库 `sy_tenant_<code>` 并执行初始化 SQL（系统表 + 业务表 + 菜单 + `sys_config` 企业基础配置 + 初始企业管理员账号）；
     2. 创建镜像库 `sy_mirror_<code>` 并执行 5 张镜像表 DDL；
     3. 创建最小权限 MySQL 账号 `ct_<code>@%`（随机强密码）并仅授予 `sy_mirror_<code>.*` 的 `SELECT, INSERT, UPDATE`；
     4. 注册 `sys_tenant` 与 `sys_tenant_customs_client` 记录并动态挂载数据源（**无需重启后端**即可立即登录使用）；
     5. 返回该企业的登录专属链接（`https://erp.xxx.com/login?tenant=<code>`）及镜像库连接信息（供运维生成隧道一键包）。
2. **租户启停与续费**
   - 一键停用/启用（即时刷新平台 Redis 缓存，停用后该企业所有在线 Token 立即失效）。
   - 修改到期时间与最大用户数配额（租户内新增用户时校验配额）。
3. **海关客户端接入与账号管理**
   - 集中维护每家企业的 `sys_tenant_customs_client` 记录（镜像库账号、脱敏密码、SSH 隧道账号与密钥指纹、状态）。
   - 支持**一键重置镜像库密码**（同步执行 MySQL `ALTER USER` 并更新密文存储）、标记隧道签发/吊销状态、一键复制 `add-tunnel-user.sh` / `make-package.sh` 运维命令。
   - **报关健康度与掉线预警**：查看各租户定时任务最近执行状态、待采集积压数及 `last_heartbeat_time`，超阈值未采集自动标红预警。

---

## 七、服务器资源规划与部署建议（10~30 家规模）

| 阶段 | 企业数 | 推荐配置 | 说明 |
| :--- | :--- | :--- | :--- |
| **初期上线** | 3~10 家 | **1 台 4C8G ECS**（系统盘 100G SSD） | Nginx + Spring Boot (`-Xmx2g`) + MySQL 8.0 (`buffer_pool=2G`) + Redis (`512M`) |
| **成长期** | 10~30 家 | **应用机 4C8G + 独立阿里云 RDS MySQL (4C8G/4C16G)** | 数据库与计算分离，RDS 自带自动备份、主备高可用与慢 SQL 监控，运维最省心 |

> **成本对比**：原“一企一栈”30 家企业需 30 台 2C4G ECS（约 60C / 120G 内存 + 30 次重复运维）；升级 SaaS 后仅需 1 套 4C8G+RDS，硬件与运维成本降低 **80% 以上**。

---

## 八、分阶段实施路线图

### 第一阶段：多租户底座改造（预计 5~7 个工作日）
- [ ] 在本项目 `SunYun` 初始化代码基线（从参考项目只读拷贝必要代码结构，严禁改动参考项目）
- [ ] 设计并创建 `sy_platform` 库及 `sys_tenant`、`sys_tenant_customs_client`、`sys_platform_user` 表
- [ ] 实现 `TenantContextHolder`、`TenantRoutingDataSource`（懒加载动态数据源）
- [ ] 改造 5 个海关镜像表 Mapper，支持动态路由到 `sy_mirror_<tenantCode>`
- [ ] 改造登录接口、JWT `LoginUser`、`JwtAuthenticationTokenFilter` 支持 `tenantCode`/`creditCode` 与状态校验
- [ ] 改造 Redis Key 命名空间隔离及 `CacheController` 权限控制
- [ ] 改造 3 个 `@Scheduled` 定时任务实现多租户轮询 + 分布式锁
- [ ] 改造文件上传目录隔离 + 修复 `ent_admin` 越权隐患 + 清理前端硬编码

### 第二阶段：平台运营后台与一键开通（预计 4~5 个工作日）
- [ ] 后端实现租户一键开通引擎（自动建双库、跑初始化 SQL、建最小权限镜像账号、AES-256 加密入库、热注册数据源）
- [ ] 后端实现平台超管登录、租户 CRUD、启停/续费、用户配额校验、海关客户端配置管理与掉线预警接口
- [ ] 前端改造登录页（企业编码/统一社会信用代码输入 + URL `?tenant=` 自动带入 + 本地记忆）
- [ ] 前端开发平台运营后台页面（租户管理、一键开通向导、海关客户端账号管理与健康度看板）

### 第三阶段：联调测试、老客户迁移与上线（预计 2~3 个工作日）
- [ ] 多租户隔离专项测试（并发跨租户读写、缓存隔离、定时任务隔离、隧道账号越权测试）
- [ ] 编写老客户迁移脚本（以 HNTF 为例：单库数据拆分导入 `sy_tenant_hntf` + `sy_mirror_hntf`）
- [ ] 调整 `deploy/tunnel/add-tunnel-user.sh`，将授权目标库改为 `sy_mirror_<ent>.*`
- [ ] 灰度切换现有 3 家企业，验证报关全流程与回执同步

---

## 九、风险与注意事项

1. **数据库结构升级（DDL 同步）**：未来业务迭代新增字段或表时，需同步执行到所有租户库。建议在平台后台或脚本中提供**“批量 DDL 升级工具”**（遍历 `sys_tenant` 依次执行 SQL 并记录版本表 `br_schema_version`，失败自动告警）。
2. **老客户数据迁移**：HNTF 等现有单机客户迁移时，需短暂停机（约 10 分钟），将原 `bonded_repair` 中的 35 张业务表导入 `sy_tenant_hntf`，5 张镜像表导入 `sy_mirror_hntf`，并通知企业更新本地隧道包和 JDBC 库名。
3. **跨库 SQL 规范**：后续新开发的业务 Mapper 严禁硬编码库名；除 5 个镜像表 Mapper 通过统一的 `${mirrorDb}` 变量访问镜像库外，其余业务 SQL 均默认操作当前租户业务库。
