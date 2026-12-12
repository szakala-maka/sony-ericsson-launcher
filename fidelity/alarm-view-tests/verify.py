"""Read-only checks of original alarm LCD evidence. Requires Pillow and NumPy."""
import struct
import sys
from functools import lru_cache
from pathlib import Path

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "android-launcher/fidelity/editor-firmware-study"))
from search_bank import ASSETS, Image, decode, np, quant

CAPTURES = ROOT / "artifacts/native-offline-exhaustive/alarms-deep-retry"


@lru_cache(maxsize=24)
def lcd(step):
    with Image.open(CAPTURES / f"step-{step:03}.png") as image:
        assert image.size == (240, 320)
        return np.asarray(image.convert("RGB"), dtype=np.int32)


def check_icon(step, resource, left, top, *, start_x=0, height=None):
    raw = decode((ASSETS / "bank" / f"{resource}.icn").read_bytes())
    y, x = np.where(raw[:height, start_x:, 3] == 255)
    x += start_x
    assert len(x) > 0
    expected = quant(raw[y, x, :3][:, ::-1])
    actual = lcd(step)[top + y, left + x]
    np.testing.assert_array_equal(actual, expected, err_msg=f"step {step}, icon {resource}")
    return len(x)


def check_slots():
    table = (ASSETS / "english/slots.tbl").read_bytes()
    slots = {slot: code for code, slot in struct.iter_unpack("<II", table)}
    labels = {
        7240: "Silent mode", 7241: "No picture", 7244: "No time set",
        7247: "Alarm picture:", 7248: "Recurrent:", 7259: "Alarm signal:",
        7263: "Alarm sound", 7265: "Alarm text:", 7266: "Time:", 7268: "Alarm",
        7295: "No alarm sound", 7296: "Off", 7315: "Turn off", 7316: "Turn on",
    }
    labels.update({7269 + i: f"Alarm {i + 1}" for i in range(5)})
    for slot, label in labels.items():
        code = 0
        for char in label:
            code = (code * 31 + ord(char)) & 0xFFFFFFFF
        assert slots[slot] == code, (slot, label)
    return len(labels)


def main():
    checks = [
        (3, 62212, 4, 34), (31, 62214, 4, 34), (31, 62214, 4, 68),
        (31, 58846, 202, 68), (150, 62214, 4, 182),
        (6, 62210, 2, 30), (25, 62211, 2, 30), (25, 62216, 39, 30),
        (11, 58912, 4, 68), (12, 58916, 4, 68),
        (27, 58914, 4, 68), (27, 60983, 4, 99),
        (41, 60939, 22, 80), (45, 60239, 22, 86), (52, 62215, 22, 80),
        (118, 62213, 22, 95),
        (61, 60012, 46, 35), (61, 59954, 4, 68),
    ]
    checks.extend((167, 62212, 4, 68 + 57 * row) for row in range(4))
    pixels = sum(check_icon(*args) for args in checks)
    # The selected bell tab covers the left side of the inactive writing icon.
    pixels += check_icon(6, 62217, 50, 30, start_x=19)
    for step, resource, height in [(6, 59930, 23), (63, 59932, 22)]:
        pixels += check_icon(step, 59952, 4, 253, height=height)
        pixels += check_icon(step, resource, 29, 253, height=height)
    for step, top in [(3, 65), (162, 110), (150, 133), (158, 133)]:
        column = lcd(step)[:, 233]
        assert list(column[top]) == [238, 238, 238]
        assert np.all(column[top + 1:top + 155] == [213, 214, 213])
        assert list(column[top + 155]) == [148, 149, 148]
    assert np.all(lcd(150)[264, 57:175] == 255)
    for step in (25, 29):
        y, x = np.where(lcd(step)[163:217, 173:220].min(axis=2) < 10)
        assert (173 + x.min(), 163 + y.min(), np.ptp(x) + 1, np.ptp(y) + 1) == (180, 167, 33, 45)
    print(f"PASS: {pixels} opaque pixels, {check_slots()} slot hashes, scrollbar, divider, picture bounds")


if __name__ == "__main__":
    main()
