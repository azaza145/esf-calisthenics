"""Small helpers to drive the app on the emulator: buttons are found by their text, as a person would."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.esf.calisthenics"


def adb(*args, timeout=60, data=None):
    return subprocess.run(["adb", *args], capture_output=True, timeout=timeout, input=data).stdout


# These tests remove the app and everything it saved. That must never happen on a phone that someone trains with.
if adb("shell", "getprop", "ro.hardware").strip() not in (b"ranchu", b"goldfish"):
    sys.exit("Only for an emulator. If a phone is connected too, choose the emulator with ANDROID_SERIAL.")


def shot(name):
    with open(f"smoke/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


def seed(name, text, folder="files"):
    adb("shell", f"run-as {PKG} sh -c 'mkdir -p {folder} && cat > {folder}/{name}'", data=text.encode())


def stop():
    adb("shell", "am", "force-stop", PKG)


def tree():
    adb("shell", "rm", "-f", "/sdcard/ui.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml").decode("utf-8", "replace")
    return ET.fromstring(xml[xml.index("<"):]) if "<hierarchy" in xml else None


def bounds(node):
    box = [int(v) for v in re.findall(r"-?\d+", node.get("bounds", ""))]
    return box if len(box) == 4 and box[3] > box[1] and box[2] > box[0] else None


def nodes():
    """Every text (or spoken description) on the screen with the middle of its box."""
    root = tree()
    found = []
    for n in root.iter("node") if root is not None else []:
        box = bounds(n)
        for text in {n.get("text") or "", n.get("content-desc") or ""} - {""}:
            if box:
                found.append((text, (box[0] + box[2]) // 2, (box[1] + box[3]) // 2))
    return found


def texts():
    return [t for t, _, _ in nodes()]


def find(*labels):
    """The first of these labels on the screen: the same text, or a longer one that starts with it and a comma."""
    for text, x, y in nodes():
        label = next((l for l in labels if text == l or text.startswith(l + ",")), None)
        if label:
            return label, x, y
    return None


def screen():
    """Width and height of the screen in pixels, as set by `wm size`."""
    sizes = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size").decode())
    return tuple(map(int, sizes[-1])) if sizes else (1080, 2400)


def swipe(start, end, ms=300):
    """Moves a finger up or down the page; [start] and [end] are shares of the height, so that it works on every size."""
    w, h = screen()
    adb("shell", "input", "swipe", str(w // 2), str(int(h * start)), str(w // 2), str(int(h * end)), str(ms))


class Missing(Exception):
    pass


def clear_other_apps():
    """A slow emulator can report that its own home app hangs, and that question covers our app. One about ours stays."""
    seen = nodes()
    if any("isn't responding" in t and "ESF" not in t for t, _, _ in seen):
        for text, x, y in seen:
            if text == "Wait":
                adb("shell", "input", "tap", str(x), str(y))
                time.sleep(2)
                return


def tap(*labels, tries=12, wait=2.0):
    """Taps the first of these labels, scrolling down for it if needed. Returns the label it tapped."""
    for attempt in range(tries):
        hit = find(*labels)
        if hit:
            adb("shell", "input", "tap", str(hit[1]), str(hit[2]))
            time.sleep(wait)
            return hit[0]
        clear_other_apps()
        if attempt >= 2:
            swipe(0.71, 0.375)
        time.sleep(1.5)
    raise Missing(f"no button {' / '.join(labels)}, on screen: {texts()[:14]}")


def enter_name(name):
    """Types the name on the first page. On a slow start the keys can come before the page listens, so look if it is there."""
    for _ in range(12):
        clear_other_apps()
        seen = texts()
        if name in seen:
            return
        if "Athlete name" in seen:
            adb("shell", "input", "text", name)
        time.sleep(2)
    raise Missing(f"the name {name} doesn't appear on the name page: {texts()[:14]}")


def running():
    return bool(adb("shell", "pidof", PKG).strip())
