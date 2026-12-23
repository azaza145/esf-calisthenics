#!/usr/bin/env bash
# Installs the debug APK, opens the app, and fails if it crashes or ANRs within ~60 s.
set -u
PKG=com.esf.calisthenics
mkdir -p smoke
adb install -r apk/*.apk
adb logcat -c
# System dialogs from the emulator itself (e.g. "Pixel Launcher isn't responding" on the slow software GPU)
# would cover the app in the screenshots; the crash checks below still read logcat.
adb shell settings put global hide_error_dialogs 1 || true
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
for i in 1 2 3 4 5 6; do
  sleep 10
  timeout 30 adb exec-out screencap -p > "smoke/screen_${i}0s.png" || true
done
# A few random taps to exercise navigation (fixed seed so runs are repeatable).
timeout 300 adb shell monkey -p "$PKG" -s 42 --throttle 400 --pct-syskeys 0 --pct-appswitch 0 200 > smoke/monkey.txt 2>&1 || echo "monkey ended with code $? (124 = timed out after 5 min)"
sleep 5
timeout 30 adb exec-out screencap -p > smoke/screen_after_monkey.png || true
timeout 60 adb logcat -d > smoke/logcat.txt || true
timeout 30 adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" || true
if grep -E "FATAL EXCEPTION|ANR in $PKG" smoke/logcat.txt | grep -q .; then
  echo "App crashed or froze:"
  grep -n -A 20 -E "FATAL EXCEPTION|ANR in $PKG" smoke/logcat.txt | head -80
  exit 1
fi
if grep -q "CRASH: $PKG" smoke/monkey.txt; then
  echo "Crash during random taps:"; grep -n -A 20 "CRASH: $PKG" smoke/monkey.txt | head -40
  echo "--- Abort message and native backtrace ---"
  grep -n -E "Abort message|backtrace:|#[0-9]{2} pc|Filament|FEngine|Panic|precondition|postcondition" smoke/monkey.txt smoke/logcat.txt | head -80
  echo "--- Last activity and Filament log lines ---"
  grep -n -E "ActivityTaskManager: (START|Displayed)|Filament|SceneView|libfilament" smoke/logcat.txt | tail -40
  exit 1
fi
echo "Smoke test passed: no crash or ANR."
