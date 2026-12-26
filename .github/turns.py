#!/usr/bin/env python3
"""One look, not to be merged: why the first athlete can come late on GitHub's emulator. One app, four ways, in turns."""
import json
import os
import re
import subprocess
import sys
import time

sys.path.insert(0, ".github/scripts")
from phone import PKG, adb, shot

DATA = f"/data/data/{PKG}"
WAYS = ["moving,uncounted", "moving", "new", "new,still2d"]
rows = []
began = 0.0
boot = time.time()


def shell(*args, timeout=60):
    return adb("shell", *args, timeout=timeout).decode("utf-8", "replace").strip()


def say(text):
    print(f"[{time.time() - boot:6.0f}] {text}", flush=True)


def host(seconds=3):
    """The busiest threads of the emulator itself: its software graphics run here, not in Android."""
    pid = subprocess.run("pgrep -f qemu-system | head -1", shell=True, capture_output=True, text=True).stdout.strip()
    out = subprocess.run(["top", "-H", "-b", "-w", "160", "-d", str(seconds), "-n", "2", "-p", pid], capture_output=True, text=True).stdout
    lines = [l for l in out.split("top - ")[-1].splitlines() if l.strip()]
    say("HOST " + lines[0][:110] + " | " + next((l for l in lines if "Cpu(s)" in l), ""))
    for line in lines[6:20]:
        print("        " + line, flush=True)


def guest(lines=14):
    out = shell("top", "-H", "-b", "-q", "-n", "2", "-d", "3", "-m", str(lines), "-o", "PID,TID,%CPU,S,TNAME,CMDLINE", timeout=60).splitlines()
    say("ANDROID " + shell("cat", "/proc/loadavg"))
    for line in out[-lines:]:
        print("        " + line[:120], flush=True)


def log():
    pid = shell("pidof", PKG)
    found = []
    for line in adb("logcat", "-d", "-v", "epoch").decode("utf-8", "replace").splitlines():
        part = line.split(None, 5)
        if len(part) < 6 or not re.match(r"\d+\.\d+$", part[0]):
            continue
        if (part[1] == pid and re.search(r"Skipped|Avatar3D", line)) or re.search(r"ANR in|FATAL|has died|Displayed com\.esf", line):
            found.append((float(part[0]) - began, f"{part[4]} {part[5]}"))
    return found


def go(way, number, look):
    global began
    shell("am", "force-stop", PKG)
    time.sleep(3)
    adb("logcat", "-c")
    began = float(shell("date", "+%s.%N"))
    shell("am", "start", "-W", "-n", f"{PKG}/.MainActivity", "--ez", "software_3d", "true", "--es", "trial", way, timeout=180)
    if look:
        time.sleep(6)
        host(); guest()
    until = time.time() + 420
    while time.time() < until and not any("Athlete visible" in line for _, line in log()):
        time.sleep(1.5)
    lines = log()
    frames = re.search(r"Total frames rendered: (\d+)", shell("dumpsys", "gfxinfo", PKG))
    say(f"--- {number} {way}")
    for at, line in lines:
        if "Skipped" not in line:
            print(f"{at:7.1f} s  {line[:150]}", flush=True)
    steps = [f"{int(ms) / 1000:.1f}" for _, line in lines for ms in re.findall(r"Step \d+ drawn in (\d+) ms", line)]
    seen = next((at for at, line in lines if "Athlete visible" in line), None)
    drawn = re.search(r"visible after \d+ ms, frames (\d+)", "\n".join(line for _, line in lines))
    pause = max((int(n) for _, line in lines for n in re.findall(r"Skipped (\d+) frames", line)), default=0) / 60
    rows.append(f"{number:8}{way:20}{f'{seen:.1f}' if seen else 'never':>9}  steps {' '.join(steps):38} 3D frames {drawn.group(1) if drawn else '-':>4}  page frames {frames.group(1) if frames else '-':>5}  longest pause {pause:.1f}")
    print(rows[-1], flush=True)
    if not seen:
        shot(f"turns_{number}_{re.sub('[^a-z0-9]', '_', way)}")


os.makedirs("smoke", exist_ok=True)
adb("root"); time.sleep(3); adb("wait-for-device")
for _ in range(7):
    say("after boot, load " + shell("cat", "/proc/loadavg"))
    host(2); guest(8)
    time.sleep(12)
shell("settings", "put", "global", "hide_error_dialogs", "1")
shell("wm", "size", "540x1200"); shell("wm", "density", "210")
print(adb("install", "release-apk/app-release-test.apk", timeout=300).decode())
athlete = json.load(open(".github/fixtures/athlete.json"))
athlete["prefs"] = {"anime": False, "presentation": "MASC", "look": {"hair": "FADE"}}
adb("shell", f"mkdir -p {DATA}/files && cat > {DATA}/files/athlete.json", data=json.dumps(athlete).encode())
shell(f"chown -R $(stat -c %u:%g {DATA}) {DATA}/files; restorecon -R {DATA}/files")
go("new", "first", True)
time.sleep(8)
for n in range(4):
    for way in WAYS[n:] + WAYS[:n]:
        if time.time() - boot < 2100:
            go(way, f"round {n + 1}", n < 2)
print("\n" + "\n".join(rows))
