#!/bin/bash
# Runs in the Android emulator on GitHub: an older Crystall (old/*.apk) has to update itself to crystall.version
APP=io.github.nichtpio1.crystall
LIST="https://raw.githubusercontent.com/$GITHUB_REPOSITORY/updates/releases.json"
# A test branch has no release of its own: there the newest one is good enough
[ "$GITHUB_REF" = refs/heads/main ] && WANT=$(cat crystall.version) || WANT=$(curl -sL "$LIST" | grep -o '"tag_name": *"v[^"]*"' | head -1 | sed 's/.*"v//; s/"//')
echo "wanted: $WANT"
version() { adb shell dumpsys package $APP | grep -m1 versionName= | cut -d= -f2 | tr -d '\r '; }
adb install -r -g old/*-x86_64.apk || exit 1
echo "before: $(version)"
# What the player allows once
adb shell appops set $APP REQUEST_INSTALL_PACKAGES allow
adb shell settings put system screen_off_timeout 1800000
# "Pixel Launcher isn't responding" lay over Crystall's question once
adb shell settings put global hide_error_dialogs 1
mkdir -p shots
D=$(adb shell wm density | grep -o '[0-9]*' | tail -1)
read -r W H < <(adb shell wm size | tail -1 | grep -o '[0-9]*x[0-9]*' | tr x ' ')
# The list of versions can be five minutes old
for i in $(seq 20); do curl -sL "$LIST" | grep -q "\"v$WANT\"" && break; sleep 20; done
adb logcat -c
adb shell monkey -p $APP -c android.intent.category.LAUNCHER 1 >/dev/null
for i in $(seq 1 24); do
  sleep 10
  [ "$(version)" = "$WANT" ] && { echo "::notice::Updated itself to $WANT"; exit 0; }
  [ $i -le 8 ] && adb exec-out screencap -p > shots/2$i-update.png
  adb shell dumpsys window | grep -q 'mCurrentFocus=.*Application Not Responding' && adb shell input keyevent KEYCODE_BACK
  adb shell rm -f /sdcard/w.xml; adb shell uiautomator dump /sdcard/w.xml 2>&1 | head -1
  B=$(adb shell cat /sdcard/w.xml | grep -o '<node[^>]*text="\(Update now\|Update\)"[^>]*' | grep -o 'bounds="[^"]*"' | tail -1 | grep -o '[0-9]*' | tr '\n' ' ')
  read -r X1 Y1 X2 Y2 <<< "$B"
  if [ -n "$Y2" ]; then echo "tap $B"; adb shell input tap $(((X1 + X2) / 2)) $(((Y1 + Y2) / 2))
  # The page moves all the time, then Android cannot say what is on it: where the right button of the question is
  elif [ $((i % 3)) = 2 ]; then adb shell input tap $((W * 3 / 4)) $((H - 70 * D / 160)); fi
done
{ echo "Still $(version), not $WANT"; adb logcat -d | grep -E "Crystall|PackageInstaller|FATAL|PojavCrash" | cut -c1-240 | tail -30; } > crash.txt
cat crash.txt; exit 1
