"""Check the command art. With --private, reproduce the crops from the three local HID archives."""
import argparse
import hashlib
from pathlib import Path
import tarfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
sheet = launcher / "native-shell/src/main/assets/sony/remote-actions.png"
assert hashlib.sha256(sheet.read_bytes()).hexdigest() == "4be605a62dfaef6fe35fdf40d555318e344f58417789abd87103184654144f10"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--private", action="store_true")
if parser.parse_args().private:
    from PIL import Image
    root = launcher.parent / "artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs/tpa/system/loconn/remote/archive"
    output = Image.new("RGBA", (56, 26 * 29))
    row = 0
    for name, count in (("Desktop", 12), ("MediaPlayer", 7), ("Presenter", 6)):
        with tarfile.open(root / (name + ".hid")) as archive:
            image = next(p for p in archive if p.name.lower().endswith(".png"))
            with archive.extractfile(image) as data:
                im = Image.open(data).convert("RGBA")
        assert im.size == (240, 320)
        for i in range(count):
            if name == "Desktop":
                x = [17, 94, 171][i % 3]
                y = [159, 194, 228, 263][i // 3]
                tile = im.crop((x, y, x + 56, y + 26))
            else:
                x = ([5, 65, 124] if name == "MediaPlayer" else [0, 67, 133])[i % 3]
                y = ([151, 181, 209] if name == "MediaPlayer" else [153, 181])[i // 3]
                tile = im.crop((x, y, x + 52, y + 23)).resize((56, 26), Image.Resampling.LANCZOS)
            output.paste(tile, (0, row * 26))
            row += 1
        if name != "Desktop":
            for y in ([18, 67] if name == "MediaPlayer" else [22, 71]):
                tile = im.crop((204, y, 227, y + (25 if name == "MediaPlayer" else 30))).resize((20, 26), Image.Resampling.LANCZOS)
                output.paste(tile, (18, row * 26))
                row += 1
    assert row == 29 and output.tobytes() == Image.open(sheet).convert("RGBA").tobytes()
    print("PASS 29 command tiles from original profile images")
print("PASS packaged artwork digest")
