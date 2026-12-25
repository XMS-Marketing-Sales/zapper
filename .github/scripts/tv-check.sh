#!/usr/bin/env bash
# Installs the release APK on a TV emulator, walks through every screen and fails on a crash.
set -euo pipefail
mkdir -p screens
PKG=be.zapper.tv
shot() { adb exec-out screencap -p > "screens/$1.png"; }
key() { adb shell input keyevent "$1"; sleep 1; }

adb install -r zapper.apk
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 4
shot 1-start
key BACK # The offer of quick return on the first start.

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
key DPAD_UP; key DPAD_UP; key DPAD_UP; key DPAD_UP; sleep 1
shot 5b-films-row
key DPAD_CENTER; sleep 5
shot 5c-films
key DPAD_UP; sleep 1
shot 5d-streaming
key BACK; sleep 1
key DPAD_UP; key DPAD_UP; sleep 3
shot 6-wrapped
key DPAD_LEFT; sleep 4
shot 6b-apps
key BACK; sleep 1
adb shell input keyevent --longpress DPAD_CENTER; sleep 2
shot 7-links
key BACK; sleep 1
for _ in 1 2 3; do key DPAD_UP; done
# The channels that open on their own website, from the bottom of the list up.
for site in wtv focus themax foodchannel sportmaxx ment dobbit plattelandstv bruzz ring avs tvoost trendsz; do
  key DPAD_CENTER; sleep 4
  if [ $site = wtv ]; then shot site-wtv-start; fi
  sleep 20
  shot "site-$site"
  if [ $site = wtv ]; then sleep 15; shot site-wtv-later; fi
  if [ $site = plattelandstv ]; then
    # Signed out, the sign-in page must show, and its e-mail box must accept typing.
    key DPAD_UP; for _ in $(seq 6); do key DPAD_UP; done
    shot site-signin-pointer
    key DPAD_CENTER; sleep 3; adb shell input text test; sleep 2
    shot site-signin-typing
    if adb shell dumpsys input_method | grep -q "mInputShown=true"; then key BACK; fi
  fi
  key BACK; sleep 1
  if [ $site = plattelandstv ] || [ $site = tvoost ] || [ $site = sportmaxx ]; then shot rows-$site; fi
  key DPAD_UP
done
for _ in $(seq 16); do key DPAD_DOWN; done
key DPAD_DOWN; sleep 1
key DPAD_CENTER; sleep 2
shot 8-install

adb logcat -d -s Zapper AndroidRuntime | tail -60
adb shell pidof $PKG
! adb logcat -d -s AndroidRuntime | grep -q "FATAL EXCEPTION"

