#!/usr/bin/env bash
# Installs the release APK on a TV emulator, walks through every screen and fails on a crash.
set -euo pipefail
mkdir -p screens
PKG=be.zapper.tv
shot() { adb exec-out screencap -p > "screens/$1.png"; }
key() { adb shell input keyevent "$1"; sleep 1; }

adb install -r zapper.apk
# Quick return: hold Back in another app. Only events from an input device go through the key filter.
focus() { adb shell dumpsys window | grep -m1 mCurrentFocus; }
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.ReturnService
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell dumpsys accessibility | grep -iE "enabled services|bound services|capabilities" || true
adb shell am start -W -a android.settings.SETTINGS > /dev/null
sleep 3
window=$(focus); echo "$window"; [[ $window != *$PKG* ]]
adb root; sleep 3; adb wait-for-device
keyboard=$(adb shell getevent -lp | awk '/^add device/ {device=$NF} /KEY_BACK / || /KEY_BACK$/ {print device; exit}' | tr -d '\r')
echo "Back key on: $keyboard"
adb shell "sendevent $keyboard 1 158 1; sendevent $keyboard 0 0 0; sleep 1; sendevent $keyboard 1 158 0; sendevent $keyboard 0 0 0"
sleep 3
window=$(focus); echo "$window"
adb logcat -d -s Zapper InputDispatcher ActivityTaskManager | tail -15
[[ $window == *$PKG* ]]
echo "Quick return works"
adb shell settings put secure accessibility_enabled 0
adb shell settings delete secure enabled_accessibility_services
adb shell am force-stop $PKG

adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 4
shot 1-start

loaded=no
for _ in $(seq 1 40); do
  adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
  if adb shell cat /sdcard/ui.xml 2>/dev/null | grep -q "gecontroleerd om"; then loaded=yes; break; fi
  sleep 4
done
echo "Guide loaded: $loaded"
sleep 6
shot 2-channels
key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; sleep 3
shot 3-zapped
key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; key DPAD_DOWN; sleep 3
shot 3b-gold
key DPAD_UP; key DPAD_UP; key DPAD_UP; key DPAD_UP
key DPAD_RIGHT; sleep 2
shot 4-today
key DPAD_DOWN
key DPAD_RIGHT; sleep 2
shot 5-tomorrow
key BACK; sleep 1
key DPAD_UP; key DPAD_UP; key DPAD_UP; key DPAD_UP; sleep 3
shot 6-wrapped
adb shell input keyevent --longpress DPAD_CENTER; sleep 2
shot 7-links
key BACK; sleep 1
# The channels that open on their own website, from the bottom of the list up.
for site in wtv focus bruzz ring avs tvoost trendsz; do
  key DPAD_CENTER; sleep 20
  shot "site-$site"
  if [ $site = tvoost ]; then
    # Move the pointer to "Weigeren" in the cookie question, after which the player should go full screen.
    adb shell input keyevent $(printf 'DPAD_RIGHT %.0s' $(seq 29)); key DPAD_CENTER; sleep 14
    shot site-tvoost-refused
  fi
  key BACK; sleep 1
  key DPAD_UP
done
for _ in 1 2 3 4 5 6 7; do key DPAD_DOWN; done
key DPAD_DOWN; sleep 1
key DPAD_CENTER; sleep 2
shot 8-install

adb logcat -d -s Zapper AndroidRuntime | tail -60
adb shell pidof $PKG
! adb logcat -d -s AndroidRuntime | grep -q "FATAL EXCEPTION"

# Offline start: the stored guide must still be there.
adb shell svc wifi disable || true
adb shell svc data disable || true
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity
sleep 8
shot 9-offline
[ "$loaded" = yes ]
