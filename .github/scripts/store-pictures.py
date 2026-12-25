#!/usr/bin/env python3
"""Turns the tablet screenshots of a GitHub run into files Google Play accepts: 24-bit PNG without
transparency, 16:9 or 9:16, without Android's bar of app icons at the bottom.

  git fetch origin ci-screens && git archive FETCH_HEAD runs/<commit> | tar x -C /tmp
  store-pictures.py /tmp/runs/<commit> <output folder>
"""
import pathlib
import sys

from PIL import Image

source, output = map(pathlib.Path, sys.argv[1:3])
output.mkdir(parents=True, exist_ok=True)
pictures = sorted(source.glob("tablet_*.png"))
if not pictures:
    sys.exit(f"No tablet_*.png in {source}")
for path in pictures:
    picture = Image.open(path).convert("RGB")
    width, height = picture.size
    wanted = width * 9 // 16 if width > height else width * 16 // 9
    if min(width, wanted) < 1080 or height < wanted:
        sys.exit(f"{path.name} is {picture.size}: Google asks for 16:9 or 9:16, 1080 px or more")
    picture = picture.crop((0, 0, width, wanted))
    if min(picture.getpixel((width - 3, wanted - 1))) > 200:
        sys.exit(f"{path.name}: Android's bar is still in the picture")
    picture.save(output / path.name)
    print(path.name, picture.size)
