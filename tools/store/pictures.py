#!/usr/bin/env python3
"""Makes the phone pictures and the banner for Google Play from the app's own screens (store_*.png, taken by
.github/scripts/store-screens.py). Behind them stands the app's hall, the same formulas as Hall.kt with brighter light.

  pictures.py <folder with store_*.png> <output folder>      needs Pillow, numpy and the font Inter

Google: 24-bit PNG without transparency, 9:16, no ranking claims, no "download now", little text.
"""
import pathlib
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

FONTS = "/usr/share/fonts/opentype/inter/"
BACK, LIGHT, BRASS, TEXT, MUTED = (8, 10, 18), (110, 136, 190), (228, 180, 104), (244, 241, 234), (176, 184, 204)

PICTURES = [
    ("store_home", "How strong are\nyou, really?", "Prove your level. Watch your Elo move."),
    ("store_workout", "See every move\nbefore you do it", "Your 3D athlete goes first"),
    ("store_next_move", "Your training,\nread like chess", "Three best next moves, with the reason"),
    ("store_muscles", "102 muscles\nin 3D", "Turn, touch, understand"),
    ("store_kairo", "Train with\nDoc Kairo", "He plans for how you feel today"),
    ("store_gates", "A new opponent\nevery week", "Clear the Gates with your own reps"),
    ("store_licence", "Your athlete\nlicence", "Level, records and stamps"),
    ("store_skills", "48 skills,\nstep by step", "A training path to each one"),
]


def step(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def line(d, w):
    return 1 - step(w * .5, w * .5 + .004, np.abs(d))


def hall(w, h, unit, middle, window_y=.52):
    """[unit]: width of the hall in pixels, [middle]: where its middle stands. The clock shows ten past ten."""
    window, horizon = .30, 1.32
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)
    u, v = (x + .5 - middle) / unit, (y + .5) / unit
    a, dy = np.abs(u), v - window_y
    r = np.hypot(u, dy)
    inside = 1 - step(window - .004, window, r)
    rings = line(r - window, .012) + line(r - window * .82, .003) + line(r - .10, .005)
    sector = np.pi / 6
    angle = np.arctan2(u, -dy)
    bars = line(np.abs((angle + sector / 2) % sector - sector / 2) * r, .004) * step(.10, .105, r) * inside
    leaf = angle % (2 * sector) - sector
    petals = line(np.hypot(r * np.cos(leaf) - window * .67, r * np.sin(leaf)) - .042, .003) * inside

    def hand(turn, length, wide):
        dx, dz = np.sin(turn), -np.cos(turn)
        along = u * dx + dy * dz
        return np.where((along > -.03) & (along < length), 1 - step(wide, wide + .004, np.abs(u * dz - dy * dx)), 0)

    iron = np.clip(np.maximum.reduce([bars, rings, petals, hand((10 + 1 / 6) * sector, .15, .0055), hand(np.pi / 3, .23, .0035)]), 0, 1)
    glow = np.exp(-(r / .42) ** 2) * .55 + inside * (.42 - .5 * r)
    ray = np.clip(1 - np.abs(a / np.maximum(dy + .55, .05) - .16) / .13, 0, 1) * step(window_y, window_y + .3, v) * np.exp(-dy * 1.1)
    wall = shade = np.zeros_like(u)
    for i, (half, top) in enumerate([(.47, .02), (.405, .10), (.35, .17)]):
        radius = half * 1.55
        spring = top + np.sqrt(radius ** 2 - (radius - half) ** 2)
        d = np.where(v < spring, np.hypot(a + radius - half, v - spring) - radius, a - half)
        wall = np.maximum(wall, line(d, .006) * (.9 - .22 * i))
        shade = np.maximum(shade, step(0, .03, d) * (.75 - .2 * i))
    f = np.clip((v - horizon) / .5, 0, 1)
    floor = step(horizon - .02, horizon + .22, v)
    tile = np.clip(line((u / (f + .22) * 5) % 1 - .5, .03) + line((1.6 / (f + .12)) % 1 - .5, .05), 0, 1) * (1 - shade)
    pool = np.exp(-(u / (.16 + .3 * f)) ** 2) * floor * .35
    dl = np.hypot(a - .435, v - .98)
    lamps = np.exp(-(dl / .17) ** 2) * .5 + np.exp(-(dl / .02) ** 2) * .9
    lit = (glow + ray * .35 + pool) * (1 - shade)
    grain = np.random.default_rng(1).uniform(-.8, .8, (h, w)) / 255
    out = []
    for back, light, lamp in zip(BACK, LIGHT, BRASS):
        back, light, lamp = back / 255, light / 255, lamp / 255
        c = back * (1 - .45 * shade)
        c = c + (light - c) * np.clip(lit * .52, 0, 1)
        c = c * (1 - .66 * iron * inside)
        c = c + (light - c) * np.clip(wall * .22 + rings * .22 + tile * floor * .10, 0, 1)
        c = c + (lamp - c) * lamps * .42
        out.append(c + grain)
    return Image.fromarray((np.clip(np.stack(out, -1), 0, 1) * 255).round().astype(np.uint8))


