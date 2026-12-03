#!/usr/bin/env bash
# 服务端：为某企业创建 SSH 隧道专用账号（在该企业 ECS 上以 root 执行）
# 用法：bash add-tunnel-user.sh <企业标识> <公钥文件或公钥串> [转发端口]
#   例：bash add-tunnel-user.sh acme /tmp/br-tunnel-acme.pub 3307
# 账号只能把连接转发到本机 127.0.0.1:<端口>，没有 shell、不能用密码登录；吊销见 revoke-tunnel-user.sh
set -euo pipefail

ENT="${1:?用法: bash add-tunnel-user.sh <企业标识> <公钥> [端口]}"
KEYSRC="${2:?缺少公钥（文件路径或一整行 ssh-ed25519 ...）}"
TUNNEL_PORT="${3:-3307}"

# 企业标识会进用户名和文件名，先卡死字符集，杜绝 "acme; rm -rf" 这类输入
[[ "${ENT}" =~ ^[a-z0-9_]{2,20}$ ]] || { echo "企业标识只能是小写字母/数字/下划线，2~20 位" >&2; exit 1; }
[[ "${TUNNEL_PORT}" =~ ^[0-9]{2,5}$ ]] && (( TUNNEL_PORT >= 22 && TUNNEL_PORT <= 65535 )) || { echo "端口非法（1~65535）" >&2; exit 1; }
[[ "$(id -u)" == 0 ]] || { echo "需要 root 执行" >&2; exit 1; }

USER_NAME="ct_${ENT}"
CONF="/etc/ssh/sshd_config.d/br-tunnel-${ENT}.conf"

if [[ -f "${KEYSRC}" ]]; then PUBKEY=$(cat "${KEYSRC}"); else PUBKEY="${KEYSRC}"; fi
case "${PUBKEY}" in
  ssh-*|ecdsa-*|sk-*) : ;;
  *) echo "公钥内容不认识（应以 ssh-ed25519/ssh-rsa 开头，且为一整行）" >&2; exit 1 ;;
esac

# ---- 账号：nologin shell，不建密码 ----
if id "${USER_NAME}" >/dev/null 2>&1; then
  echo "账号 ${USER_NAME} 已存在，只更新公钥"
else
  useradd -m -s /usr/sbin/nologin "${USER_NAME}"
fi

install -d -m 700 -o "${USER_NAME}" -g "${USER_NAME}" "/home/${USER_NAME}/.ssh"
printf '%s\n' "${PUBKEY}" > "/home/${USER_NAME}/.ssh/authorized_keys"
chmod 600 "/home/${USER_NAME}/.ssh/authorized_keys"
chown "${USER_NAME}:${USER_NAME}" "/home/${USER_NAME}/.ssh/authorized_keys"

# ---- sshd 片段：把该账号锁死在一条转发上 ----
# 带 Match 的片段必须位于所有全局项之后；sshd 的 Include 默认在文件开头，故 conf.d 方式安全
if ! grep -qiE '^[[:space:]]*Include[[:space:]]+/etc/ssh/sshd_config\.d/\*\.conf' /etc/ssh/sshd_config; then
  echo "警告：/etc/ssh/sshd_config 未 Include sshd_config.d，片段不会生效。" >&2
  echo "     请手动把下面这段贴进 sshd_config 末尾（Match 之后不能再有全局项）再 reload：" >&2
else
  echo "已写入 ${CONF}"
fi

cat > "${CONF}.tmp" <<EOF
# 保税维修平台客户端隧道账号（${USER_NAME}），由 add-tunnel-user.sh 生成，勿手工编辑
Match User ${USER_NAME}
    PermitOpen 127.0.0.1:${TUNNEL_PORT}
    ForceCommand /usr/sbin/nologin
    AllowTcpForwarding yes
    PermitTTY no
    PasswordAuthentication no
    KbdInteractiveAuthentication no
    X11Forwarding no
EOF

