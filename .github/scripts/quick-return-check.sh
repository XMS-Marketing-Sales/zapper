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

# Selects the row or button with this text on a screen of the TV itself.
pick() {
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
  local at
  at=$(adb shell cat /sdcard/ui.xml | python3 -c '
import re, sys
for node in re.findall(r"<node [^>]*>", sys.stdin.read()):
    text = re.search(r" text=\"([^\"]*)\"", node)[1]
    if re.fullmatch(sys.argv[1], text, re.I):
        a, b, c, d = map(int, re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node).groups())
        print((a + c) // 2, (b + d) // 2)
        break' "$1")
  echo "pick $1: ${at:-not found}"
  [ -n "$at" ] || return 0
  adb shell input tap $at; sleep 3
}

# For comparison: the way a file manager or Downloader does it, marked as a downloaded file.
adb push zapper-terug.apk /data/local/tmp/back.apk > /dev/null
if [ "$(adb shell getprop ro.build.version.sdk)" -ge 33 ] && adb shell pm install --package-source 3 /data/local/tmp/back.apk; then
  echo "As a downloaded file: $(restricted)"
  adb uninstall be.zapper.back
fi

# This copy of Zapper fetches its apps from here instead of from the releases.
mkdir -p served; cp zapper-terug.apk served/
python3 -m http.server 8000 --directory served > /dev/null 2>&1 &
adb install old.apk
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
# The first start proposes it.
for _ in $(seq 10); do texts | grep -q "stap 1 van 2" && break; sleep 3; done
shot qr-2-step1; texts
key DPAD_CENTER; sleep 12
shot qr-3-question; texts
adb logcat -d -s Zapper | tail -5
echo "Window: $(adb shell dumpsys window | grep -m1 mCurrentFocus)"

# First time only: allow Zapper to install apps.
pick Settings; sleep 2
shot qr-4-allow; texts
pick Zapper
shot qr-5-allowed; texts
key BACK; sleep 3
shot qr-6-back; texts
echo "Allowed: $(adb shell appops get $PKG REQUEST_INSTALL_PACKAGES)"
if ! texts | grep -qiE '"(Install|Update)"'; then
  adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 2
  texts
  key DPAD_CENTER; sleep 10
fi
shot qr-7-install; texts
pick Install; sleep 8
shot qr-8-installed; texts
adb logcat -d -s Zapper | tail -3
echo "Installed by Zapper: $(restricted)"
adb shell dumpsys package be.zapper.back | grep -iE "installerPackageName|packageSource"
if texts | grep -qE '"(Done|DONE)"'; then pick Done; fi
# The switch must open by itself.
sleep 4
shot qr-10-accessibility; texts
for _ in $(seq 12); do texts | grep -q "snel terug" && break; key DPAD_DOWN; done
pick "Zapper: snel terug"; shot qr-11-service; texts
shot qr-11b; pick "(Enable|Use service|Use Zapper.*|Off)"; shot qr-12-confirm; texts
pick "(OK|Allow)"; shot qr-13-on; texts
sleep 5
echo "Services: $(services)"
adb shell dumpsys accessibility | grep -i "bound services"
shot qr-14-done; texts
texts | grep -q "Snel terug staat aan"
key BACK; sleep 1
# Settings are reachable with short presses only.
sleep 5; key DPAD_LEFT; sleep 4; key DPAD_UP; key DPAD_CENTER; sleep 2
shot qr-15-settings; texts
key DPAD_CENTER; sleep 2
shot qr-16-subtitles; texts
key DPAD_CENTER; sleep 3
shot qr-17-setting; texts
echo "Subtitles: $(adb shell settings get secure accessibility_captioning_enabled) $(adb shell dumpsys window | grep -m1 mCurrentFocus)"
key DPAD_CENTER; sleep 1
echo "Subtitles: $(adb shell settings get secure accessibility_captioning_enabled)"
key BACK; sleep 2; shot qr-18-on; texts
[[ $(services) == *be.zapper.back/* ]]
echo "Quick return set up from the TV alone"
[ "$(adb shell settings get secure accessibility_captioning_enabled)" = 1 ]
texts | grep -q "Ondertiteling staat aan"
echo "Subtitles switched on"

# One press of Back in a live app that Zapper opened. "input" injects keys, just as a TV does over HDMI.
focus() { adb shell dumpsys window | grep -m1 mCurrentFocus; }
adb install stub.apk > /dev/null
adb logcat -c
open_vrt() { adb shell am force-stop $PKG; adb shell am force-stop be.vrt.vrtnu; adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4; key DPAD_CENTER; sleep 4; }
open_vrt
shot qr-20-hint; echo "In the app: $(focus)"
adb shell input keyevent BACK; sleep 3
window=$(focus); echo "After one press: $window"; shot qr-21-returned
adb logcat -d -s Zapper | tail -5
[[ $window == *$PKG/* ]]
echo "One press returns to Zapper"
# After another key, the app itself gets that key and the next press of Back.
open_vrt
key DPAD_LEFT; sleep 2
# Before Android 13, the first key cannot be passed on, so it takes another press.
if [ "$(adb shell getprop ro.build.version.sdk)" -lt 33 ]; then key DPAD_LEFT; sleep 2; fi
shot qr-22-key; echo "After another key: $(focus)"
adb shell input keyevent BACK; sleep 3
window=$(focus); echo "Then Back: $window"; shot qr-23-inside
adb logcat -d -s Zapper | tail -5
[[ $window == *be.vrt.vrtnu/* ]]
echo "Back still works inside the app"
