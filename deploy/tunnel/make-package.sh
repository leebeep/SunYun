#!/usr/bin/env bash
# 运维机执行：一键生成某企业的隧道接入包（含新生成的密钥对）
# 用法：bash make-package.sh <企业标识> <服务器EIP或域名> [服务端端口] [本机端口] [SSH端口]
#   例：bash make-package.sh acme 47.98.1.2 3307 3307
#   SSH 端口默认 22；企业网络屏蔽出向 22 时改成品远端已放行的端口（部署手册 §2.5）
# 产物：dist/br-tunnel-<企业>-<日期>.zip  → 交给企业侧双击安装
#       dist/keys/br-tunnel-<企业>-<日期>.pub → 上传到该企业服务器建账号
# dist/ 已在 .gitignore 里，私钥不入库
set -euo pipefail

ENT="${1:?用法: bash make-package.sh <企业标识> <服务器地址> [服务端端口] [本机端口] [SSH端口]}"
SERVER="${2:?缺少服务器地址（EIP 或域名）}"
RPORT="${3:-3307}"
LPORT="${4:-3307}"
SPORT="${5:-22}"
[[ "${ENT}" =~ ^[a-z0-9_]{2,20}$ ]] || { echo "企业标识只能是小写字母/数字/下划线，2~20 位" >&2; exit 1; }
[[ "${SERVER}" =~ ^[A-Za-z0-9._-]+$ ]] || { echo "服务器地址含非法字符" >&2; exit 1; }
[[ "${RPORT}" =~ ^[0-9]{2,5}$ && "${LPORT}" =~ ^[0-9]{2,5}$ && "${SPORT}" =~ ^[0-9]{2,5}$ ]] || { echo "端口非法" >&2; exit 1; }
for p in "${RPORT}" "${LPORT}" "${SPORT}"; do (( p >= 1 && p <= 65535 )) || { echo "端口 $p 超出 1~65535" >&2; exit 1; }; done

SRC="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
STAMP=$(date +%Y%m%d)
NAME="br-tunnel-${ENT}-${STAMP}"
BUILD="${SRC}/dist/${NAME}"
PUB_STORE="${SRC}/dist/keys"
PUBFILE="${PUB_STORE}/${NAME}.pub"
ZIP="${SRC}/dist/${NAME}.zip"

rm -rf "${BUILD}" "${ZIP}"
mkdir -p "${BUILD}" "${PUB_STORE}"
cp "${SRC}/client/tunnel.ps1" "${SRC}/client/README.txt" "${BUILD}/"
# install.ps1 里的任务名带企业标识，同样要过一遍替换
sed -e "s/__BR_ENT__/${ENT}/" "${SRC}/client/install.ps1" > "${BUILD}/install.ps1"
sed -e "s/__BR_SERVER__/${SERVER}/" -e "s/__BR_ENT__/${ENT}/" \
    -e "s/__BR_SPORT__/${SPORT}/" \
    -e "s/__BR_RPORT__/${RPORT}/" -e "s/__BR_LPORT__/${LPORT}/" \
    "${SRC}/client/config.txt.tmpl" > "${BUILD}/config.txt"

# 每企业一把新钥匙；ed25519 短、快，Windows OpenSSH 客户端原生支持
ssh-keygen -t ed25519 -N '' -C "${NAME}" -f "${BUILD}/id_br_tunnel" -q
mv "${BUILD}/id_br_tunnel.pub" "${PUBFILE}"   # 包内只留私钥，公钥交给服务端

if command -v zip >/dev/null 2>&1; then
  (cd "${BUILD}" && zip -q -r "${ZIP}" .)
else
  WBUILD="${BUILD}"; WZIP="${ZIP}"
  command -v cygpath >/dev/null 2>&1 && { WBUILD=$(cygpath -w "${BUILD}"); WZIP=$(cygpath -w "${ZIP}"); }
  powershell.exe -NoProfile -Command "Compress-Archive -Path '${WBUILD}\*' -DestinationPath '${WZIP}' -Force" >/dev/null
fi
rm -rf "${BUILD}"

cat <<EOF
包已生成：${ZIP}
公钥文件：${PUBFILE}
公钥指纹：$(ssh-keygen -lf "${PUBFILE}" | awk '{print $2}')   ← 记入台账（§6.1）

下一步（顺序不能反，先建服务端账号再让企业装）：

① 把 add-tunnel-user.sh 和上面这个 .pub 传到该企业服务器 /opt/bonded/deploy/tunnel/，root 执行：
     bash add-tunnel-user.sh ${ENT} ${NAME}.pub ${RPORT}
   脚本会打印建库账号的 SQL 与生成密码的命令（host 用 '%'，理由见脚本末尾说明）；库密码单独发给企业，不贴聊天。

② 把 zip 发给企业（一次性 HTTPS 链接或加密压缩包，密码另发），
   企业侧照包内 README.txt 跑 install.ps1；装完让他们回一句自检结果。

③ 交付确认后删除本地私钥残留：zip 可以留档到发版目录，但不要再解出 id_br_tunnel。
EOF
