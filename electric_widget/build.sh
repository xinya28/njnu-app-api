#!/bin/sh
# 南师大电费小组件构建脚本（脱敏版）
#
# 必需环境变量：
#   NNU_SIGN_SECRET  缴费大厅请求签名盐值（不随仓库分发）
#   KEYSTORE_PATH    签名密钥库路径（keystore 不随仓库分发）
#   KEY_ALIAS        密钥别名
#   KEYSTORE_PASS    密钥库口令
#   KEY_PASS         密钥口令
# 可选环境变量：AAPT2、ANDROID_JAR、D8_JAR、ZIPALIGN、APKSIGNER_JAR（默认沿用原 Linux proot 工具链路径）
set -eu

SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
cd "$SCRIPT_DIR"

if [ -z "${NNU_SIGN_SECRET:-}" ]; then echo 'NNU_SIGN_SECRET is required' >&2; exit 1; fi
if [ -z "${KEYSTORE_PATH:-}" ]; then echo 'KEYSTORE_PATH is required' >&2; exit 1; fi
if [ -z "${KEY_ALIAS:-}" ]; then echo 'KEY_ALIAS is required' >&2; exit 1; fi
if [ -z "${KEYSTORE_PASS:-}" ]; then echo 'KEYSTORE_PASS is required' >&2; exit 1; fi
if [ -z "${KEY_PASS:-}" ]; then echo 'KEY_PASS is required' >&2; exit 1; fi

AAPT2="${AAPT2:-/workspace/sdkroot/usr/bin/aapt2}"
ANDROID_JAR="${ANDROID_JAR:-/workspace/platform28/android-9/android.jar}"
D8_JAR="${D8_JAR:-/workspace/r8-8.3.37.jar}"
ZIPALIGN="${ZIPALIGN:-/workspace/sdkroot/usr/bin/zipalign}"
APKSIGNER_JAR="${APKSIGNER_JAR:-/workspace/sdkroot/usr/share/java/apksigner.jar}"
if [ -z "${LD_LIBRARY_PATH:-}" ] && [ -d /workspace/sdkroot/usr/lib/aarch64-linux-gnu ]; then
  export LD_LIBRARY_PATH=/workspace/sdkroot/usr/lib/aarch64-linux-gnu/android:/workspace/sdkroot/usr/lib/aarch64-linux-gnu:/workspace/sdkroot/usr/lib:/workspace/sdkroot/usr/lib/7zip
fi

rm -rf gen classes build
mkdir -p gen classes build

# 构建期生成不入库的签名常量
python3 - "$NNU_SIGN_SECRET" <<'EOF'
import sys, pathlib
secret = sys.argv[1].replace('\\', '\\\\').replace('"', '\\"').replace('\n', '\\n').replace('\r', '')
p = pathlib.Path('gen/com/njnu/electricwidget/Secret.java')
p.parent.mkdir(parents=True, exist_ok=True)
p.write_text(
    'package com.njnu.electricwidget;\n\n'
    'final class Secret {\n'
    '    static final String SIGN_SECRET = "' + secret + '";\n'
    '    private Secret() {}\n'
    '}\n', encoding='utf-8')
EOF

"$AAPT2" compile --dir res -o build/res.zip
"$AAPT2" link -o build/unsigned.apk -I "$ANDROID_JAR" --manifest AndroidManifest.xml --java gen --min-sdk-version 26 --target-sdk-version 34 --version-code 12 --version-name 2.1 --auto-add-overlay build/res.zip
JAVA_FILES=$(find src gen -name '*.java')
javac -source 11 -target 11 -encoding UTF-8 -classpath "$ANDROID_JAR" -d classes $JAVA_FILES
java -cp "$D8_JAR" com.android.tools.r8.D8 --release --min-api 26 --lib "$ANDROID_JAR" --output build $(find classes -name '*.class')
python3 - <<'EOF'
import zipfile
z = zipfile.ZipFile('build/unsigned.apk', 'a', zipfile.ZIP_DEFLATED)
z.write('build/classes.dex', 'classes.dex')
z.close()
EOF
"$ZIPALIGN" -f -p 4 build/unsigned.apk build/aligned.apk
java -jar "$APKSIGNER_JAR" sign --ks "$KEYSTORE_PATH" --ks-key-alias "$KEY_ALIAS" --ks-pass env:KEYSTORE_PASS --key-pass env:KEY_PASS --out build/ElectricWidget.apk build/aligned.apk
echo BUILD_OK
ls -la build/ElectricWidget.apk
