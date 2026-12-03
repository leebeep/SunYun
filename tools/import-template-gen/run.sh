#!/usr/bin/env bash
# 导入模板 / 回归样例的 POI 生成器（开发机工具，非生产代码）
#
# 用法（Git Bash）：
#   ./run.sh templates                     # 生成 5 份模板，覆盖入库的 src/main/resources/template/*.xlsx
#   ./run.sh templates /tmp/chk            # 只生成到指定目录，自检用，不动入库模板
#   ./run.sh samples [输出目录] [来源入库单号] [工单号]   # 生成端到端回归样例（默认 target/gen/samples）
#
# 重要：改 BrImportService 的列常量（如表头去掉 *）必须同步改 TemplateGen.java/SampleGen.java 并重跑本脚本，
#       否则 matchHeader 整文件拒收、回归样例全部失效。
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$HERE/../.." && pwd)"
TPL_DIR="$REPO/ruoyi-backend/ruoyi-admin/src/main/resources/template"
CLS="$HERE/.classes"

# PATH 里的 java 是 1.8，跑 65.0 class 会 UnsupportedClassVersionError，必须用 jdk-21
JDK_HOME="${JDK_HOME:-/d/ProgramData/jdk-21}"
MVN_REPO="${MVN_REPO:-/d/ProgramData/maven-repo}"

# 已验证的固定依赖组合：不要改成 find 通配（commons-io 会先命中 2.6 → NoSuchMethodError UnsynchronizedByteArrayOutputStream.builder；
# 缺 poi-ooxml-lite/xmlbeans → NoClassDefFoundError CTWorkbook；本仓库无 poi-ooxml-full）
JARS=(
  "org/apache/poi/poi/6.0.0/poi-6.0.0.jar"
  "org/apache/poi/poi-ooxml/6.0.0/poi-ooxml-6.0.0.jar"
  "org/apache/poi/poi-ooxml-lite/6.0.0/poi-ooxml-lite-6.0.0.jar"
  "org/apache/xmlbeans/xmlbeans/5.3.0/xmlbeans-5.3.0.jar"
  "commons-io/commons-io/2.16.1/commons-io-2.16.1.jar"
  "org/apache/commons/commons-compress/1.27.1/commons-compress-1.27.1.jar"
  "org/apache/logging/log4j/log4j-api/2.24.3/log4j-api-2.24.3.jar"
  "org/apache/commons/commons-collections4/4.4/commons-collections4-4.4.jar"
  "com/zaxxer/SparseBitSet/1.3/SparseBitSet-1.3.jar"
)

[ -x "$JDK_HOME/bin/java.exe" ] || { echo "找不到 JDK 21：$JDK_HOME/bin/java.exe（用 JDK_HOME= 覆盖）"; exit 1; }

CP=""
for j in "${JARS[@]}"; do
  [ -f "$MVN_REPO/$j" ] || { echo "缺少依赖 jar：$MVN_REPO/$j"; exit 1; }
  CP="${CP:+$CP:}$MVN_REPO/$j"
done
CP_WIN="$(cygpath -p -w "$CP")"
CPX="$CP_WIN;$(cygpath -w "$CLS")"

echo "==> 编译 $(basename "$HERE")/*.java"
mkdir -p "$CLS"
"$JDK_HOME/bin/javac.exe" -encoding UTF-8 -cp "$CP_WIN" -d "$CLS" "$HERE"/TemplateGen.java "$HERE"/SampleGen.java

case "${1:-}" in
  templates)
    OUT="${2:-$TPL_DIR}"
    mkdir -p "$OUT"
    echo "==> 生成模板 -> $OUT"
    "$JDK_HOME/bin/java.exe" -Dfile.encoding=UTF-8 -cp "$CPX" TemplateGen "$(cygpath -w "$OUT")"
    ;;
  samples)
    OUT="${2:-$REPO/ruoyi-backend/ruoyi-admin/target/gen/samples}"
    SRC_IN="${3:-IN-SRC01}"
    WORK_NO="${4:-WO20261129001}"
    mkdir -p "$OUT"
    echo "==> 生成回归样例 -> $OUT（来源入库单号 $SRC_IN，工单号 $WORK_NO）"
    "$JDK_HOME/bin/java.exe" -Dfile.encoding=UTF-8 -cp "$CPX" SampleGen "$(cygpath -w "$OUT")" "$SRC_IN" "$WORK_NO"
    ;;
  *)
    sed -n '2,10p' "$0"
    exit 1
    ;;
esac
