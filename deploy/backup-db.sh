#!/usr/bin/env bash
# 数据库备份（在云服务器上执行）：每日全量 mysqldump | gzip，盘内保留 7 份，可选推一份到本企业 OSS
# 计划任务（crontab -e）：30 18 * * * bash /opt/bonded/deploy/backup-db.sh >> /data/backup/backup.log 2>&1
#   用 bash 起而非依赖执行位：制品经 git/OSS 上传后是 644，写成可执行调用会 permission denied，
#   而 cron 的失败只落进 backup.log，等于天天没备份还不报错
#   收工后跑，把当天申报与回执一起带上；低写入系统每日一次足够，加频率只会成倍复制同一份数据
# 注意：备份目录与数据库在同一块系统盘，本脚本只是"盘内副本"。
#   离机副本靠本企业 OSS（下面 OSS_* 配置）+ ECS 快照（§2.1）+ 季度演练时人工归档到运维机（§6.3）
# 企业差异写在同目录 backup.conf（不入库，每台各一份）：OSS_BUCKET / OSS_ENDPOINT / OSS_PREFIX
set -euo pipefail

# 企业差异写 backup.conf（不入库，每台一份），下面的默认值都能被它覆盖
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
[[ -f "${SCRIPT_DIR}/backup.conf" ]] && source "${SCRIPT_DIR}/backup.conf"

BACKUP_DIR="${BACKUP_DIR:-/data/backup}"
KEEP_DAYS="${KEEP_DAYS:-7}"
CONTAINER="${CONTAINER:-br-mysql}"
MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASS="${MYSQL_PASS:-br_root_2026}"   # 生产改密码后同步写进 backup.conf，不要改本文件
DB="${DB:-bonded_repair}"
MIN_SIZE_KB="${MIN_SIZE_KB:-8}"            # 绝对下限，只拦"空 gz"；真正的截断靠下面的相对阈值

# ---- 离机副本：本企业自购 OSS（不配就跳过，只留盘内副本）----
# bucket 由该企业自己账号下的 OSS 出，必须与本机 ECS 同地域，否则只能走公网 Endpoint 并产生流量费
# 凭据优先用 ECS 实例 RAM 角色（AK/SK 不落盘）；跨账号场景在企业 bucket 上配 Bucket Policy，别发长期 AK 给运维
OSS_BUCKET="${OSS_BUCKET:-}"
OSS_ENDPOINT="${OSS_ENDPOINT:-}"
OSS_PREFIX="${OSS_PREFIX:-${DB}}"   # 对象键前缀，默认按库名归档
OSSUTIL="${OSSUTIL:-ossutil}"

# 只排"运行日志"与可重建物。以下看似日志但属业务凭据，绝不排除：
#   br_declare_log（uuid/result_status/receipt_history 回执链，海关对账唯一凭据）
#   epd101_data/pto2_data/rrd2_data/mso2_data/sdo2_data（申报记录本体）
#   sys_config（含加签 RSA 私钥）、br_customs_dict（关务字典）
IGNORE_TABLES=(sys_oper_log sys_logininfor sys_job_log gen_table gen_table_column)

mkdir -p "${BACKUP_DIR}"
STAMP=$(date +%Y%m%d_%H%M%S)
FILE="${BACKUP_DIR}/${DB}_${STAMP}.sql.gz"
TMP="${FILE}.part"

cleanup() { rm -f "${TMP}"; echo "[$(date '+%F %T')] 备份失败，已清理临时文件（生产库未被改动）"; }
trap cleanup ERR

# ---- 守卫 1：剩余空间。写满盘会让 MySQL 直接中断申报链路，比页面打不开麻烦得多 ----
DB_SIZE_MB=$(docker exec -e MYSQL_PWD="${MYSQL_PASS}" "${CONTAINER}" mysql -u"${MYSQL_USER}" -N -s -e \
  "SELECT COALESCE(CEIL(SUM(data_length+index_length)/1024/1024),0) FROM information_schema.tables WHERE table_schema='${DB}';" 2>/dev/null || echo 0)
NEED_KB=$(( (DB_SIZE_MB + 1) * 1024 * 2 ))
FREE_KB=$(df -Pk "${BACKUP_DIR}" | awk 'NR==2 {print $4}')
if (( FREE_KB < NEED_KB )); then
  echo "[$(date '+%F %T')] 剩余空间不足：${FREE_KB}KB < 预估需要 ${NEED_KB}KB（库约 ${DB_SIZE_MB}MB）——先清理再备份" >&2
  exit 1
fi

# ---- 导出 ----
IGNORE_ARGS=()
for t in "${IGNORE_TABLES[@]}"; do IGNORE_ARGS+=(--ignore-table="${DB}.${t}"); done

