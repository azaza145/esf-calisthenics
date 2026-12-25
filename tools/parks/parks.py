#!/usr/bin/env python3
"""Makes app/src/main/assets/parks.bin: the world's outdoor workout parks from OpenStreetMap, for the map in the app.

  python3 tools/parks/parks.py

Runs on GitHub (.github/workflows/parks.yml). The app reads this file instead of asking a public server on every look at
the map: those are often too busy. The result is a database made from OpenStreetMap, © OpenStreetMap contributors, ODbL 1.0.

One park per line, gzipped: latitude and longitude times 100,000, equipment with commas, name; separated by tabs.
"""
import gzip
import http.client
import json
import math
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "app/src/main/assets/parks.bin"
AGENT = "ESF-Calisthenics-park-list/1.0 (one download for each app release)"
SERVER = "https://overpass.private.coffee/api/interpreter"  # free for any project; often busy, so be patient
PARTS = Path("parks-parts")
HOURS = 5
TAGS = ('["leisure"="fitness_station"]', '["sport"="calisthenics"]', '["sport"="street_workout"]')
SAME_PARK_M = 80
FEWEST = 20_000  # fewer means that a server answered only in part


def ask(box):
    """The elements in a box (south, west, north, east), "split" when it is too much for one question, None when the server is busy."""
    where = f"({','.join(map(str, box))})"
    query = "[out:json][timeout:170][maxsize:536870912];(" + "".join(f"nwr{t}{where};" for t in TAGS) + ");out center;"
    try:
        request = urllib.request.Request(SERVER, urllib.parse.urlencode({"data": query}).encode(), {"User-Agent": AGENT})
        with urllib.request.urlopen(request, timeout=200) as answer:
            got = json.load(answer)
    except (urllib.error.URLError, http.client.HTTPException, TimeoutError, ConnectionError, ValueError) as e:
        print(f"{box}: {e}", flush=True)
        return None
    if "remark" in got:
        print(f"{box}: {got['remark'][:120]}", flush=True)
        return "split"
    print(f"{box}: {len(got['elements'])}", flush=True)
    return got["elements"]


def download():
    """One question at a time, kept on disk: a second run goes on where the first one stopped."""
    PARTS.mkdir(exist_ok=True)
    souths = [-60, -30, 0, 15, 30, 40, 50, 60, 75]
    boxes = [(s, w, n, w + 30) for s, n in zip(souths, souths[1:]) for w in range(-180, 180, 30)]
    end, busy, found = time.time() + HOURS * 3600, 0, []
    while boxes:
        box = boxes.pop(0)
        part = PARTS / ("_".join(map(str, box)) + ".json")
        if part.exists():
            found += json.loads(part.read_text())
            continue
        if time.time() > end:
            sys.exit(f"Out of time with {len(boxes) + 1} boxes to go. Run it again to go on.")
        time.sleep(min(15 * busy, 120) or 2)
        got = ask(box)
        if got is None:  # busy: another place first
            busy += 1
            boxes.append(box)
        elif got == "split":
            s, w, n, e = box
            y, x = (s + n) / 2, (w + e) / 2
            boxes += [(s, w, y, x), (s, x, y, e), (y, w, n, x), (y, x, n, e)]
        else:
            busy = 0
            part.write_text(json.dumps(got))
            found += got
    return found


def equipment(tags):
    names = tags.get("fitness_station", "").split(";") + [k.split(":", 1)[1] for k, v in tags.items() if k.startswith("fitness_station:") and v == "yes"]
    names = [n.strip().replace("_", " ").lower() for n in names]
    return [n for n in dict.fromkeys(names) if n != "yes" and re.fullmatch(r"[a-z][a-z -]{2,29}", n)]


def metres(a, b):
    y = (a[0] - b[0]) * 111_195
    x = (a[1] - b[1]) * 111_195 * math.cos(math.radians(a[0]))
    return math.hypot(x, y)


def parks(elements):
    """Bars, benches and bikes are often mapped one by one: what stands together is one park."""
    places = {}
    for e in elements:
        tags, at = e.get("tags", {}), e.get("center", e)
        if tags.get("access") in ("private", "no") or "lat" not in at:
            continue
        name = re.sub(r"\s+", " ", tags.get("name", "")).strip()[:60]
        places[e["type"], e["id"]] = ((at["lat"], at["lon"]), name, equipment(tags))
    grid, merged = {}, []
    for at, name, gear in sorted(places.values(), key=lambda p: (not p[1], p[0], p[1])):  # the named ones first
        cell = (math.floor(at[0] * 500), math.floor(at[1] * 500 * math.cos(math.radians(math.floor(at[0])))))
        near = (p for dy in (-1, 0, 1) for dx in (-1, 0, 1) for p in grid.get((cell[0] + dy, cell[1] + dx), []))
        same = next((p for p in near if (not name or name == p[1]) and metres(p[0], at) < SAME_PARK_M), None)
        if same:
            same[2].extend(g for g in gear if g not in same[2])
        else:
            park = (at, name, gear)
            grid.setdefault(cell, []).append(park)
            merged.append(park)
    return merged


def main():
    elements = download()
    found = parks(elements)
    print(f"{len(elements)} things on the map, {len(found)} parks, {sum(bool(p[1]) for p in found)} with a name")
    if len(found) < FEWEST:
        sys.exit("Too few to be the whole world.")
    lines = [f"{round(at[0] * 1e5)}\t{round(at[1] * 1e5)}\t{','.join(gear[:8])}\t{name}" for at, name, gear in found]
    lines.sort(key=lambda line: [int(n) for n in line.split("\t")[:2]])
    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_bytes(gzip.compress(("\n".join(lines) + "\n").encode(), 9, mtime=0))
    print(f"{OUT.name}: {OUT.stat().st_size / 1e6:.2f} MB")


if __name__ == "__main__":
    main()
