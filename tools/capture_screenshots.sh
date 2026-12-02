#!/usr/bin/env bash
# Store screenshots: setup, a test photo, and a real wrong-PIN capture on the emulator.
set -x
OUT=screenshots; mkdir -p "$OUT"
PKG=com.piisoft.upecfacerecognition
UI="python3 tools/ui.py"
adb install -r "$(find out -name '*.apk' | head -1)"
anr() { adb shell "uiautomator dump /sdcard/a.xml >/dev/null 2>&1; grep -q 'responding' /sdcard/a.xml" && python3 tools/ui.py tap-exact "Wait"; true; }
shot() { sleep "${2:-3}"; anr; adb exec-out screencap -p > "$OUT/$1.png"; }
sleep 30; anr
adb shell settings put system screen_off_timeout 1800000
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
shot 01_disclosure 6
$UI tap-text "understand"; shot 02_setup 3
# Grant everything the way the user would in the setup steps.
for p in CAMERA ACCESS_FINE_LOCATION ACCESS_COARSE_LOCATION POST_NOTIFICATIONS; do adb shell pm grant $PKG android.permission.$p; done
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell dpm set-active-admin $PKG/.AdminReceiver
adb emu geo fix -0.1278 51.5074
adb shell am force-stop $PKG; adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1; sleep 5
$UI tap-cls Switch; shot 03_ready 3
$UI tap-exact "Face recognition"; shot 03b_faces 3
adb shell input keyevent KEYCODE_BACK; sleep 2
adb shell input swipe 540 1700 540 900 300; sleep 1
$UI tap-text "Take a test photo"; sleep 12
adb shell input swipe 540 1700 540 600 300; sleep 1
$UI tap-exact "Intruder photos"; shot 04_photos 4
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input swipe 540 900 540 1700 300; sleep 1
$UI tap-text "1 wrong attempt"; sleep 1
adb logcat -c
anr
# Real flow: set a PIN, lock, enter wrong PINs.
adb shell locksettings set-pin 1234
adb shell input keyevent KEYCODE_SLEEP; sleep 4
adb shell input keyevent KEYCODE_WAKEUP; sleep 3
for i in 1 2 3; do
  adb shell input keyevent 82; sleep 3          # show the PIN pad
  adb shell input text 0000; sleep 1; adb shell input keyevent KEYCODE_ENTER; sleep 6
done
shot 05a_after_wrong 10
adb shell input keyevent 82; sleep 3; adb shell input text 1234; adb shell input keyevent KEYCODE_ENTER; sleep 4
adb shell locksettings clear --old 1234
adb logcat -d -s Intruder:* ActivityTaskManager:* > "$OUT/logcat.txt"
adb shell am start -n $PKG/.MainActivity; sleep 3
adb shell input swipe 540 1700 540 600 300; sleep 1
$UI tap-exact "Intruder photos"; shot 05_photos_after_unlock 4
adb shell cmd statusbar expand-notifications; shot 06_notification 3
adb shell cmd statusbar collapse
ls -la "$OUT"
