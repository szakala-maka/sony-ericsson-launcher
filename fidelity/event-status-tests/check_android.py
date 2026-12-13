"""Check captured API 36 frames against the original Sony icon bank."""
import argparse
import io
from pathlib import Path
import struct
import zlib

from PIL import Image

BANK = Path(__file__).resolve().parents[2] / "native-shell/src/main/assets/sony/bank"


def check_icon(frame, x0, y0, rid):
    data = (BANK / f"{rid}.icn").read_bytes()
    w, h = struct.unpack_from("<HH", data, 1)
    assert w in (25, 26) and h in (24, 25) and data[11] in (0x5a, 0x89)
    if data[11] == 0x5a:
        raw = zlib.decompress(data[12:])
    else:
        with Image.open(io.BytesIO(data[12:])) as icon:
            raw = icon.convert("RGBA").tobytes()
    assert len(raw) == w * h * 4
    opaque = 0
    for i, (b, g, r, a) in enumerate(struct.iter_unpack("4B", raw)):
        if a != 255:
            continue
        x, y = x0 + i % w, y0 + i // w
        expected = ((r >> 3) * 255 // 31, (g >> 2) * 255 // 63, (b >> 3) * 255 // 31)
        assert frame.getpixel((x, y)) == expected, (rid, x, y)
        opaque += 1
    assert opaque > 0
    return opaque


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path, help="AppEventsDeviceTest display-checks directory")
    folder = parser.parse_args().folder
    total = 0
    for name, positions in (
        ("status", [(32, 2, 58868), (60, 2, 60839), (88, 2, 60974)]),
        ("selected", [(18, 122, 60836), (18, 153, 58866), (18, 184, 61026)]),
    ):
        with Image.open(folder / f"events30-{name}.png") as image:
            assert image.size == (240, 320)
            frame = image.convert("RGB")
        for position in positions:
            total += check_icon(frame, *position)
    print(f"PASS {total} opaque pixels across six Android icon placements")
