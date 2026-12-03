#!/usr/bin/env bash
# 数据库恢复（在云服务器上执行）：默认导入临时库做校验，不碰生产库
# 用法：
#   ./restore-db.sh /data/backup/bonded_repair_20261201_183000.sql.gz        # 校验模式（安全）
#   ./restore-db.sh <文件> --prod                                           # 覆盖生产库，需二次确认
# 校验模式跑完会打印关键表行数，用来判断"这份备份到底有没有我要找的那张单"
set -euo pipefail

CONTAINER=br-mysql
MYSQL_USER=root
MYSQL_PASS=br_root_2026          # 与 backup-db.sh 保持一致
PROD_DB=bonded_repair
CHECK_DB=bonded_repair_check
BACKUP_DIR=/data/backup
# 恢复后必须抽查的表：申报链路与回执凭据，行数对不上说明备份点选错或备份不全
KEY_TABLES=(br_material br_work_order br_inbound br_outbound br_issue br_receive
            br_stock_ledger br_declare_log sdo2_data epd101_data sys_config)

FILE="${1:?用法: ./restore-db.sh <备份文件> [--prod]}"
MODE="${2:-check}"
[[ -f "${FILE}" ]] || { echo "文件不存在：${FILE}"; exit 1; }

# ---- 导入前先自证，别把坏文件喂进数据库 ----
gzip -t "${FILE}"
LAST_LINES=$(gunzip -c "${FILE}" | tail -n 5 | tr -d '\0')
echo "${LAST_LINES}" | grep -q "Dump completed" || { echo "备份缺少 mysqldump 收尾行，判定为不完整，拒绝导入"; exit 1; }
echo "[$(date '+%F %T')] 备份文件校验通过：${FILE}（$(du -h "${FILE}" | cut -f1)）"

M() { docker exec -i -e MYSQL_PWD="${MYSQL_PASS}" "${CONTAINER}" mysql -u"${MYSQL_USER}" --default-character-set=utf8mb4 "$@"; }

report() {
  local db="$1"
  echo "--- ${db} 关键表行数 ---"
  for t in "${KEY_TABLES[@]}"; do
    n=$(M -N -s -e "SELECT COUNT(*) FROM \`${db}\`.\`${t}\`;" 2>/dev/null || echo "表缺失")
    printf "  %-18s %s\n" "${t}" "${n}"
  done
}

if [[ "${MODE}" == "--prod" ]]; then
  echo "警告：将用 ${FILE} 覆盖生产库 ${PROD_DB}，当前数据会全部消失。"
  read -r -p "确认继续？输入 RESTORE 两个词：" ANSWER
  [[ "${ANSWER}" == "RESTORE" ]] || { echo "已取消"; exit 1; }
  # 覆盖前先备一份当前的，恢复错了还能退回去
  mkdir -p "${BACKUP_DIR}"
  SAFETY="${BACKUP_DIR}/pre_restore_${PROD_DB}_$(date +%Y%m%d_%H%M%S).sql.gz"
  echo "[$(date '+%F %T')] 先给当前生产库留一份：${SAFETY}"
  docker exec -e MYSQL_PWD="${MYSQL_PASS}" "${CONTAINER}" mysqldump -u"${MYSQL_USER}" \
      --default-character-set=utf8mb4 --single-transaction --routines --triggers --no-tablespaces \
      "${PROD_DB}" | gzip > "${SAFETY}"
  M -e "DROP DATABASE IF EXISTS \`${PROD_DB}\`; CREATE DATABASE \`${PROD_DB}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
else
  M -e "DROP DATABASE IF EXISTS \`${CHECK_DB}\`; CREATE DATABASE \`${CHECK_DB}\` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
fi

TARGET_DB=$([[ "${MODE}" == "--prod" ]] && echo "${PROD_DB}" || echo "${CHECK_DB}")
echo "[$(date '+%F %T')] 导入到 ${TARGET_DB} ..."
# dump 里没有 USE/CREATE DATABASE，必须显式带库名，否则 ERROR 1046 No database selected
gunzip -c "${FILE}" | M "${TARGET_DB}"
report "${TARGET_DB}"

if [[ "${TARGET_DB}" == "${CHECK_DB}" ]]; then
  echo "校验完清理临时库："
  echo "  docker exec -i -e MYSQL_PWD=<ROOT密码> ${CONTAINER} mysql -u${MYSQL_USER} -e \"DROP DATABASE ${CHECK_DB};\""
  echo "或整栈演练恢复：docker compose -f docker-compose.prod.yml down && up -d 后按本脚本 --prod 恢复"
fi
echo "[$(date '+%F %T')] 恢复流程结束，请把耗时记进 SOP §6.1 台账（这就是 RTO）"
