#!/usr/bin/env python3
"""Walks the release build from the first screen to camera rep counting and fails if the pose model doesn't load.

R8 once removed fields that MediaPipe reads by reflection: the debug build worked, the release build didn't.
Taps are found by their text, so the script also notices when a button on this path goes missing.
"""
import re
import sys
import time

from phone import PKG, Missing, adb, enter_name, nodes, shot
from phone import tap as tap_or_raise


def fail(why):
    shot("release_camera_failed")
    # A screen that stays empty says nothing by itself: is the app running, did Android give up on it, what did it log last?
    def ask(*args):
        return adb(*args).decode("utf-8", "replace")

    pid = ask("shell", "pidof", PKG).strip()
    print(f"Process: {pid or 'not running'}")
    print("\n".join(l for l in ask("shell", "dumpsys", "activity", "activities").splitlines() if "ResumedActivity" in l or "mFocusedApp" in l))
    log = ask("logcat", "-d", "-v", "time").splitlines()
    print("\n".join([l for l in log if "ANR in" in l or "Displayed" in l or PKG in l and "ActivityManager" in l][-20:]))
    if pid:
        print("\n".join([l for l in log if f"({pid:>5})" in l][-40:]))
        # Where every thread stands: a frozen launch shows here. Only works on an emulator, which allows root.
        print(ask("shell", "su", "0", "debuggerd", "-b", pid)[:12000])
        print("\n".join([l for l in log if "ActivityTaskManager" in l or "WindowManager" in l or " am_" in l or " wm_" in l][-30:]))
    print(f"Release camera check failed: {why}\nOn screen: {[t for t, _, _ in nodes()]}")
    sys.exit(1)


def tap(*labels):
    try:
        return tap_or_raise(*labels)
    except Missing as e:
        fail(str(e))


def leave_name_page():
    """The keyboard may slide over the button between finding it and tapping it. Look again before going on."""
    for _ in range(4):
        tap("Continue")
        if "Athlete name" not in [t for t, _, _ in nodes()]:
            return
    fail("Continue doesn't leave the name page")


def launch():
    """Athletes as plain circles: drawing them on the welcome pages freezes this emulator now and then."""
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity", "--ez", "plain_athletes", "true")


def reopen():
    """Closes the app as Android does when it needs the memory, and opens it again."""
    adb("shell", "am", "force-stop", PKG)
    launch()
    time.sleep(12)


def expect(what, text):
    seen = [t for t, _, _ in nodes()]
    if text not in seen:
        fail(f"{what}: expected {text!r}")


adb("shell", "am", "force-stop", PKG)
adb("shell", "pm", "clear", PKG)
# Android removes the cleared app's task a moment later and kills what belongs to it. A launch before that loses its
# process ("start not valid, killing ... remove task") and leaves an empty start screen for good.
time.sleep(5)
adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
adb("logcat", "-c")
launch()
time.sleep(15)
try:
    enter_name("Kai")
except Missing as e:
    fail(str(e))
leave_name_page()
tap("Create my athlete")
tap("Age up")
shot("release_create")
expect("the age button", "25 years")
tap("Next")
time.sleep(2)
shot("release_welcome_last")

# Registration survives the app being closed, on the welcome pages and in the middle of the test.
reopen()
shot("release_name_kept")
expect("the name was lost", "Kai")
leave_name_page()
tap("Create my athlete")
expect("the age was lost", "25 years")
tap("Next")
tap("Start my test")
tap("Start the test")
tap("Next")
tap("Next")
reopen()
shot("release_test_kept")
expect("the test started again", "Test 3 of 7")
for _ in range(10):
    if tap("Next", "See my category") == "See my category":
        break
tap("Verify my level now")
# The athlete passport stands between the level test and the verification.
shot("release_passport")
tap("Enter")
tap("Start the verification circuit")
tap("Camera verified")
tap("Warm-up done")
tap("I'm ready")
time.sleep(20)
shot("release_camera")
texts = [t for t, _, _ in nodes()]
errors = [t for t in texts if re.search(r"failed to load|Pose model error|Camera unavailable", t)]
if errors:
    fail(errors[0])
if not any(t.startswith("Put the phone on the floor") for t in texts):
    fail("the camera panel is not open")
if not any("The video stays on this phone" in t for t in texts):
    fail("the camera page doesn't say that the video stays on the phone")
if not adb("shell", "pidof", PKG).strip():
    fail("the app is not running")
print("Release camera check passed: the pose model loaded.")
