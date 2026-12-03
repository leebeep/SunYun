#!/usr/bin/env bash
# 一键部署：本地构建 → 上传 → 远端重启（在开发机上执行，需配置好到服务器的 SSH 免密）
# 用法：
#   ./deploy.sh ubuntu@8.210.12.34            # 完整部署（前端+后端）
#   ./deploy.sh ubuntu@8.210.12.34 frontend   # 仅前端
#   ./deploy.sh ubuntu@8.210.12.34 backend    # 仅后端
set -euo pipefail

SERVER="${1:?用法: ./deploy.sh <user@server> [frontend|backend]}"
TARGET="${2:-all}"
REMOTE_DIR=/opt/bonded

# ---------- 本地构建 ----------
if [[ "${TARGET}" != "backend" ]]; then
  echo "==> [1/4] 构建前端..."
  (cd "$(dirname "$0")/../ruoyi-frontend" && npm run build:prod)
fi
if [[ "${TARGET}" != "frontend" ]]; then
  echo "==> [2/4] 打包后端..."
  (cd "$(dirname "$0")/../ruoyi-backend" && mvn -DskipTests -q package -pl ruoyi-admin -am)
fi

# ---------- 上传 ----------
echo "==> [3/4] 上传到 ${SERVER}:${REMOTE_DIR} ..."
if [[ "${TARGET}" != "backend" ]]; then
  ssh "${SERVER}" "mkdir -p ${REMOTE_DIR}/dist"
  rsync -az --delete "$(dirname "$0")/../ruoyi-frontend/dist/" "${SERVER}:${REMOTE_DIR}/dist/"
fi
if [[ "${TARGET}" != "frontend" ]]; then
  ssh "${SERVER}" "mkdir -p ${REMOTE_DIR}/backend"
  scp -q "$(dirname "$0")/../ruoyi-backend/ruoyi-admin/target/ruoyi-admin.jar" "${SERVER}:${REMOTE_DIR}/backend/ruoyi-admin.jar"
fi

# ---------- 远端重启 ----------
echo "==> [4/4] 远端生效..."
if [[ "${TARGET}" != "frontend" ]]; then
  ssh "${SERVER}" "systemctl restart bonded-backend && sleep 8 && curl -sf -o /dev/null http://127.0.0.1:8080/ && echo '后端启动成功' || echo '警告：后端健康检查失败，请查看 journalctl -u bonded-backend'"
fi
ssh "${SERVER}" "nginx -t -q && systemctl reload nginx" 2>/dev/null || true

echo "部署完成：http://$(echo "${SERVER}" | cut -d@ -f2)"
