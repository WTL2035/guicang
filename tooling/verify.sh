#!/usr/bin/env bash
# 产物核验：权限、组件、版本、签名、体积。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLS="$ROOT/../tools"
APK="${1:-$ROOT/app/build/outputs/apk/release/app-release.apk}"

if [ -d "$TOOLS/android-sdk" ]; then
  SDK="$TOOLS/android-sdk"
elif [ -n "${ANDROID_HOME:-}" ]; then
  SDK="$ANDROID_HOME"
else
  echo "[verify] 找不到 Android SDK：请设置 ANDROID_HOME，或在 ../tools/android-sdk 放置 SDK。" >&2
  exit 1
fi

if [ -d "$TOOLS/jdk-17" ]; then
  export JAVA_HOME="$TOOLS/jdk-17/jdk-17.0.21.1+2"
fi
if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi

BUILD_TOOLS="${BUILD_TOOLS:-$SDK/build-tools/36.0.0}"
if [ -x "$BUILD_TOOLS/aapt2.exe" ]; then
  AAPT2="$BUILD_TOOLS/aapt2.exe"
else
  AAPT2="$BUILD_TOOLS/aapt2"
fi
if [ -x "$BUILD_TOOLS/apksigner.bat" ]; then
  APKSIGNER="$BUILD_TOOLS/apksigner.bat"
else
  APKSIGNER="$BUILD_TOOLS/apksigner"
fi

if [ ! -f "$APK" ]; then
  echo "[verify] APK 不存在：$APK" >&2
  exit 1
fi

echo "==== 1. 权限（必须为空） ===="
"$AAPT2" dump permissions "$APK"

echo
echo "==== 2. 包信息 ===="
"$AAPT2" dump badging "$APK" | grep -E "^package:|^minSdkVersion:|^targetSdkVersion:|^launchable-activity:|^application-label:"

echo
echo "==== 3. 组件（应只有 AboutActivity / SaveActivity） ===="
"$AAPT2" dump xmltree --file AndroidManifest.xml "$APK" | grep -E "E: (activity|service|receiver|provider)|A: android:name" || true

echo
echo "==== 4. 签名 ===="
"$APKSIGNER" verify --print-certs "$APK" | head -8

echo
echo "==== 5. 体积与哈希 ===="
ls -lh "$APK"
sha256sum "$APK"

echo
echo "==== 6. APK 内容抽查 ===="
unzip -l "$APK" | grep -E "AndroidManifest.xml|classes|resources.arsc|META-INF" | head -10
