#!/usr/bin/env python3
"""Photographs the app for Google Play, with the 3D athlete and in the dark colours Mystery. Needs the debug build, which
opens a page by its name, and the emulator of the job "The 3D athlete".

"Run workflow" with `store` runs it alone; tools/store/pictures.py makes the store pictures from store_*.png.
"""
import json
import os
import subprocess
import sys
import time

from phone import PKG, Missing, adb, find, seed, shot, stop, swipe, tap, texts

DAY = 86_400_000
problems = []


def logged(text, seconds):
    until = time.time() + seconds
    while time.time() < until:
        if text in adb("logcat", "-d").decode("utf-8", "replace"):
            return
        time.sleep(2)
    raise Missing(f"never came to '{text}', on screen: {texts()[:14]}")


def page(name, route, steps=lambda: None, wait_for=None):
    """Opens the page, waits until its 3D picture is there, and photographs it."""
    try:
        stop()
        adb("shell", "run-as", PKG, "rm", "-f", "files/session.json", "files/session.json.bak", "files/draft.json", "files/draft.json.bak")
        adb("logcat", "-c")
        adb("shell", "am", "start", "-W", "-n", f"{PKG}/.MainActivity", "--es", "route", route, "--ez", "software_3d", "true", timeout=180)
        if wait_for:
            logged(wait_for, 300)
        time.sleep(12)
        steps()
        time.sleep(3)
        shot(f"store_{name}")
        if not adb("shell", "pidof", PKG).strip():
            raise Missing("the app is not running any more")
        print("ok     ", name, flush=True)
    except (Missing, subprocess.TimeoutExpired) as e:
        shot(f"store_problem_{name}")
        problems.append(f"{name}: {e}")
        print("PROBLEM", problems[-1], flush=True)


def scroll_to(words):
    for _ in range(10):
        if any(words in t for t in texts()):
            return
        swipe(0.71, 0.5, 1200)
        time.sleep(1.5)
    raise Missing(f"no {words}, on screen: {texts()[:14]}")


def pull_up():
    """The workout, at the exercise with the bar."""
    if find("Start session"):
        tap("Start session")
    tap("Chest-to-bar pull-up", "Pull-up", wait=25)


os.makedirs("smoke", exist_ok=True)
adb("shell", "wm", "size", "1080x2160")
adb("shell", "wm", "density", "440")
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
print(adb("install", "-r", "apk/" + next(f for f in os.listdir("apk") if f.endswith(".apk")), timeout=300).decode())
adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(20)
stop()

kai = json.loads(subprocess.run([sys.executable, ".github/scripts/elite-athlete.py"], capture_output=True, text=True, check=True).stdout)
kai["prefs"] = {"anime": False, "presentation": "MASC", "look": {"hair": "FADE"}}
seed("athlete.json", json.dumps(kai))
seed("growth.json", json.dumps({"gems": 200}))
seed("esf_theme.xml", '<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map><string name="mode">DARK</string><string name="colors">MYSTERY</string></map>', "shared_prefs")
adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
for command in ("enter", "clock -e hhmm 0941", "notifications -e visible false", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e fully true -e mobile hide"):
    adb("shell", f"am broadcast -a com.android.systemui.demo -e command {command}")

page("home", "home", wait_for="Athlete visible after")
page("workout", "train_session", pull_up)
page("plan", "train_plan")
page("muscles", "hub_muscles", lambda: tap("Middle chest", wait=8), wait_for="Muscles visible after")
page("kairo", "hub_kairo", wait_for="Athlete visible after")
page("gates", "hub_gates")
page("licence", "hub_passport")
page("skills", "skills_path")
page("hub", "hub")

# Two weeks of ordinary training, so that there is something to read like chess.
now = int(time.time() * 1000)


def item(key, name, best, target=None):
    return {"exerciseId": key, "name": name, "unit": "REPS", "target": target or best * 4, "total": best * 4, "bestRound": best}


def played(days, *items):
    return {**kai["workouts"][0], "id": f"n{days}", "circuitName": "Push day", "atMillis": now - days * DAY, "items": list(items)}


seed("athlete.json", json.dumps({**kai, "workouts": [
    played(1, item("pullup", "Pull-up", 12), item("air_squat", "Air squat", 30)),
    played(3, item("pushup", "Push-up", 25), item("bar_dip", "Parallel-bar dip", 14)),
    played(6, item("pushup", "Push-up", 20), item("bar_dip", "Parallel-bar dip", 12), item("lunge", "Lunge", 20))]}))
page("next_move", "hub_next_move")
page("marks", "hub_next_move", lambda: scroll_to("Brilliant"))

print("\n".join(problems) or "Every page photographed")
sys.exit(bool(problems))
