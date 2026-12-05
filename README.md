# 隼云ERP

保税维修业务企业侧管理平台（海关特殊监管区域内、区外企业均可开展）：物料备案、出入库、维修工单、库存台账与海关联网申报（数据采集传输）一站式管理。

```
物料备案 ──► 入库 ──► 工单发料 ──► 维修 ──► 工单收料 ──► 出库
（五类单证审核通过即生成海关申报镜像数据，由外部客户端采集传输并写回回执）
```

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 17 · Spring Boot 4.1.2 · MyBatis · Redis ·（RuoYi-Vue 3.9.2 框架） |
| 前端 | Vue 3.5 · Vite 6 · Element Plus 2.14 · ECharts 6 ·（RuoYi-Vue3 模板） |
| 基础设施 | MySQL 8.0（Docker，主机端口 3308）· Redis 7（Docker，主机端口 6381） |

## 目录结构

```
├── docker-compose.yml        # MySQL(3308)/Redis(6381) 容器编排
├── deploy/                   # 云服务器部署（阿里云/腾讯云）：指南、nginx/systemd/备份/一键部署脚本
├── sql/                      # 业务库脚本：镜像表(5类报文) + 业务表 + 菜单 + 参数 + 组织机构
├── ruoyi-backend/            # 后端（Maven 多模块，业务代码在 ruoyi-admin）
├── ruoyi-frontend/           # 前端（业务页面在 src/views/bonded）
└── docs/                     # manual（企业 SOP + 实拍截图）、prototype（原型）、SaaS多租户升级方案
```

## 快速开始

本地开发三步：`docker compose up -d` → 按序初始化数据库 → 启动前后端（推荐直接运行 `start-all.ps1` 一键启动，自动起容器/后端(8080)/前端(80)并等待就绪）。

登录页需填三个字段：**企业编码**（租户简码或 18 位统一社会信用代码；平台管理员填 `platform`）、**用户名**、**密码**，外加算术验证码。

### 登录账号（本地开发库，全部 `admin123`）

| 企业编码 | 用户名 | 角色/可见菜单 |
|---|---|---|
| `platform` | `platform_admin` | 平台超管：SaaS 平台运营（企业租户管理、海关客户端管理），首页为全平台运营看板 |
| `demo1` | `admin` | 租户系统管理员：全部业务权限 |
| `demo1` | `manager` | 仓储经理：仅维修管理菜单 |
| `demo1` | `entadmin` | 企业管理员：维修管理 + 用户/角色/岗位管理（自助开账号） |
| `hntf` | `admin` / `manager` / `entadmin` | 第二个演示租户，账号结构与 demo1 相同 |

> 首页区分身份：平台管理员看到全平台运营看板（租户数、用户数、单量趋势、海关客户端状态）；企业账号首页顶部展示本企业信息核实卡（企业名称、统一社会信用代码、海关企业代码、有效期等），请核对其与开户资料一致。

云服务器（阿里云/腾讯云）生产部署：使用一键部署脚本 **`deploy/deploy.sh`**（自动执行前端 `build:prod` 并 rsync 同步 `dist/`），配套配置在 `deploy/` 目录（`docker-compose.prod.yml`、`nginx-bonded.conf`、`bonded-backend.service`、数据库备份/恢复脚本）。跨租户数据升级见 **[docs/SaaS多租户升级方案.md](docs/SaaS多租户升级方案.md)**。

## 文档索引

| 文档 | 内容 |
|---|---|
| [docs/manual/企业-系统使用SOP.md](docs/manual/企业-系统使用SOP.md) | 企业侧操作教程：跟一票保税维修业务走完八步（备案→入库→工单→发料→收料→出库→回执→库存结清），含开账号准备、每步系统实拍截图与自检点，附参数、导入导出、异常速查 |
| [docs/manual/企业-海关客户端机接入指南.md](docs/manual/企业-海关客户端机接入指南.md) | 海关客户端传输程序的安装与回写配置 |
| [docs/SaaS多租户升级方案.md](docs/SaaS多租户升级方案.md) | 单租户到 SaaS 多租户的架构升级方案（含租户库拆分与迁移脚本说明） |
| [docs/prototype/平台企业数据查看原型.html](docs/prototype/平台企业数据查看原型.html) | 平台运营后台的静态交互原型 |