# Quick return: hold Back in another app. Only events from an input device go through the key filter.
focus() { adb shell dumpsys window | grep -m1 mCurrentFocus; }
adb install zapper-terug.apk
adb shell settings put secure enabled_accessibility_services be.zapper.back/.ReturnService
adb shell settings put secure accessibility_enabled 1
sleep 3
adb shell dumpsys accessibility | grep -iE "enabled services|bound services|capabilities" || true
adb shell am start -W -a android.settings.SETTINGS > /dev/null
sleep 3
window=$(focus); echo "$window"; [[ $window != *$PKG/* ]]
{
  echo '{"id":1,"command":"register","name":"Remote","vid":6353,"pid":11328,"bus":"bluetooth","configuration":[{"type":100,"data":[1]},{"type":101,"data":[158]}]}'
  sleep 3
  echo '{"id":1,"command":"inject","events":[1,158,1,0,0,0]}'
  sleep 1.5
  echo '{"id":1,"command":"inject","events":[1,158,0,0,0,0]}'
  sleep 2
} | adb shell uinput - || true
sleep 3
window=$(focus); echo "$window"
adb logcat -d -s Zapper InputDispatcher ActivityTaskManager | tail -15
[[ $window == *$PKG/* ]]
echo "Quick return works"
# And by pressing Back twice, while one press only goes back.
press='{"id":1,"command":"inject","events":[1,158,1,0,0,0]}
{"id":1,"command":"inject","events":[1,158,0,0,0,0]}'
remote='{"id":1,"command":"register","name":"Remote","vid":6353,"pid":11328,"bus":"bluetooth","configuration":[{"type":100,"data":[1]},{"type":101,"data":[158]}]}'
adb shell am start -W -a android.settings.SETTINGS > /dev/null; sleep 2
adb shell am start -W -a android.settings.ACCESSIBILITY_SETTINGS > /dev/null; sleep 2
{ echo "$remote"; sleep 3; echo "$press"; sleep 3; } | adb shell uinput - || true
window=$(focus); echo "One press: $window"; [[ $window != *$PKG/* ]]
{ echo "$remote"; sleep 3; echo "$press"; sleep 0.2; echo "$press"; sleep 3; } | adb shell uinput - || true
window=$(focus); echo "Two presses: $window"; [[ $window == *$PKG/* ]]
echo "Pressing Back twice works"
adb shell settings put secure accessibility_enabled 0
adb shell settings delete secure enabled_accessibility_services
adb shell am force-stop $PKG

# Update button: an old copy of the app must offer this build, served from here, and install it.
version() { adb shell dumpsys package $PKG | grep -m1 -o 'versionCode=[0-9]*'; }
mkdir -p served
cp zapper.apk served/
echo "{\"code\": $GITHUB_RUN_NUMBER, \"name\": \"v9.9\"}" > served/version.json
python3 -m http.server 8000 --directory served > /dev/null 2>&1 &
server=$!
# Without any key press: the update installs itself after leaving the app, and quick return stays on.
adb shell settings put secure enabled_accessibility_services be.zapper.back/be.zapper.back.ReturnService
adb uninstall $PKG
adb install old.apk
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity
sleep 15
key HOME; sleep 100
adb logcat -d -s Zapper | tail -8
echo "After the silent update: $(version), expected $GITHUB_RUN_NUMBER"
[ "$(version)" = "versionCode=$GITHUB_RUN_NUMBER" ]
[[ $(adb shell settings get secure enabled_accessibility_services) == *be.zapper.back/* ]]
echo "Silent update works"
adb shell settings delete secure enabled_accessibility_services

adb uninstall $PKG
adb install old.apk
adb shell am start -W -n $PKG/.MainActivity
sleep 15
key BACK
key DPAD_UP; key DPAD_UP; sleep 1
shot 8b-update
key DPAD_CENTER; sleep 10
shot 8c-installer
key BACK; sleep 1
adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow
adb shell am start -W -n $PKG/.MainActivity
sleep 3
key DPAD_CENTER; sleep 10
shot 8d-confirm
adb shell uiautomator dump /sdcard/ui.xml > /dev/null 2>&1 || true
adb shell cat /sdcard/ui.xml | grep -o 'text="[^"]*"' | sort -u || true
# The installer starts on Cancel.
key DPAD_LEFT; key DPAD_CENTER
for _ in $(seq 20); do sleep 3; [ "$(version)" = "versionCode=$GITHUB_RUN_NUMBER" ] && break; done
shot 8e-updated
echo "After the update: $(version), expected $GITHUB_RUN_NUMBER"
[ "$(version)" = "versionCode=$GITHUB_RUN_NUMBER" ]
kill $server

# The installer for a Mac, with a TV that is already connected and another accessibility service that must stay.
adb uninstall $PKG; adb uninstall be.zapper.back
cp zapper-terug.apk served/
other=com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService
adb shell settings put secure enabled_accessibility_services $other:$PKG/$PKG.ReturnService
ZAPPER_SOURCE=file://$PWD/served ./installeer.sh
services=$(adb shell settings get secure enabled_accessibility_services); echo "$services"
[[ $services == *be.zapper.back/* && $services != *$PKG/* ]]
adb shell dumpsys accessibility | grep -i "bound services" | grep -q "snel terug"
echo "Installer works"
adb shell settings put secure accessibility_enabled 0
adb shell settings delete secure enabled_accessibility_services
adb shell am force-stop $PKG
adb install -r zapper.apk
adb shell am start -W -n $PKG/.MainActivity
sleep 40

# Offline start: the stored guide must still be there.
adb shell svc wifi disable || true
adb shell svc data disable || true
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity
sleep 8
shot 9-offline
[ "$loaded" = yes ]
