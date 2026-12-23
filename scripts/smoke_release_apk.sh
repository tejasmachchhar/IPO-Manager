#!/usr/bin/env bash
# Installs the signed release APK on a booted emulator, launches it, and checks
# that the Home screen renders without a crash in logcat.
set -euo pipefail

APK="${1:-}"
if [ -z "$APK" ]; then
  APK="$(ls IPO-Manager-*.apk | head -1)"
fi
if [ ! -f "$APK" ]; then
  echo "::error::Release APK not found: $APK"
  exit 1
fi

echo "Installing $APK"
adb install -r "$APK"
adb logcat -c
adb shell am start -W -n com.ipomanager.app/.MainActivity

rendered=0
for _ in $(seq 1 30); do
  if adb shell uiautomator dump /data/local/tmp/window.xml >/dev/null 2>&1 \
    && adb shell cat /data/local/tmp/window.xml | grep -q "IPO Manager"; then
    rendered=1
    break
  fi
  sleep 1
done

if [ "$rendered" -ne 1 ]; then
  echo "::error::Release APK did not render the Home screen"
  adb shell cat /data/local/tmp/window.xml 2>/dev/null | head -c 2000 || true
  echo
  adb logcat -d | tail -100
  exit 1
fi

if adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime: Process: com.ipomanager.app"; then
  echo "::error::Crash detected in release APK logcat"
  exit 1
fi

pid="$(adb shell pidof com.ipomanager.app | tr -d '\r')"
if [ -z "$pid" ]; then
  echo "::error::App process not running after launch"
  exit 1
fi

echo "Release APK launched (pid $pid) and rendered Home with no crashes"
