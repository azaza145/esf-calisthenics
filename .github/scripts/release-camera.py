#!/usr/bin/env python3
"""Walks the release build from the first screen to camera rep counting and fails if the pose model doesn't load.

R8 once removed fields that MediaPipe reads by reflection: the debug build worked, the release build didn't.
Taps are found by their text, so the script also notices when a button on this path goes missing.
"""
import re
import sys
import time

from phone import PKG, Missing, adb, nodes, shot
from phone import tap as tap_or_raise


def fail(why):
    shot("release_camera_failed")
    print(f"Release camera check failed: {why}\nOn screen: {[t for t, _, _ in nodes()]}")
    sys.exit(1)


def tap(*labels):
    try:
        return tap_or_raise(*labels)
    except Missing as e:
        fail(str(e))


adb("shell", "pm", "clear", PKG)
adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
adb("logcat", "-c")
adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(15)
adb("shell", "input", "text", "Kai")
time.sleep(2)
tap("Continue")
tap("Skip")
time.sleep(2)
shot("release_welcome_last")
tap("Start my test")
tap("Start the test")
for _ in range(10):
    if tap("Next", "See my category") == "See my category":
        break
tap("Verify my level now")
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
if not adb("shell", "pidof", PKG).strip():
    fail("the app is not running")
print("Release camera check passed: the pose model loaded.")
