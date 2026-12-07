#!/bin/bash
# Runs the unit tests and builds the debug APK. Pass --install to install it on a connected phone.
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME=${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}
if [ -z "${ANDROID_HOME:-}" ]; then
  for d in "$HOME/Library/Android/sdk" /opt/homebrew/share/android-commandlinetools; do
    [ -d "$d/platforms" ] && ANDROID_HOME=$d && break
  done
fi
export ANDROID_HOME
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew --no-daemon testDebugUnitTest assembleDebug
APK=app/build/outputs/apk/debug/app-debug.apk
echo "Built $APK"
if [ "${1:-}" = "--install" ]; then
  adb install -r "$APK"
  adb shell am start -n com.screenbreak/.MainActivity
fi