if [[ -f "${CONF}" ]] && cmp -s "${CONF}.tmp" "${CONF}"; then
  rm -f "${CONF}.tmp"
  echo "sshd 配置无变化"
else
  mv "${CONF}.tmp" "${CONF}"
  # 先校验再 reload：片段写坏会让 sshd 起不来，别拿当前会话赌
  if ! sshd -t; then
    echo "sshd -t 校验失败，已保留新文件但未 reload。请修 ${CONF} 后再执行 systemctl reload sshd" >&2
    exit 1
  fi
  systemctl reload sshd 2>/dev/null || systemctl reload ssh
  echo "sshd 已 reload（当前连接不会断）"
fi

FPR=$(printf '%s' "${PUBKEY}" | ssh-keygen -lf - | awk '{print $2}')
cat <<EOF

完成。接下来两步：

1) 建库账号。**host 用 '%'，不是 127.0.0.1**：3307 是 compose 用 docker-proxy 发布的端口，
   隧道落到宿主回环后，库侧看到的来源是容器网段的网关 IP（实测 172.18.0.1），
   绑 127.0.0.1 的账号永远匹配不上，报的是 1045 using password: YES——看起来像密码错，其实是 host 不匹配。
   真正的边界不在 host 列，而在「MySQL 只监听 127.0.0.1:3307 + 安全组没有 3307 + 本账号 PermitOpen 只放行这一个端口」。
   端口只在回环上是 §6.4 的常规检查项，一旦哪天改成对内网/公网发布，这个账号会跟着变可达，届时要重新收紧。
   密码在企业机上现生成、只落 0600 文件，不要贴进聊天或工单：
     install -d -m 700 /opt/bonded/tunnel
     tr -dc 'A-Za-z0-9' </dev/urandom | head -c 24 >/opt/bonded/tunnel/${USER_NAME}-db.pass && chmod 600 /opt/bonded/tunnel/${USER_NAME}-db.pass
     PW=\$(cat /opt/bonded/tunnel/${USER_NAME}-db.pass)
     docker exec -i -e MYSQL_PWD='<root密码>' br-mysql mysql -uroot <<SQL
   CREATE USER IF NOT EXISTS '${USER_NAME}'@'%' IDENTIFIED BY '\${PW}';
   GRANT SELECT, INSERT, UPDATE ON sy_mirror_${ENT}.epd101_data TO '${USER_NAME}'@'%';
   GRANT SELECT, INSERT, UPDATE ON sy_mirror_${ENT}.pto2_data  TO '${USER_NAME}'@'%';
   GRANT SELECT, INSERT, UPDATE ON sy_mirror_${ENT}.rrd2_data  TO '${USER_NAME}'@'%';
   GRANT SELECT, INSERT, UPDATE ON sy_mirror_${ENT}.mso2_data  TO '${USER_NAME}'@'%';
   GRANT SELECT, INSERT, UPDATE ON sy_mirror_${ENT}.sdo2_data  TO '${USER_NAME}'@'%';
   SQL
   建完立刻验两件事（客户端装好前就能验，别等企业反馈）。**必须在宿主回环上验**：
   在容器里跑 mysql -h127.0.0.1 -P3307 是假失败（容器内没有 3307），用 --network host 起临时客户端才还原隧道视角：
     docker run --rm --network host -e MYSQL_PWD="\$PW" --entrypoint mysql mysql:8.0 \\
       -h127.0.0.1 -P3307 -u${USER_NAME} -N -e 'SELECT CURRENT_USER(); SHOW TABLES;' sy_mirror_${ENT}
   CURRENT_USER() 必须是 ${USER_NAME}@%（若出现别的 host，说明链路形态变了，回来改这份脚本）；
   SHOW TABLES 必须只有上面那 5 张，出现第 6 张即权限写宽了。

2) 公钥指纹记进台账（部署手册 §6.1）：${FPR}
   本机还要放行：安全组无需新增端口（22 已对运维开放，隧道复用同一端口）。
EOF
