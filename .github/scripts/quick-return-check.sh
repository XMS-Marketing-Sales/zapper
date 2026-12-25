#!/usr/bin/env bash
# Sets up quick return on a TV emulator with only what a user has: the remote. adb only installs Zapper
# itself, presses keys and reads the result; it does not install the second app or change any setting.
set -euo pipefail
mkdir -p screens
PKG=be.zapper.tv
shot() { adb exec-out screencap -p > "screens/$1.png"; }
key() { adb shell input keyevent "$1"; sleep 1; }
texts() { adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true; adb shell cat /sdcard/ui.xml | grep -o 'text="[^"]*"' | grep -v '""' | tr '\n' ' '; echo; }
restricted() { adb shell appops get be.zapper.back ACCESS_RESTRICTED_SETTINGS || true; }
services() { adb shell settings get secure enabled_accessibility_services; }

# For comparison: the way a file manager or Downloader does it, marked as a downloaded file.
adb push zapper-terug.apk /data/local/tmp/back.apk > /dev/null
if adb shell pm install --package-source 3 /data/local/tmp/back.apk; then
  echo "As a downloaded file: $(restricted)"
  adb uninstall be.zapper.back
fi

adb install zapper.apk
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 20
adb shell input keyevent --longpress DPAD_CENTER; sleep 2
for _ in 1 2 3 4 5 6; do
  texts | grep -q "Hoe opent" && break
  sleep 3; adb shell input keyevent --longpress DPAD_CENTER; sleep 2
done
shot qr-1-links; texts
key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; key DPAD_CENTER; sleep 2
shot qr-2-step1; texts
key DPAD_CENTER; sleep 12
shot qr-3-question; texts
adb logcat -d -s Zapper | tail -5
echo "Window: $(adb shell dumpsys window | grep -m1 mCurrentFocus)"
