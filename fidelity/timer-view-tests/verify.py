"""Verify Timer artwork and text geometry against the preserved 240 x 320 LCD frames."""
import struct
import sys
import tarfile
from functools import lru_cache
from pathlib import Path

from PIL import ImageDraw, ImageFont

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "android-launcher/fidelity/editor-firmware-study"))
from search_bank import ASSETS, Image, decode, np, quant

LIVE = ROOT / "artifacts/native-offline-exhaustive/utilities-live"
FONT = ASSETS / "fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf"


@lru_cache(maxsize=24)
def lcd(step):
    with Image.open(LIVE / f"step-{step:03}.png") as frame:
        assert frame.size == (240, 320)
        return np.array(frame.convert("RGB"))


def icon(step, resource, left, top):
    rgba = decode((ASSETS / "bank" / f"{resource}.icn").read_bytes())
    y, x = np.where(rgba[..., 3] == 255)
    expected = quant(rgba[y, x, :3][:, ::-1])
    np.testing.assert_array_equal(lcd(step)[top + y, left + x], expected)
    return len(x)


def panel():
    with tarfile.open(ASSETS / "custom/Theme_Sony Ericsson_6024.1.thm") as theme:
        rgba = np.array(Image.open(theme.extractfile("Input2.png")).convert("RGBA"))
    assert rgba.shape == (226, 240, 4)
    visible = rgba[..., 3] == 255
    visible[16:96, 10:120] = False  # Context icon
    visible[100:204, 40:200] = False  # Time and format hint
    np.testing.assert_array_equal(lcd(48)[64:290][visible], quant(rgba[visible, :3]))
    return int(visible.sum())


def check_time(step, value, standby=False):
    # Compare glyph silhouettes separately from icon equality. FreeType and the LCD
    # differ at antialiased edges, especially on the two small standby colons.
    frame = lcd(step)
    mask = Image.new("L", (240, 320))
    draw = ImageDraw.Draw(mask)
    if standby:
        font = ImageFont.truetype(str(FONT), 21)
        draw.text((25, 285), value, 255, font=font, anchor="ls")
        region = np.s_[268:287, 25:103]
        ink = frame[..., 1] > 110
        assert np.any(np.all(frame[region] == (222, 218, 222), axis=2))
    else:
        font = ImageFont.truetype(str(FONT), 36)
        for x, char in zip((54, 73, 92, 100, 119, 138, 146, 165), value):
            draw.text((x, 207), char, 255, font=font, anchor="ls")
        region = np.s_[180:210, 53:185]
        ink = frame[..., 0] < 225
        grey = step in (63, 64, 66, 67)
        for x in (146, 165):
            assert frame[180:210, x:x + 19, 0].min() == (213 if grey else 8)
    actual = ink[region]
    expected = np.asarray(mask)[region] > 90
    overlap = (actual & expected).sum() / (actual | expected).sum()
    assert overlap > (0.85 if standby else 0.79), (step, value, overlap)
    return overlap


def main():
    slots = set(struct.iter_unpack("<II", (ASSETS / "english/slots.tbl").read_bytes()))
    for label, slot in (("HH:MM:SS", 2207), ("Start", 2278), ("Turn off", 7315)):
        code = 0
        for char in label:
            code = (code * 31 + ord(char)) & 0xFFFFFFFF
        assert (code, slot) in slots

    editor = {48: "00:00:00", 49: "00:00:03", 53: "00:00:03", 54: "00:00:00",
              63: "00:51:00", 64: "00:51:20", 66: "00:00:00", 67: "00:00:05",
              69: "00:02:00", 72: "00:02:00", 73: "00:04:00", 76: "00:04:00"}
    standby = {50: "00:00:01", 51: "00:00:01", 55: "00:00:00", 71: "00:01:58", 75: "00:03:59"}
    for step in editor:
        assert icon(step, 60207, 10, 80) == 2638
    for step in standby:
        assert icon(step, 62209, 5, 267) == 241
    assert panel() == 25623
    body = min(check_time(i, value) for i, value in editor.items())
    home = min(check_time(i, value, True) for i, value in standby.items())
    print(f"PASS {len(editor)} editor and {len(standby)} standby frames, panel, icons, "
          f"3 labels. Minimum glyph mask overlap {body:.1%} / {home:.1%}.")


if __name__ == "__main__":
    main()
