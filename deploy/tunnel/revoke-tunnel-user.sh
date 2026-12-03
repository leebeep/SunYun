#!/usr/bin/env bash
# 服务端：吊销/删除某企业的 SSH 隧道账号（在该企业 ECS 上以 root 执行）
# 用法：bash revoke-tunnel-user.sh <企业标识> [--delete]
#   默认只停用（清公钥 + 锁账号），保留账号便于换机后恢复；--delete 连带删除系统与库账号
set -euo pipefail

ENT="${1:?用法: bash revoke-tunnel-user.sh <企业标识> [--delete]}"
MODE="${2:-}"
[[ "${ENT}" =~ ^[a-z0-9_]{2,20}$ ]] || { echo "企业标识只能是小写字母/数字/下划线，2~20 位" >&2; exit 1; }
[[ "$(id -u)" == 0 ]] || { echo "需要 root 执行" >&2; exit 1; }

USER_NAME="ct_${ENT}"
CONF="/etc/ssh/sshd_config.d/br-tunnel-${ENT}.conf"
KEYS="/home/${USER_NAME}/.ssh/authorized_keys"

if [[ "${MODE}" == "--delete" ]]; then
  rm -f "${CONF}"
  userdel -r -f "${USER_NAME}" 2>/dev/null || echo "系统账号 ${USER_NAME} 不存在或已删"
  echo "已删除系统账号与 sshd 片段。库账号需手动清理："
else
  : > "${KEYS}" 2>/dev/null || echo "公钥文件不存在（可能已删）"
  usermod -L "${USER_NAME}" 2>/dev/null || true
  echo "已停用 ${USER_NAME}（清公钥 + 锁账号），sshd 片段保留，换机后可复用同一账号重跑 add-tunnel-user.sh"
fi

command -v sshd >/dev/null && sshd -t
systemctl reload sshd 2>/dev/null || systemctl reload ssh 2>/dev/null || true

cat <<EOF

顺手确认隧道已断（该企业再连应报 permission denied）：
  ss -tnp | grep -c "ct_" || true

库账号回收（在 MySQL 里执行，与是否删系统账号无关，请一并做）：
  SELECT user, host FROM mysql.user WHERE user='${USER_NAME}';   -- 先看守到哪几行
  DROP USER IF EXISTS '${USER_NAME}'@'%';                        -- add-tunnel-user.sh 建的是 @'%'
  FLUSH PRIVILEGES;
EOF
