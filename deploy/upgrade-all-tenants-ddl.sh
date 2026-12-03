#!/usr/bin/env bash
# ==============================================================================
# 多租户批量 DDL 升级脚本：遍历 sy_platform.sys_tenant，向所有业务库执行升级 SQL
# 用法：
#   BR_DB_PASSWORD=xxx ./upgrade-all-tenants-ddl.sh /path/to/upgrade_v1.3.sql
# ==============================================================================
set -euo pipefail

if [ "$#" -lt 1 ]; then
  echo "用法: $0 <upgrade_sql_file>"
  exit 1
fi

SQL_FILE="$1"
MYSQL_HOST="${BR_DB_HOST:-127.0.0.1}"
MYSQL_PORT="${BR_DB_PORT:-3307}"
MYSQL_ROOT_USER="${BR_DB_USERNAME:-root}"
MYSQL_ROOT_PWD="${BR_DB_PASSWORD:?请先导出环境变量 BR_DB_PASSWORD}"

if [ ! -f "${SQL_FILE}" ]; then
  echo "错误: SQL 文件不存在: ${SQL_FILE}"
  exit 1
fi

DBS=$(MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" -N -e "SELECT biz_db_name FROM sy_platform.sys_tenant ORDER BY tenant_id ASC;")

if [ -z "${DBS}" ]; then
  echo "未发现任何租户库，跳过。"
  exit 0
fi

FAILED=0
for db in ${DBS}; do
  echo -n "正在升级租户库 [${db}] ... "
  if MYSQL_PWD="${MYSQL_ROOT_PWD}" mysql -h"${MYSQL_HOST}" -P"${MYSQL_PORT}" -u"${MYSQL_ROOT_USER}" "${db}" < "${SQL_FILE}"; then
    echo "OK"
  else
    echo "FAILED"
    FAILED=$((FAILED + 1))
  fi
done

echo "批量升级完成，失败数: ${FAILED}"
exit "${FAILED}"
