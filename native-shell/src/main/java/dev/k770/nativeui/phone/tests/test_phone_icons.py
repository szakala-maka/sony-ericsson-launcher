"""Match every opaque source pixel to the retained LCD. Requires Pillow and numpy."""
from pathlib import Path
import sys

sys.dont_write_bytecode = True
launcher = next(p for p in Path(__file__).resolve().parents if p.name == "android-launcher")
sys.path.insert(0, str(launcher / "fidelity/editor-firmware-study"))
from search_bank import ASSETS, ROOT, Image, decode, np, quant


def test_phone_icons():
    capture = ROOT / "artifacts/native-offline-exhaustive/pim-followup-01"
    cases = [(796, icon, 4, 68+31*i) for i, icon in enumerate((60268,60259,60305,60258,60272))]
    cases += [(903,58914,4,68),(903,60983,4,99),(903,60268,31,68),(903,60305,31,99),
              (936,60334,2,35),(936,60268,19,127),(904,60305,19,127)]
    for step, icon, x, y in cases:
        with Image.open(capture / f"step-{step}.png") as lcd:
            frame = np.asarray(lcd.convert("RGB"))
        rgba = decode((ASSETS / f"bank/{icon}.icn").read_bytes())
        assert rgba.shape == (25,25,4)
        mask = rgba[...,3] == 255
        assert mask.any()
        assert np.array_equal(frame[y:y+25,x:x+25][mask], quant(rgba[...,2::-1][mask])), (step, icon)
    speed = ROOT / "artifacts/native-offline-exhaustive/settings-deep-b"
    digits = (60293,60301,60299,60289,60287,60297,60295,60285,60291)
    grid = [(504,icon,5+75*(i%3),110+57*(i//3)) for i,icon in enumerate(digits)]
    grid += [(505,60268,4,95),(507,60268,102,63),(507,60284,5,110),
             (507,60294,5,110),(511,60939,22,66)]
    for step, icon, x, y in grid:
        with Image.open(speed / f"step-{step}.png") as lcd:
            frame = np.asarray(lcd.convert("RGB"))
        rgba = decode((ASSETS / f"bank/{icon}.icn").read_bytes())
        h, w = rgba.shape[:2]
        mask = rgba[...,3] == 255
        if icon == 60284:  # small 1 overlaps the contact silhouette
            mask &= decode((ASSETS / "bank/60294.icn").read_bytes())[...,3] == 0
        assert mask.any()
        assert np.array_equal(frame[y:y+h,x:x+w][mask], quant(rgba[...,2::-1][mask])), (step, icon)
    print(f"PASS: {len(cases)+len(grid)} phone icon placements")


if __name__ == "__main__":
    test_phone_icons()
