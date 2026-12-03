#!/usr/bin/env bash
# ==============================================================================
# 老客户单机版 (bonded_repair) 无损拆分迁入 SaaS 双库脚本
# 用法：
#   ./migrate-single-to-saas.sh <tenant_code> <credit_code> <tenant_name> <enterp_cd> <dump_sql_file>
# 示例：
#   ./migrate-single-to-saas.sh hntf 91460000MA5TXXXXXX "海南数字贸易科技服务有限公司" 4600AA0001 /tmp/hntf_bonded_repair.sql
# ==============================================================================
set -euo pipefail

if [ "$#" -lt 5 ]; then
  echo "用法: $0 <tenant_code> <credit_code> <tenant_name> <enterp_cd> <dump_sql_file>"
  exit 1
fi

TENANT_CODE="$1"
CREDIT_CODE="$2"
TENANT_NAME="$3"
ENTERP_CD="$4"
DUMP_FILE="$5"

BIZ_DB="sy_tenant_${TENANT_CODE}"
MIRROR_DB="sy_mirror_${TENANT_CODE}"
MIRROR_USER="ct_${TENANT_CODE}"
MYSQL_HOST="${BR_DB_HOST:-127.0.0.1}"
MYSQL_PORT="${BR_DB_PORT:-3307}"
MYSQL_ROOT_USER="${BR_DB_USERNAME:-root}"
MYSQL_ROOT_PWD="${BR_DB_PASSWORD:?请先导出环境变量 BR_DB_PASSWORD}"

MIRROR_TABLES=(epd101_data pto2_data rrd2_data mso2_data sdo2_data)

echo "[1/5] 创建目标双库: ${BIZ_DB} 与 ${MIRROR_DB}..."
MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" <<SQL
CREATE DATABASE IF NOT EXISTS \`${BIZ_DB}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS \`${MIRROR_DB}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
SQL

echo "[2/5] 将单机全量备份导入临时业务库 ${BIZ_DB}..."
MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" "${BIZ_DB}" < "${DUMP_FILE}"

echo "[3/5] 将 5 张海关镜像表从 ${BIZ_DB} 无损迁移至 ${MIRROR_DB}..."
for tbl in "${MIRROR_TABLES[@]}"; do
  MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" <<SQL
DROP TABLE IF EXISTS \`${MIRROR_DB}\`.\`${tbl}\`;
RENAME TABLE \`${BIZ_DB}\`.\`${tbl}\` TO \`${MIRROR_DB}\`.\`${tbl}\`;
SQL
done

echo "[4/5] 创建最小权限镜像库账号 ${MIRROR_USER}@%..."
MIRROR_PWD=$(tr -dc 'A-Za-z0-9' </dev/urandom | head -c 20)
MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" <<SQL
CREATE USER IF NOT EXISTS '${MIRROR_USER}'@'%' IDENTIFIED BY '${MIRROR_PWD}';
ALTER USER '${MIRROR_USER}'@'%' IDENTIFIED BY '${MIRROR_PWD}';
REVOKE ALL PRIVILEGES, GRANT OPTION FROM '${MIRROR_USER}'@'%';
GRANT SELECT, INSERT, UPDATE ON \`${MIRROR_DB}\`.* TO '${MIRROR_USER}'@'%';
FLUSH PRIVILEGES;
SQL

echo "[5/5] 注册租户至 sy_platform.sys_tenant..."
MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" sy_platform <<SQL
INSERT INTO sys_tenant (tenant_code, credit_code, tenant_name, enterp_cd, biz_db_name, mirror_db_name, status, max_users, create_by, remark)
VALUES ('${TENANT_CODE}', '${CREDIT_CODE}', '${TENANT_NAME}', '${ENTERP_CD}', '${BIZ_DB}', '${MIRROR_DB}', '0', 0, 'migrate_script', '单机版无损迁移')
ON DUPLICATE KEY UPDATE tenant_name = VALUES(tenant_name), enterp_cd = VALUES(enterp_cd);
SQL

echo "============================================================"
echo "迁移完成！"
echo "  业务库: ${BIZ_DB}"
echo "  镜像库: ${MIRROR_DB}"
echo "  镜像账号: ${MIRROR_USER} / ${MIRROR_PWD}"
echo "  提示: 请在企业本地 erp-sign-client 将 JDBC 库名改为 ${MIRROR_DB}，并更新隧道配置。"
echo "============================================================"
