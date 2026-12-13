"""Check RadioDeviceTest captures against the packaged K770 panel and glyphs.

Run with Python, Pillow and NumPy on the factory theme with original LCD colors.
The directory must contain the radio47-*.png exports from RadioDeviceTest.
"""
import argparse
import io
from pathlib import Path
import struct
import tarfile
import zlib

import numpy as np
from PIL import Image


SONY = Path(__file__).resolve().parents[2] / "native-shell/src/main/assets/sony"


def icon(number):
    data = (SONY / "bank" / f"{number}.icn").read_bytes()
    assert data[0] == 0xAA and data[11] == ord("Z")
    size = struct.unpack_from("<HH", data, 1)
    return Image.frombytes("RGBA", size, zlib.decompress(data[12:]), "raw", "BGRA")


def blend(canvas, number, x, y):
    """Premultiply the original icon, then composite as on the software Canvas."""
    source = np.asarray(icon(number), dtype=np.int32)
    height, width = source.shape[:2]
    region = canvas[y:y + height, x:x + width]
    alpha = source[:, :, 3:]
    region[:] = ((source[:, :, :3] * alpha + 127) // 255
                 + ((region * (256 - alpha)) >> 8))
    return region


def lcd(rgb):
    return (rgb >> np.array([3, 2, 3])) * 255 // np.array([31, 63, 31])


def verify(folder):
    def read(name):
        with Image.open(folder / f"radio47-{name}.png") as image:
            assert image.size == (240, 320)
            return np.asarray(image.convert("RGB"))

    with tarfile.open(SONY / "custom/Theme_Sony Ericsson_6024.1.thm") as theme:
        member = next(m for m in theme if m.name.endswith("navigation.png"))
        data = theme.extractfile(member).read()
    with Image.open(io.BytesIO(data)) as background:
        canvas = np.array(background.convert("RGB"), dtype=np.int32)
    blend(canvas, 60135, 0, 28)
    home, selected = read("home"), read("selected")
    for frame in (home, lcd(canvas)):
        ticks = np.where(frame[240].max(axis=1) < 8)[0].tolist()
        assert ticks == [36, *range(40, 201, 8)], ticks

    def check(number, x, y):
        expected = lcd(blend(canvas, number, x, y))
        height, width = expected.shape[:2]
        actual = selected[y:y + height, x:x + width]
        assert np.array_equal(actual, expected), (number, x, y)
        return x + width

    # Channel 01 at 101.7 MHz. The artwork spans 87.5 to 108 MHz in 164 pixels.
    pointer = 36 + round((101.7 - 87.5) * 8)
    check(60138, pointer - 7, 228)
    x = 14
    for glyph in (60140, 60139, 60140, 60149, 60146):
        x = check(glyph, x, 70)
    check(60151, 195, 75)
    check(60152, 208, 75)
    # Ignore the live status bar.
    assert np.array_equal(home[28:], read("removed")[28:])
    assert np.array_equal(read("saved")[28:], read("returned")[28:])
    print("PASS scale, pointer, 101.7, position 01, Back and app removal")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    verify(parser.parse_args().folder)
