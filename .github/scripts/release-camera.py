#!/usr/bin/env python3
"""Walks the release build from the first screen to camera rep counting and fails if the pose model doesn't load.

R8 once removed fields that MediaPipe reads by reflection: the debug build worked, the release build didn't.
Taps are found by their text, so the script also notices when a button on this path goes missing.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.esf.calisthenics"


def adb(*args, timeout=60):
    return subprocess.run(["adb", *args], capture_output=True, timeout=timeout).stdout


def shot(name):
    with open(f"smoke/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


def nodes():
    """Every text on the screen with the middle of its box."""
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml").decode("utf-8", "replace")
    if "<hierarchy" not in xml:
        return []
    found = []
    for n in ET.fromstring(xml[xml.index("<"):]).iter("node"):
        text = n.get("text") or ""
        box = [int(v) for v in re.findall(r"-?\d+", n.get("bounds", ""))]
        if text and len(box) == 4 and box[3] > box[1]:
            found.append((text, (box[0] + box[2]) // 2, (box[1] + box[3]) // 2))
    return found


def fail(why):
    shot("release_camera_failed")
    print(f"Release camera check failed: {why}\nOn screen: {[t for t, _, _ in nodes()]}")
    sys.exit(1)


def tap(*labels):
    """Taps the first of these labels, scrolling down for it if needed. Returns the label it tapped."""
    for attempt in range(12):
        for text, x, y in nodes():
            label = next((l for l in labels if text == l or text.startswith(l + ",")), None)
            if label:
                adb("shell", "input", "tap", str(x), str(y))
                time.sleep(2)
                return label
        if attempt >= 2:
            adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
        time.sleep(1.5)
    fail(f"no button {' / '.join(labels)}")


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
