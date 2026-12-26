#!/usr/bin/env python3
"""Draws the 3D athlete with the release build, and fails when the app freezes, stops or never shows it.

The emulator has no graphics chip, so it is slow, but the code and the picture are those of a phone. Times are only good
to compare two versions on the same machine.
"""
import json
import re
import sys
import time

from phone import PKG, adb, find, nodes, shot, texts

DATA = f"/data/data/{PKG}"
WATCHED = r"Avatar3D|ANR in|Fatal signal|FATAL EXCEPTION|Displayed com\.esf|has died|Abort message|Filament|filament"
problems = []
began = 0.0


def shell(*args, timeout=60):
    return adb("shell", *args, timeout=timeout).decode("utf-8", "replace").strip()


def put(name, text):
    """Writes a file of the app. The release build doesn't allow run-as, so adb has to be root."""
    adb("shell", f"mkdir -p {DATA}/files && cat > {DATA}/files/{name}", data=text.encode())
    shell(f"chown -R $(stat -c %u:%g {DATA}) {DATA}/files; restorecon -R {DATA}/files")


def start():
    global began
    shell("am", "force-stop", PKG)
    time.sleep(2)
    adb("logcat", "-c")
    began = float(shell("date", "+%s.%N"))
    shell("am", "start", "-W", "-n", f"{PKG}/.MainActivity", "--ez", "software_3d", "true", timeout=180)


def log():
    """(seconds after the start, line) of what the app says about its 3D view, and of long pauses of its main thread."""
    pid = shell("pidof", PKG)
    found = []
    for line in adb("logcat", "-d", "-v", "epoch").decode("utf-8", "replace").splitlines():
        part = line.split(None, 5)
        if len(part) < 6 or not re.match(r"\d+\.\d+$", part[0]):
            continue
        ours = part[1] == pid and "Skipped" in line and "Choreographer" in line
        if ours or re.search(WATCHED, line):
            found.append((float(part[0]) - began, f"{part[4]} {part[5]}"))
    return found


def wait_for(text, seconds):
    until = time.time() + seconds
    while time.time() < until:
        if any(text in line for _, line in log()):
            return True
        time.sleep(1)
    return False


def report(name, picture=True):
    if picture:
        shot(f"athlete3d_{sys.argv[1]}_{re.sub('[^a-z0-9]+', '_', name.lower())}")
    lines = log()
    print(f"--- {name}", flush=True)
    for at, line in lines:
        print(f"{at:7.1f} s  {line[:230]}", flush=True)
    bad = [line for _, line in lines if re.search(r"ANR in " + PKG + r"|FATAL EXCEPTION|Fatal signal", line)]
    if bad or not shell("pidof", PKG):
        problems.append(f"{name}: {bad[0] if bad else 'the app is not running'}")
        print("PROBLEM", problems[-1], flush=True)


def tap_at(place):
    shell("input", "tap", str(place[1]), str(place[2]))


adb("root")
time.sleep(3)
adb("wait-for-device")
shell("wm", "size", "540x1200"); shell("wm", "density", "210")
shell("settings", "put", "global", "hide_error_dialogs", "1")
print(shell("dumpsys SurfaceFlinger | grep -iE 'GLES|Vulkan|refresh-rate' | head -8"))
print(shell("nproc; free -m | head -2; getprop ro.build.fingerprint"))
print(adb("install", "-r", "release-apk/app-release-test.apk", timeout=300).decode())
athlete = json.load(open(".github/fixtures/athlete.json"))
athlete["prefs"] = {"anime": False, "presentation": "MASC", "look": {"hair": "FADE"}}
put("athlete.json", json.dumps(athlete))

start()
seen = wait_for("Athlete visible after", 300)
time.sleep(3)
report("First start after the install")
if not seen:
    print(texts()[:30])
    sys.exit("The 3D athlete never showed")
time.sleep(8)
print(shell(f"ls -la {DATA}/cache/athlete3d.bin"))

start()
wait_for("Athlete visible after", 300)
time.sleep(3)
report("Second start")

train, home = find("Train"), find("Home")
print("tabs", train, home)
for wait in (0, 1, 2, 3, 4, 6, 8, 12):
    start()
    time.sleep(wait)
    tap_at(train)
    time.sleep(2)
    tap_at(train)   # Android only notices a frozen app when it doesn't answer a tap
    time.sleep(7)
    tap_at(home)
    back = wait_for("Athlete visible after", 200)
    report(f"Leaving Home {wait} s after its first picture", picture=not back)
    if not back:
        problems.append(f"leaving after {wait} s: the athlete never came back")

for _ in range(10):
    tap_at(train); time.sleep(0.6); tap_at(home); time.sleep(0.6)
time.sleep(12)
report("Ten quick changes between Home and Train")

print("\n".join(problems) or "Every check passed")
sys.exit(bool(problems))