docker exec -e MYSQL_PWD="${MYSQL_PASS}" "${CONTAINER}" mysqldump -u"${MYSQL_USER}" \
    --default-character-set=utf8mb4 --single-transaction --routines --triggers \
    --no-tablespaces "${IGNORE_ARGS[@]}" \
    "${DB}" | gzip > "${TMP}"

# ---- 守卫 2：产物自证。gzip 能打开、dump 自己写了收尾行、体积合理，三条全过才算成功 ----
gzip -t "${TMP}"
# 先让 tail 读完整个流再判断：直接 grep -q 会提前关管道，pipefail 下 SIGPIPE 会把好备份误判成失败
LAST_LINES=$(gunzip -c "${TMP}" | tail -n 5)
echo "${LAST_LINES}" | grep -q "Dump completed"
SIZE_KB=$(du -k "${TMP}" | cut -f1)
# 基准取"上一次成功备份"，不能取 InnoDB 物理占用：data_length 含空页与索引碎片，
# 2MB 物理可能只导出 24KB 逻辑内容，按物理量算会让小库天天误报
LAST_GOOD=$(ls -1t "${BACKUP_DIR}/${DB}_"*.sql.gz 2>/dev/null | head -1 || true)
EXPECT_MIN_KB=${MIN_SIZE_KB}
if [[ -n "${LAST_GOOD}" ]]; then
  EXPECT_MIN_KB=$(( $(du -k "${LAST_GOOD}" | cut -f1) / 2 ))
  (( EXPECT_MIN_KB < MIN_SIZE_KB )) && EXPECT_MIN_KB=${MIN_SIZE_KB}
fi
if (( SIZE_KB < EXPECT_MIN_KB )); then
  # 只告警不拒收：真正的截断由上面的 "Dump completed" 尾行判定把关。
  # 拒收会让"数据被清空/大幅归档"这种合法变小变成天天没备份，反而更危险
  echo "[$(date '+%F %T')] 警告：产物 ${SIZE_KB}KB 不足上次成功备份的一半（${EXPECT_MIN_KB}KB），请人工确认是删数据还是导出异常" >&2
fi

mv "${TMP}" "${FILE}"
find "${BACKUP_DIR}" -name "${DB}_*.sql.gz" -mtime +"${KEEP_DAYS}" -delete

# ---- 离机副本：推一份到本企业 OSS ----
# 只上传、绝不删 OSS 上的历史文件：上面的 KEEP_DAYS 只清盘内目录。留存与转归档由 bucket 生命周期规则负责，
# 这样将来谁把 KEEP_DAYS 改小或脚本出 bug，也不会顺手清掉唯一的机外副本
OSS_NOTE="未配置 OSS（仅盘内副本）"
if [[ -n "${OSS_BUCKET}" && -z "${OSS_ENDPOINT}" ]] || [[ -z "${OSS_BUCKET}" && -n "${OSS_ENDPOINT}" ]]; then
  # 只填一半时绝不能静默跳过：那正好是"日志里天天报成功、其实从没离机"的形态
  OSS_NOTE="警告：OSS 配置不完整（bucket=${OSS_BUCKET:-空} endpoint=${OSS_ENDPOINT:-空}），本次未推送"
elif [[ -n "${OSS_BUCKET}" && -n "${OSS_ENDPOINT}" ]]; then
  OSS_KEY="oss://${OSS_BUCKET}/${OSS_PREFIX}/${DB}_${STAMP}.sql.gz"
  LOCAL_BYTES=$(stat -c %s "${FILE}")
  if "${OSSUTIL}" cp -f --endpoint="${OSS_ENDPOINT}" "${FILE}" "${OSS_KEY}" >/dev/null 2>&1; then
    REMOTE_BYTES=$("${OSSUTIL}" stat --endpoint="${OSS_ENDPOINT}" "${OSS_KEY}" 2>/dev/null | grep -i 'Content-Length' | tr -dc '0-9' || true)
    if [[ "${REMOTE_BYTES}" == "${LOCAL_BYTES}" ]]; then
      OSS_NOTE="已推送 ${OSS_KEY}（${LOCAL_BYTES}B 与本地一致）"
    else
      OSS_NOTE="警告：OSS 上对象大小 ${REMOTE_BYTES:-读不到} 与本地 ${LOCAL_BYTES} 不一致，请人工确认"
    fi
  else
    OSS_NOTE="警告：OSS 推送失败（盘内副本仍可用）。连续两天这条要查凭据/生命周期/流量，别当成网络抖动"
  fi
fi

echo "[$(date '+%F %T')] 备份成功：${FILE}（${SIZE_KB}KB，库约 ${DB_SIZE_MB}MB，已排除 ${#IGNORE_TABLES[@]} 张运行日志表；该盘剩余 $((FREE_KB / 1024))MB）"
echo "[$(date '+%F %T')] 离机副本：${OSS_NOTE}"
