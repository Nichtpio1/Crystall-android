#!/bin/bash
# Runs in the Android emulator on GitHub: an older Crystall (old/*.apk) has to update itself to crystall.version
APP=io.github.nichtpio1.crystall
WANT=$(cat crystall.version)
version() { adb shell dumpsys package $APP | grep -m1 versionName= | cut -d= -f2 | tr -d '\r '; }
adb install -r -g old/*-x86_64.apk || exit 1
echo "before: $(version)"
# What the player allows once
adb shell appops set $APP REQUEST_INSTALL_PACKAGES allow
adb logcat -c
adb shell monkey -p $APP -c android.intent.category.LAUNCHER 1 >/dev/null
for i in $(seq 1 24); do
  sleep 10
  [ "$(version)" = "$WANT" ] && { echo "::notice::Updated itself to $WANT"; exit 0; }
  adb shell uiautomator dump /sdcard/w.xml >/dev/null 2>&1
  B=$(adb shell cat /sdcard/w.xml | grep -o '<node[^>]*text="\(Update now\|Update\)"[^>]*' | grep -o 'bounds="[^"]*"' | tail -1 | grep -o '[0-9]*' | tr '\n' ' ')
  read -r X1 Y1 X2 Y2 <<< "$B"
  [ -n "$Y2" ] && { echo "tap $B"; adb shell input tap $(((X1 + X2) / 2)) $(((Y1 + Y2) / 2)); }
done
{ echo "Still $(version), not $WANT"; adb logcat -d | grep -E "Crystall|PackageInstaller|FATAL|PojavCrash" | cut -c1-240 | tail -30; } > crash.txt
cat crash.txt; exit 1
