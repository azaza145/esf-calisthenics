#!/usr/bin/env python3
"""Makes app/src/main/assets/parks.bin: the world's outdoor workout parks from OpenStreetMap, for the map in the app.

  python3 tools/parks/parks.py

Runs on GitHub (.github/workflows/parks.yml). The app reads this file instead of asking a public server on every look at
the map: those are often too busy. The result is a database made from OpenStreetMap, © OpenStreetMap contributors, ODbL 1.0.

One park per line, gzipped: latitude and longitude times 100,000, equipment with commas, name; separated by tabs.
"""
import gzip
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
PRIVATE_COFFEE = "https://overpass.private.coffee/api/interpreter"  # free for any project
DRESEL = ["https://ovp.dresel.systems/api" + region + "/interpreter" for region in ("", "-na", "-ca", "-sa", "-as", "-af", "-oc")]
TAGS = ('["leisure"="fitness_station"]', '["sport"="calisthenics"]', '["sport"="street_workout"]')
SAME_PARK_M = 80
FEWEST = 20_000  # fewer means that a server answered only in part


def ask(server, box=None, tries=5):
    """The elements in a box (south, west, north, east) or in all the server has; None when it doesn't manage."""
    where = f"({','.join(map(str, box))})" if box else ""
    query = "[out:json][timeout:170][maxsize:536870912];(" + "".join(f"nwr{t}{where};" for t in TAGS) + ");out center;"
    for n in range(tries):
        time.sleep(3 if n == 0 else 20 * 2 ** (n - 1))
        try:
            request = urllib.request.Request(server, urllib.parse.urlencode({"data": query}).encode(), {"User-Agent": AGENT})
            with urllib.request.urlopen(request, timeout=200) as answer:
                got = json.load(answer)
            if "remark" not in got:
                print(f"{server} {box}: {len(got['elements'])}", flush=True)
                return got["elements"]
            print(f"{server} {box}: {got['remark'][:120]}", flush=True)
        except (urllib.error.URLError, TimeoutError, ConnectionError, ValueError) as e:
            print(f"{server} {box}: {e}", flush=True)
    return None


def from_boxes():
    found = []
    for box in [(-60, -180, 15, -30), (15, -180, 75, -30), (-60, -30, 35, 60), (35, -30, 48, 10), (35, 10, 48, 60),
                (48, -30, 75, 10), (48, 10, 75, 60), (-60, 60, 20, 180), (20, 60, 75, 180)]:
        part = ask(PRIVATE_COFFEE, box)
        if part is None:
            return None
        found += part
    return found


def from_continents():
    found = []
    for server in DRESEL:
        part = ask(server)
        if part is None:
            return None
        found += part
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
    elements = from_boxes() or from_continents()
    if not elements:
        sys.exit("No server answered. Try again later.")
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
