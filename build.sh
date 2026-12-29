#!/bin/bash
# 建置廣告封鎖 APK：./build.sh [versionCode] [versionName]
set -e
cd "$(dirname "$0")"

SDK="${ANDROID_SDK_ROOT:-/root/workspace/sdk}"

# 找 build-tools 工具（aapt2/d8/apksigner/zipalign）
BT=""
for d in "$SDK"/build-tools/*/; do
  if [ -x "$d/aapt2" ] && [ -x "$d/d8" ] && [ -x "$d/apksigner" ] && [ -x "$d/zipalign" ]; then BT="$d"; break; fi
done
if [ -z "$BT" ] && [ -x "$SDK/android-14/aapt2" ]; then BT="$SDK/android-14/"; fi
if [ -z "$BT" ]; then echo "找不到 build-tools（需要 aapt2/d8/apksigner/zipalign），請設定 ANDROID_SDK_ROOT"; exit 1; fi

AAPT2="$BT/aapt2"
D8="$BT/d8"
APKSIGNER="$BT/apksigner"
ZIPALIGN="$BT/zipalign"

# ARM 主機：用 qemu 執行 x86_64 的 aapt2 / zipalign
ARCH="$(uname -m)"
if [ "$ARCH" = "aarch64" ] || [ "$ARCH" = "arm64" ]; then
  Q="${QEMU:-qemu-x86_64-static}"
  export QEMU_LD_PREFIX="${QEMU_LD_PREFIX:-/root/workspace/amd64root}"
  AAPT2="$Q $AAPT2"
  ZIPALIGN="$Q $ZIPALIGN"
fi

# android.jar
AJ="${ANDROID_JAR:-}"
if [ -z "$AJ" ]; then
  for j in "$SDK"/platforms/android-*/android.jar; do [ -f "$j" ] && AJ="$j"; done
  [ -z "$AJ" ] && AJ="$SDK/android-13/android.jar"
fi
if [ ! -f "$AJ" ]; then echo "找不到 android.jar，請設定 ANDROID_JAR"; exit 1; fi

# 簽章
KS="${KS_PATH:-$HOME/.android/debug.keystore}"
if [ ! -f "$KS" ]; then
  echo "找不到 keystore：$KS"
  echo "請用 keytool -genkeypair 產生，或設定 KS_PATH / KS_ALIAS / KS_PASS / KEY_PASS"
  exit 1
fi
KS_ALIAS="${KS_ALIAS:-androiddebugkey}"
KS_PASS="${KS_PASS:-android}"
KEY_PASS="${KEY_PASS:-$KS_PASS}"

VCODE="${1:-1}"
VNAME="${2:-1.0}"

# FULL=1 產出「全解鎖版」（不顯示解鎖入口，所有功能視為已解鎖）
FULL="${FULL:-0}"
OUT="release/廣告封鎖.apk"
if [ "$FULL" = "1" ]; then
  sed -i 's/FULL_UNLOCKED = false/FULL_UNLOCKED = true/' src/com/dsh/adblock/BuildConfig.java
  OUT="release/廣告封鎖-全解鎖.apk"
  trap 'sed -i "s/FULL_UNLOCKED = true/FULL_UNLOCKED = false/" src/com/dsh/adblock/BuildConfig.java' EXIT
fi

rm -rf build && mkdir -p build/gen build/classes build/dex
$AAPT2 compile --dir res -o build/res.zip
$AAPT2 link -o build/base.apk -I "$AJ" --manifest AndroidManifest.xml build/res.zip -A assets \
  --java build/gen --min-sdk-version 29 --target-sdk-version 33 \
  --version-code "$VCODE" --version-name "$VNAME"
find src build/gen -name '*.java' > build/sources.txt
javac -source 8 -target 8 -bootclasspath "$AJ" -d build/classes @build/sources.txt 2> build/javac.log || { cat build/javac.log; exit 1; }
grep -v 'bootstrap classpath' build/javac.log || true
jar cf build/classes.jar -C build/classes .
$D8 --lib "$AJ" --min-api 29 --output build/dex build/classes.jar
(cd build/dex && zip -q -j ../base.apk classes.dex)
$ZIPALIGN -p -f 4 build/base.apk build/aligned.apk
mkdir -p release
$APKSIGNER sign --ks "$KS" --ks-key-alias "$KS_ALIAS" \
  --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$OUT" build/aligned.apk
$APKSIGNER verify "$OUT" | head -3
ls -lh "$OUT"
