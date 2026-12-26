#!/bin/bash
# Runs in the Android emulator on GitHub: opens Crystall, walks through its pages and takes a picture of each.
# Ends with an error when the app crashed on the way.
mkdir -p shots
APP=io.github.nichtpio1.crystall
shot() { adb exec-out screencap -p > "shots/$1.png"; }
# in the page's own units, counted from the top left of the screen
D=$(adb shell wm density | grep -o '[0-9]*' | tail -1)
tap() { adb shell input tap $(($1 * D / 160)) $(($2 * D / 160)); sleep "${3:-2}"; }
read -r W H < <(adb shell wm size | tail -1 | grep -o '[0-9]*x[0-9]*' | tr x ' ')
W=$((W * 160 / D)); H=$((H * 160 / D))
# the bar with the four tabs is above the system's own
TAB=$((H - 24 - 32))
tab() { tap $((W * (2 * $1 - 1) / 8)) $TAB "${2:-3}"; }
adb shell settings put system screen_off_timeout 1800000
# The slow emulator likes to say that its own home screen does not answer, on top of everything
adb shell settings put global hide_error_dialogs 1
# Google Play Services dies in it now and then, and Android closes other apps with it
adb shell pm disable-user --user 0 com.google.android.gms >/dev/null 2>&1
adb install -r -g out/Crystall-*-x86_64.apk || exit 1
# Crystall Vulkan draws a picture of its own, without the app and the game
vulkan() {
  mkdir -p vk/classes vk/lib
  unzip -q -o -j out/Crystall-*-x86_64.apk 'lib/x86_64/libcrystallvulkan.so' 'lib/x86_64/libc++_shared.so' -d vk/lib || return 1
  javac -nowarn -source 8 -target 8 -d vk/classes scripts/vulkancheck/net/crystall/metal/CM.java 2>/dev/null || return 1
  "$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)/d8" --min-api 26 --output vk vk/classes/net/crystall/metal/CM.class || return 1
  adb push vk/lib/*.so vk/classes.dex /data/local/tmp/ >/dev/null
  timeout 60 adb shell "TMPDIR=/data/local/tmp CLASSPATH=/data/local/tmp/classes.dex app_process /system/bin net.crystall.metal.CM /data/local/tmp" 2>&1 | tail -15
}
vulkan | tee vulkan.txt
adb logcat -c
adb shell monkey -p $APP -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 25; shot 1-start
sleep 20; shot 2-home
tab 2 8; shot 3-mods
tab 3; shot 4-profiles
tab 4; shot 5-settings
tab 3; tap $((W - 50)) 75; shot 6-new-profile
tap $((W * 3 / 4)) 155 6; shot 7-fabric
tap $((W / 2)) 253 6; shot 8-version
adb shell input keyevent 4; sleep 2; shot 9-back
adb shell cmd uimode night yes; sleep 6; shot 10-dark
adb logcat -d > log.txt
grep -E "CrystallPage|Crystall *:" log.txt | cut -c1-300 | tail -40 > page.txt
cat vulkan.txt >> page.txt
grep -A25 "FATAL EXCEPTION\|Fatal signal\|PojavCrashReport" log.txt | cut -c1-240 | head -40 > crash.txt
if [ -s crash.txt ]; then exit 1; fi
# The pages run in a process of their own, $APP:launcher
adb shell ps -A -o NAME | grep -q "^$APP" || {
  { echo "The app is not running any more"; adb shell dumpsys activity exit-info $APP | grep -E "reason=|description=|timestamp=" | head -8
    grep -E "$APP" log.txt | grep -E "died|Killing|kill|ANR|lowmemory|Force finishing" | cut -c1-260 | tail -12; } > crash.txt; exit 1; }
# A crash of the app: the next start has to ask whether to report it
adb root >/dev/null 2>&1; sleep 4; adb wait-for-device
adb shell "kill -11 \$(pidof $APP:launcher)"; sleep 6
adb shell am force-stop com.android.settings
adb logcat -c
adb shell monkey -p $APP -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 25; shot 11-after-crash
# Noticing it is not enough: the question has to be on the screen
asked=no
for i in 1 2 3; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > ui.xml
  grep -q "closed by itself" ui.xml && { asked=yes; break; }
  sleep 3
done
echo "Question after the crash: $asked" >> page.txt
tap $((W * 3 / 4)) $((H - 71)) 6; shot 12-report
adb logcat -d | grep -E "It ended by itself|Could not see how it ended" | cut -c1-200 >> page.txt || echo "The crash was not noticed" >> page.txt
# Android's answer about an update has to arrive: 1 is "it did not work"
adb logcat -c
adb shell "am broadcast -n '$APP/net.kdt.pojavlaunch.crystall.Updater\$Receiver' --ei android.content.pm.extra.STATUS 1" | tail -1
sleep 5; adb logcat -d > answer.txt
grep -q "Crystall.*Update: 1 " answer.txt && echo "Android's answer about an update arrives" >> page.txt
grep -q "VULKAN ok" vulkan.txt || { echo "Crystall Vulkan drew a wrong picture"; cat vulkan.txt; } > crash.txt
[ $asked = yes ] || { echo "Nobody was asked about the crash"; adb logcat -d | grep -E "CrystallPage|Crystall *:|elaunch|LauncherActivity" | cut -c1-220 | tail -25; } >> crash.txt
grep -q "Crystall.*Update: 1 " answer.txt || { echo "Android's answer about an update did not arrive"; grep -A25 "FATAL EXCEPTION\|PojavCrashReport" answer.txt | cut -c1-240 | head -30; } >> crash.txt
[ ! -s crash.txt ]
