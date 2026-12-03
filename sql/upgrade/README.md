# 租户库结构增量升级脚本（schema 版本管理）

每个租户业务库 `sy_tenant_<code>` 与海关镜像库 `sy_mirror_<code>` 各有一张 `schema_version` 表，
由后端 `TenantSchemaUpgradeService` 自动创建并记录已执行版本。表结构变更不再需要逐库手工执行。

## 目录与命名

```text
ruoyi-backend/ruoyi-admin/src/main/resources/sql/upgrade/
├── biz/V<版本>__<说明>.sql      # 租户业务库增量（如 V1.1__add_br_xxx_table.sql）
└── mirror/V<版本>__<说明>.sql   # 海关镜像库增量（版本号独立于 biz）

sql/upgrade/                     # 本目录：根副本，供人工执行 / 审查，与 resources 同名同内容保持一致
```

- 版本号为数字段（`1.1`、`1.2`、… `1.10` 按数值排序，`1.10 > 1.9`），执行顺序 = 目标库（先 biz 后 mirror）+ 版本号升序。
- 文件名必须匹配 `V<数字段>__<说明>.sql`，不合规的文件会被忽略并在日志中告警。
- 脚本内容 UTF-8 编码。

## 执行时机

1. **应用启动自动执行**（默认开启，`application.yml` 中 `br.schema.auto-upgrade: false` 可关闭）：
   部署新版本重启后，对全部启用租户串行执行各自待升级脚本，部署即升级。
2. **平台运营后台手动触发**：租户管理页「批量升级结构」按钮（带结果展示与失败重试），
   或对单个租户点「升级」。
3. **新租户一键开通时**：初始化脚本执行完即登记基线，如有待升级脚本一并执行。

安全机制：
- Redis 锁 `br:platform:task_lock:schema_upgrade` 防并发（启动自动 / 手动批量 / 单租户互斥）。
- 逐租户异常隔离，一家失败不影响其他家；失败版本记 `success=0`，下次升级自动重试。
- 已执行版本按脚本内容 MD5 校验，脚本被改动会在日志中告警。
- 执行结果写入平台审计日志（`sys_platform_oper_log`，action=SCHEMA_UPGRADE）。

## 脚本编写要求

- **可重入**：失败重跑不产生脏数据——建表用 `CREATE TABLE IF NOT EXISTS`，
  插数据用 `WHERE NOT EXISTS` 或先 `DELETE` 后 `INSERT`（参考 `sql/br_upgrade_ent_admin_role.sql` 的写法）。
- **只向前**：不做回滚脚本；需要撤销时写一个新的反向增量。
- 不使用存储过程 / `DELIMITER`（执行器按 `;` 拆分语句）。
- 脚本头部注释注明日期、适用范围、影响表。

## 基线约定

- 基线版本 `1.0` = 业务库 `BIZ_INIT_SCRIPTS`（`TenantProvisionService`）全量脚本；
  镜像库 = `br_mirror_schema.sql`。新开通租户初始化完成即登记基线。
- **存量库首次接入本机制时**（首次启动自动升级 / 手动升级）按「已处于当前基线」补打标记，
  不重新执行初始化脚本。若个别存量库尚有未执行的存量升级脚本（如早期的
  `br_upgrade_ent_admin_role.sql`），请先人工补齐后再接入，或为差异内容编写新的 `V1.1` 增量。
