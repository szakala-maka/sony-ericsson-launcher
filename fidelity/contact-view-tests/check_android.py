"""Verify original phonebook icon placement on the Android comparison frames."""
import argparse
import io
from pathlib import Path
import struct
import zlib

from PIL import Image

BANK = Path(__file__).resolve().parents[2] / "native-shell/src/main/assets/sony/bank"


def compare(frames, name, number, x, y):
    raw = (BANK / f"{number}.icn").read_bytes()
    width, height = struct.unpack_from("<HH", raw, 1)
    if raw[11] == 0x5A:
        pixels = zlib.decompress(raw[12:])
    elif raw[11] == 0x89:
        with Image.open(io.BytesIO(raw[12:])) as png:
            pixels = png.convert("RGBA").tobytes()
    else:
        raise ValueError(f"Unknown icon format {number}")
    if len(pixels) != 4 * width * height:
        raise ValueError(f"Incorrect icon size {number}")
    matched = 0
    with Image.open(frames / f"book26-{name}.png") as frame:
        if frame.size != (240, 320):
            raise ValueError(f"Expected 240 by 320 frame for {name}")
        actual = frame.convert("RGB").load()
        for i, (blue, green, red, alpha) in enumerate(struct.iter_unpack("4B", pixels)):
            if alpha != 255:
                continue
            # Apply the launcher's channel order and RGB565 quantization.
            rgb = (red // 8 * 255 // 31, green // 4 * 255 // 63, blue // 8 * 255 // 31)
            pos = x + i % width, y + i // width
            if actual[pos] != rgb:
                raise AssertionError(f"{name} icon {number} at {pos} got {actual[pos]}, expected {rgb}")
            matched += 1
    return matched


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("frames", type=Path, help="Local directory of book26-*.png exports")
    frames = parser.parse_args().frames
    checks = [
        ("new", 60270, 2, 30), ("email", 60256, 39, 30), ("media", 60276, 87, 30),
        ("work", 60247, 135, 30), ("info", 60260, 172, 30),
        ("type", 60268, 4, 68), ("type", 60259, 4, 99), ("type", 60305, 4, 130),
        ("type", 60258, 4, 161), ("type", 60272, 4, 192),
        ("name", 60214, 10, 80), ("number", 60185, 10, 80), ("birthday", 60203, 10, 80),
        ("mobile", 60269, 4, 127), ("mobile", 60268, 4, 184), ("reader", 60269, 4, 48),
        ("reader", 60268, 4, 100), ("reader", 60305, 4, 131), ("reader", 60255, 4, 162),
        ("reader", 60304, 4, 193),
    ]
    total = sum(compare(frames, *spec) for spec in checks)
    if total != 12807:
        raise AssertionError(f"Unexpected opaque pixel count {total}")
    print(f"PASS {len(checks)} Android placements, {total} opaque icon pixels")


if __name__ == "__main__":
    main()
