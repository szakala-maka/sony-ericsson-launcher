"""Compare uncropped 240 x 320 Display LCD PNGs. Requires Pillow and NumPy.

Pass the private reference directory followed by the Android display-checks
directory. This tool is independent of the app and never reads a device.
"""
import argparse
import json
from pathlib import Path

import numpy as np
from PIL import Image


def read(path):
    with Image.open(path) as image:
        if image.size != (240, 320):
            raise ValueError(f"{path} is not a native LCD frame")
        return np.asarray(image.convert("RGB"), dtype=np.int16)


def compare(original, frames):
    report = {}
    for reference, device, divider in [
        ("themes", "themes", 235),
        ("focus", "clarity", 235),
        ("wallpaper", "wallpaper", 204),
        ("pick", "folders", 142),
    ]:
        a = read(original / f"{reference}.png")
        b = read(frames / f"display-{device}.png")
        diff = np.abs(a - b).max(axis=2)
        report[reference] = {}
        for label, region in [
            ("body", diff[28:290]),
            ("title", diff[28:64]),
            ("divider", diff[divider, 57:175]),
        ]:
            report[reference][label] = {
                "equal": int((region == 0).sum()),
                "total": region.size,
                "mean_max_channel_delta": round(float(region.mean()), 3),
            }
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path)
    parser.add_argument("frames", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    text = json.dumps(compare(args.original, args.frames), indent=2)
    if args.output:
        args.output.write_text(text + "\n", encoding="utf-8")
    print(text)
