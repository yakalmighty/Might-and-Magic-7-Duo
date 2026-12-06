#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "$0")"

if ! command -v java >/dev/null 2>&1; then
    echo "JDK 17 is required. Set JAVA_HOME and add its bin directory to PATH." >&2
    exit 1
fi
if [[ -z "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" && ! -f local.properties ]]; then
    echo "Set ANDROID_HOME to the installed Android SDK, or create android/local.properties." >&2
    exit 1
fi

git submodule update --init --recursive
GITHUBARCH=arm64-v8a bash ./gradlew :openenroth:assembleDebug "$@"
echo "APK: $PWD/openenroth/build/outputs/apk/debug/openenroth-debug.apk"
