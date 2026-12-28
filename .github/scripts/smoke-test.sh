#!/usr/bin/env bash
# Installs the debug APK, opens the app, and fails if it crashes or ANRs within ~60 s.
set -u
PKG=com.esf.calisthenics
mkdir -p smoke
# Random taps, and the app is removed at the end: never on a phone that someone trains with.
case "$(adb shell getprop ro.hardware | tr -d '\r')" in
  ranchu | goldfish) ;;
  *) echo "Only for an emulator. If a phone is connected too, choose the emulator with ANDROID_SERIAL."; exit 1 ;;
esac
adb install -r apk/*.apk
adb logcat -c
# Streamed to the host, so the log survives even if the emulator itself dies.
adb logcat > smoke/logcat.txt 2>/dev/null &
LOGCAT=$!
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
# A tidy status bar, so the screenshots can be used for the store.
adb shell settings put global sysui_demo_allowed 1 || true
for c in "enter" "clock -e hhmm 0941" "notifications -e visible false" "battery -e level 100 -e plugged false" "network -e wifi show -e level 4 -e mobile hide"; do
  adb shell am broadcast -a com.android.systemui.demo -e command $c > /dev/null || true
done
# Daily quest and case of the week, with a seeded athlete: the taps above rarely get past onboarding.
seed() { timeout 30 adb shell "run-as $PKG sh -c 'mkdir -p files && cat > files/$1'"; }
# Plain athletes: Home is drawn for a moment behind every route, and this emulator can die on its athlete (see story_home below).
open_route() {  # route, screenshot name
  adb shell am force-stop "$PKG"
  timeout 60 adb shell am start -n "$PKG/.MainActivity" --es route "$1" --ez plain_athletes true || true
  sleep 12
  timeout 30 adb exec-out screencap -p > "smoke/$2.png" || true
  adb shell input swipe 540 1900 540 300 400; sleep 3
  timeout 30 adb exec-out screencap -p > "smoke/$2_scrolled.png" || true
}
day=$(( $(date +%s) / 86400 )); week=$(( (day + 3) / 7 ))
adb shell am force-stop "$PKG"
seed athlete.json < .github/fixtures/athlete.json
echo "{\"story\":{\"questStreak\":2,\"questsCleared\":2,\"clearedDays\":[$((day - 2)),$((day - 1))]}}" | seed growth.json
open_route hub_quest story_quest
open_route hub_case story_case
open_route hub_gates story_gates
open_route hub_squad story_squad
open_route hub_my_case story_my_case
open_route hub story_hub
open_route train_session story_session
open_route train_result story_result
open_route skills_path story_skill_path
open_route skills_all story_movements
open_route hub_profile story_profile
open_route hub_levels story_levels
open_route train_plan story_train_plan
adb shell input swipe 540 1900 540 300 400; sleep 3
timeout 30 adb exec-out screencap -p > smoke/story_special_training.png || true
adb shell am force-stop "$PKG"
echo "{\"story\":{\"cases\":{\"$week\":{\"solved\":true,\"xp\":80}}}}" | seed growth.json
open_route hub_case story_case_solved
# Home without the athlete drawing: with it, the software GPU of this emulator (SwiftShader) dies on Home,
# also without the story cards. Check the full Home screen on a phone or an emulator with a real GPU.
open_route home_no_athlete story_home
# The elite look: the same screens with an athlete who earned it.
adb shell am force-stop "$PKG"
python3 .github/scripts/elite-athlete.py | seed athlete.json
open_route hub_profile story_elite_profile
open_route hub_levels story_elite_levels
open_route hub story_elite_hub
adb shell am force-stop "$PKG"
timeout 60 adb shell am start -n "$PKG/.MainActivity" --es route train_win --ef timescale 60 --ez plain_athletes true || true
sleep 65
timeout 30 adb exec-out screencap -p > smoke/story_win.png || true
open_route skills_path story_elite_path
open_route hub_gates story_elite_gates
open_route train_session story_elite_session
# Not Compete: its leaderboard draws an athlete per row, and the software GPU can die on it like on Home.
# Settings: health notice, privacy, delete my data.
open_route hub_settings free_settings
# The release build: R8 can break what works in debug. A new athlete only, because Home kills this emulator (see above).
adb shell am force-stop "$PKG"
if [ "$(timeout 20 adb get-state 2>/dev/null)" != "device" ]; then
  echo "The emulator died before the release test. Last log lines:"; tail -40 smoke/logcat.txt; exit 1
fi
adb uninstall "$PKG" > /dev/null || true  # signed with another key than the debug build
adb install release-apk/app-release-test.apk || { echo "The release build could not be installed"; exit 1; }
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 20
timeout 30 adb exec-out screencap -p > smoke/release_start.png || true
adb shell pidof "$PKG" > /dev/null || { echo "The release build is not running 20 s after its start"; tail -80 smoke/logcat.txt; exit 1; }
timeout 300 adb shell monkey -p "$PKG" -s 7 --throttle 400 --pct-syskeys 0 --pct-appswitch 0 150 >> smoke/monkey.txt 2>&1 || echo "release monkey ended with code $?"
timeout 30 adb exec-out screencap -p > smoke/release_after_monkey.png || true
timeout 600 python3 .github/scripts/release-camera.py || { grep -iE "mediapipe|esf.calisthenics|AndroidRuntime" smoke/logcat.txt | tail -60; exit 1; }
# The owner's personal build next to the release build: both stay installed.
adb install release-apk/app-open.apk || { echo "The open build could not be installed next to the release build"; exit 1; }
adb shell am force-stop "$PKG"
adb shell monkey -p "$PKG.open" -c android.intent.category.LAUNCHER 1
sleep 20
timeout 30 adb exec-out screencap -p > smoke/open_start.png || true
adb shell pidof "$PKG.open" > /dev/null || { echo "The open build is not running 20 s after its start"; tail -80 smoke/logcat.txt; exit 1; }
[ "$(adb shell pm list packages "$PKG" | wc -l)" -ge 2 ] || { echo "The open build replaced the normal app"; exit 1; }
sleep 2; kill "$LOGCAT" 2>/dev/null || true
timeout 30 adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" || true
# Only our own apps count ($PKG and $PKG.open): the emulator's system apps, such as Settings, sometimes crash too.
OURS="AndroidRuntime: Process: $PKG|ANR in $PKG"
if grep -q -E "$OURS" smoke/logcat.txt; then
  echo "App crashed or froze:"
  grep -n -B 1 -A 20 -E "$OURS" smoke/logcat.txt | head -80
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
# No emulator or no screenshots means nothing was checked: that is a failure, not a pass.
if [ "$(timeout 20 adb get-state 2>/dev/null)" != "device" ]; then
  echo "The emulator died during the test. Last log lines:"; tail -20 smoke/logcat.txt
  echo "--- Host: kernel log and memory ---"; sudo dmesg | tail -15; free -m; exit 1
fi
for f in smoke/story_*.png; do [ -s "$f" ] || { echo "Empty screenshot: $f"; exit 1; }; done
echo "Smoke test passed: no crash or ANR."
