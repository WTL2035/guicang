#!/usr/bin/env bash
# 归仓构建脚本：优先使用项目内的便携工具链；没有时回退到系统 JAVA_HOME / ANDROID_HOME。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TOOLS="$ROOT/../tools"

if [ -d "$TOOLS/jdk-17" ]; then
  export JAVA_HOME="$TOOLS/jdk-17/jdk-17.0.21.1+2"
fi
if [ -d "$TOOLS/android-sdk" ]; then
  export ANDROID_HOME="$TOOLS/android-sdk"
  export ANDROID_SDK_ROOT="$ANDROID_HOME"
fi
if [ -d "$TOOLS" ]; then
  export GRADLE_USER_HOME="${GRADLE_USER_HOME:-$TOOLS/gradle-home}"
fi
if [ -n "${JAVA_HOME:-}" ]; then
  export PATH="$JAVA_HOME/bin:$PATH"
fi
export JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"

TASK="${1:-assembleRelease}"
shift || true

cd "$ROOT"
echo "[build] JAVA_HOME=${JAVA_HOME:-<未设置>}"
echo "[build] ANDROID_HOME=${ANDROID_HOME:-<未设置>}"
echo "[build] GRADLE_USER_HOME=${GRADLE_USER_HOME:-<默认 ~/.gradle>}"
echo "[build] task=$TASK"

exec ./gradlew --no-daemon "$TASK" "$@"