def font(name, size):
    return ImageFont.truetype(f"{FONTS}{name}.otf", size)


def rounded(size, radius):
    mask = Image.new("L", (size[0] * 2, size[1] * 2))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] * 2 - 1, size[1] * 2 - 1), radius * 2, fill=255)
    return mask.resize(size, Image.LANCZOS)


def phone(screen, width):
    """The screen in a plain dark phone with a brass edge."""
    screen = screen.convert("RGB")
    # Without rounded corners the emulator sometimes puts its clock at the very edge, where ours would cut it.
    if max(screen.crop((0, 0, 20, 60)).convert("L").getdata()) > 150:
        clock = screen.crop((0, 0, 90, 60))
        screen.paste(screen.crop((100, 0, 190, 60)), (0, 0))
        screen.paste(clock, (56, 0))
    height = round(width * screen.height / screen.width)
    rim = round(width * .022)
    body = Image.new("RGBA", (width + 2 * rim, height + 2 * rim), (0, 0, 0, 0))
    edge = Image.new("RGB", body.size, (150, 118, 70))
    body.paste(edge, (0, 0), rounded(body.size, round(width * .092)))
    inner = (body.width - 6, body.height - 6)
    body.paste(Image.new("RGB", inner, (14, 15, 20)), (3, 3), rounded(inner, round(width * .092) - 3))
    body.paste(screen.resize((width, height), Image.LANCZOS), (rim, rim), rounded((width, height), round(width * .072)))
    return body


def stand(picture, body, x, y):
    shadow = Image.new("L", picture.size)
    shadow.paste(body.getchannel("A"), (x, y + 24))
    dark = Image.new("RGB", picture.size, (2, 3, 7))
    picture.paste(dark, (0, 0), shadow.filter(ImageFilter.GaussianBlur(38)).point(lambda p: p * 85 // 100))
    picture.paste(body, (x, y), body)


source, output = map(pathlib.Path, sys.argv[1:3])
output.mkdir(parents=True, exist_ok=True)
back = hall(1080, 1920, 1080, 540, .42)
for number, (name, title, words) in enumerate(PICTURES, 1):
    picture = back.copy()
    draw = ImageDraw.Draw(picture)
    draw.multiline_text((540, 96), title, font=font("InterDisplay-Bold", 96), fill=TEXT, anchor="ma", align="center", spacing=18)
    draw.text((540, 348), words, font=font("Inter-Medium", 38), fill=BRASS, anchor="ma")
    body = phone(Image.open(source / f"{name}.png"), 700)
    stand(picture, body, (1080 - body.width) // 2, 440)
    picture.save(output / f"phone-{number}-{name[6:].replace('_', '-')}.png")

banner = hall(1024, 500, 620, 760, .40)
draw = ImageDraw.Draw(banner)
draw.text((64, 128), "ESF", font=font("InterDisplay-Bold", 124), fill=BRASS, anchor="la")
draw.text((66, 262), "Calisthenics", font=font("InterDisplay-Bold", 70), fill=TEXT, anchor="la")
draw.text((68, 356), "Test. Train. Rank up.", font=font("Inter-Medium", 32), fill=MUTED, anchor="la")
for name, x, y, width in (("store_muscles", 795, 92, 200), ("store_home", 610, 46, 235)):
    stand(banner, phone(Image.open(source / f"{name}.png"), width), x, y)
banner.save(output / "banner-1024x500.png")
print(*sorted(p.name for p in output.glob("*.png")), sep="\n")
