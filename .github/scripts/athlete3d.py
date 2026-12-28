#!/usr/bin/env python3
"""Draws the 3D athlete with the release build, and fails when the app freezes, stops or never shows them.

  athlete3d.py [picture prefix] [apk] [quick]     quick: only the starts and the haircuts, to compare two versions

The emulator has no graphics chip, so it is slow, but the code and the picture are those of a phone. Its times are only good
to compare two versions on the same machine.
"""
import json
import os
import re
import sys
import time

from phone import PKG, Missing, adb, enter_name, find, nodes, shot, swipe, tap, texts

DATA = f"/data/data/{PKG}"
WATCHED = r"Avatar3D|Muscle3D|ANR in|Fatal signal|FATAL EXCEPTION|Displayed com\.esf|has died|Abort message|Filament|filament"
prefix = sys.argv[1] if len(sys.argv) > 1 else "athlete3d"
apk = sys.argv[2] if len(sys.argv) > 2 else "release-apk/app-release-test.apk"
quick = "quick" in sys.argv[3:]
problems, times = [], []
began = 0.0


def shell(*args, timeout=60):
    return adb("shell", *args, timeout=timeout).decode("utf-8", "replace").strip()


def put(name, text):
    """Writes a file of the app. The release build doesn't allow run-as, so adb has to be root."""
    adb("shell", f"mkdir -p {DATA}/files && cat > {DATA}/files/{name}", data=text.encode())
    shell(f"chown -R $(stat -c %u:%g {DATA}) {DATA}/files; restorecon -R {DATA}/files")


def mark():
    """From here on, only what happens now counts."""
    global began
    adb("logcat", "-c")
    shell("dumpsys", "gfxinfo", PKG, "reset")
    began = float(shell("date", "+%s.%N"))


def install():
    """The app as on a new phone: no athlete, and nothing the graphics driver remembers."""
    adb("uninstall", PKG)
    print(adb("install", apk, timeout=300).decode(), flush=True)


def start():
    shell("am", "force-stop", PKG)
    time.sleep(2)
    mark()
    shell("am", "start", "-W", "-n", f"{PKG}/.MainActivity", "--ez", "software_3d", "true", timeout=180)


def log():
    """(seconds, line) of what the app says about its 3D view, and of long pauses of its main thread."""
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


def drawn():
    """How often the page was drawn, without the 3D view. The processor does both here, so a page that keeps moving keeps the athlete waiting."""
    found = re.search(r"Total frames rendered: (\d+)", shell("dumpsys", "gfxinfo", PKG))
    return found[1] if found else "-"


def wait_for(text, seconds=120):
    until = time.time() + seconds
    while time.time() < until:
        if any(text in line for _, line in log()):
            return True
        time.sleep(1)
    return False


def first(lines, text):
    return next((f"{at:.1f}" for at, line in lines if text in line), "-")


def report(name, picture=True):
    if picture:
        shot(f"{prefix}_{re.sub('[^a-z0-9]+', '_', name.lower())}")
    lines = log()
    print(f"--- {name}", flush=True)
    for at, line in lines:
        print(f"{at:7.1f} s  {line[:230]}", flush=True)
    # Android counts the pictures it skipped, 60 a second.
    pause = max((int(n) for _, line in lines for n in re.findall(r"Skipped (\d+) frames", line)), default=0) / 60
    times.append(f"{name:45}" + "".join(f"{first(lines, t):>10}" for t in ("Displayed", "Athlete built", "Athlete visible")) + f"{pause:>16.1f}{drawn():>14}")
    bad = [line for _, line in lines if re.search(r"ANR in " + PKG + r"|FATAL EXCEPTION|Fatal signal", line)]
    if bad or not shell("pidof", PKG):
        problems.append(f"{name}: {bad[0] if bad else 'the app is not running'}")
        print("PROBLEM", problems[-1], flush=True)


def seen(name, text="Athlete visible after"):
    """Waits until the app has done this, then takes a picture."""
    if not wait_for(text):
        problems.append(f"{name}: never came to '{text}', the page was drawn {drawn()} times, on screen: {texts()[:14]}")
    time.sleep(4)
    report(name)


def place_of(label):
    """Where this text is, as soon as it is on the screen."""
    for _ in range(12):
        hit = find(label)
        if hit:
            return hit
        time.sleep(1.5)
    raise Missing(f"no {label}, on screen: {texts()[:20]}")


def tap_at(place):
    shell("input", "tap", str(place[1]), str(place[2]))


def in_view(label):
    """Scrolls the choices of the look editor until this one can be tapped."""
    for _ in range(8):
        hit = find(label)
        if hit and hit[2] < 1040:
            return hit
        swipe(0.8, 0.6)
        time.sleep(1.5)
    raise Missing(f"no choice {label}, on screen: {texts()[:20]}")


