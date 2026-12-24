#!/usr/bin/env python3
"""Prints small copies of all pictures in a folder as text, for places where only the log can be read."""
import base64
import io
import pathlib
import sys

from PIL import Image

for path in sorted(pathlib.Path(sys.argv[1]).glob("*.png")):
    try:
        picture = Image.open(path).convert("RGB")
    except OSError:
        print(f"{path.name} is not a picture")
        continue
    picture.thumbnail((420, 940))
    data = io.BytesIO()
    picture.save(data, "JPEG", quality=62)
    text = base64.b64encode(data.getvalue()).decode()
    for at in range(0, len(text), 4000):
        print(f"PICTURE {path.name} {text[at:at + 4000]}")
