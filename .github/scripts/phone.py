"""Small helpers to drive the app on the emulator: buttons are found by their text, as a person would."""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "com.esf.calisthenics"


def adb(*args, timeout=60, data=None):
    return subprocess.run(["adb", *args], capture_output=True, timeout=timeout, input=data).stdout


def shot(name):
    with open(f"smoke/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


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


class Missing(Exception):
    pass


def tap(*labels, tries=12, wait=2.0):
    """Taps the first of these labels, scrolling down for it if needed. Returns the label it tapped."""
    for attempt in range(tries):
        hit = find(*labels)
        if hit:
            adb("shell", "input", "tap", str(hit[1]), str(hit[2]))
            time.sleep(wait)
            return hit[0]
        if attempt >= 2:
            adb("shell", "input", "swipe", "540", "1700", "540", "900", "300")
        time.sleep(1.5)
    raise Missing(f"no button {' / '.join(labels)}")


def running():
    return bool(adb("shell", "pidof", PKG).strip())