os.makedirs("smoke", exist_ok=True)
adb("root")
time.sleep(3)
adb("wait-for-device")
shell("settings", "put", "global", "hide_error_dialogs", "1")   # Android reads it with the next change of the screen
shell("wm", "size", "540x1200"); shell("wm", "density", "210")
print(shell("dumpsys SurfaceFlinger | grep -iE 'GLES' | head -3"))
install()
athlete = json.load(open(".github/fixtures/athlete.json"))
athlete["prefs"] = {"anime": False, "presentation": "MASC", "look": {"hair": "FADE"}}
put("athlete.json", json.dumps(athlete))

start()
seen("First start after the install")
if problems:
    sys.exit(problems[0])
time.sleep(6)   # the painted athlete is kept five seconds after the first screen
start()
seen("Second start")

# A new haircut shows, and it is still there after reopening, without painting it again.
mark()
tap("Edit look"); tap("Look")
seen("Look editor")
for cut in ("Textured", "Buzz cut", "Afro"):
    place = in_view(cut)
    mark()
    tap_at(place)
    seen(f"Haircut {cut}", "Athlete built")
mark()
tap("Done")
seen("Home after the haircut")
if not quick and any("Skin painted" in line for _, line in log()):
    problems.append("Home painted an athlete although the new one was ready")
start()
seen("Start after the haircut")
if not quick and not any("Skin read" in line for _, line in log()):
    problems.append("the athlete with the new haircut was not kept on the phone")

train, home = place_of("Train"), place_of("Home")
for wait in () if quick else (0, 1, 2, 3, 4, 6, 8, 12):
    start()
    time.sleep(wait)
    tap_at(train)
    time.sleep(2)
    tap_at(train)   # Android only notices a frozen app when it doesn't answer a tap
    time.sleep(7)
    tap_at(home)
    back = wait_for("Athlete visible after")
    report(f"Leaving Home {wait} s after its first picture", picture=not back)
    if not back:
        problems.append(f"leaving after {wait} s: the athlete never came back")

if not quick:
    for _ in range(10):
        tap_at(train); time.sleep(0.6); tap_at(home); time.sleep(0.6)
    time.sleep(12)
    report("Ten quick changes between Home and Train")

if not quick:
    # The muscles have their own small renderer. Turned, touched and left again, with the athlete of Home behind them.
    start()
    wait_for("Athlete visible after")
    try:
        tap("♟ NEXT MOVE")
        mark()
        tap("Open the 3D body")
        seen("The muscles in 3D", "Muscles visible after")
        for side in ("Back", "Side", "Deep"):
            tap_at(place_of(side)); time.sleep(4)
            shot(f"{prefix}_muscles_{side.lower()}")
        tap_at(place_of("Surface")); tap_at(place_of("Front")); time.sleep(5)
        # The chest: right of the middle, this far under "Back". The status bar isn't equally high on every emulator.
        shell("input", "tap", "288", str(place_of("← Back")[2] + 92))
        time.sleep(5)
        shot(f"{prefix}_muscles_touched")
        if not any("chest" in t.lower() for t in texts()[:14]) or not find("When it is strong", "💪 When it is strong"):
            problems.append(f"a touch on the chest doesn't choose it, on screen: {texts()[:20]}")
        shell("input", "keyevent", "BACK"); time.sleep(2)
        shell("input", "keyevent", "BACK"); time.sleep(3)
        report("Back from the muscles")
    except Missing as e:
        problems.append(f"the muscles: {e}")

if not quick:
    # Kairo is another athlete in another room, with a clock of his own.
    start()
    wait_for("Athlete visible after")
    try:
        for _ in range(8):
            card = next(((t, x, y) for t, x, y in nodes() if t.startswith("DOC KAIRO")), None)
            if card:
                break
            swipe(0.71, 0.45); time.sleep(1.5)
        if not card:
            raise Missing(f"no card of Kairo on Home: {texts()[:14]}")
        mark()
        tap_at(card)
        seen("Kairo in his room")
        for ask in ("Strong", "Normal"):
            if find(ask):
                tap(ask); time.sleep(9)
                report("Kairo shows the first move of the plan")
                break
        shell("input", "keyevent", "BACK"); time.sleep(4)
        report("Back from Kairo")
    except Missing as e:
        problems.append(f"Kairo: {e}")

# Someone new: the engine and the athlete are made ready while the name is typed, and show on the page after it.
install()
start()
enter_name("Kai")
place = place_of("Continue")
mark()
tap_at(place)
seen("The first athlete of someone new")

print(f"\n{'Seconds until':45}{'shown':>10}{'built':>10}{'visible':>10}{'longest pause':>16}{'page drawn':>14}")
print("\n".join(times))
print("\n".join(problems) or "Every check passed")
sys.exit(bool(problems))
