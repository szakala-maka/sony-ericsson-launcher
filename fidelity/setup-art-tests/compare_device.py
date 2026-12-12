"""Compare KeypadDeviceChecks samples with independently decoded wizard frames.

Run from the emulator project root with Pillow and NumPy. Argument is the folder
containing setup0..2.argb and keys-*.png exports from files/display-checks.
"""
import io
import json
from pathlib import Path
import sys
import tarfile

import numpy as np
from PIL import Image


def quantize(rgb):
    top = np.array([31, 63, 31])
    return ((rgb.astype(int) >> [3, 2, 3]) * 255 // top).astype(np.uint8)


def compare(samples):
    original = Path("artifacts/native-offline-settings-followup/first")
    decoded = Path("artifacts/android-launcher/fidelity-resources/extracted-v3/decoded/fs/tpa/preset/wizard")
    thm = Path("android-launcher/native-shell/src/main/assets/sony/custom/Theme_Sony Ericsson_6024.1.thm")
    with tarfile.open(thm) as archive:
        background = Image.open(io.BytesIO(archive.extractfile("navigation.png").read())).convert("RGB")
    background = background.crop((3, 65, 236, 175))
    report = {}
    for number, name in zip([70, 73, 74, 75, 76], ["setupTIMEQUESTION", "setupSIM", "demo0", "demo1", "demo2"]):
        expected = Image.open(next(original.glob("%03d-*.png" % number))).convert("RGB")
        actual = Image.open(samples / ("keys-" + name + ".png")).convert("RGB")
        diff = np.abs(np.asarray(expected).astype(int) - np.asarray(actual))
        assert not diff[:26].any(), name
        report[name] = dict(header_pixels=6240, exact_screen_pixels=int((diff.max(2) == 0).sum()))
        if number >= 74:
            rect = diff[65:175, 3:236]
            report[name].update(art_pixels=int((rect.max(2) == 0).sum()), max_error=int(rect.max()))
    for index, key in enumerate(["BACK", "LONG_BACK", "CLEAR"]):
        count = [51, 71, 51][index]
        data = np.fromfile(samples / ("setup%d.argb" % index), dtype=np.uint8).reshape(count, 110, 233, 4)
        assert np.all(data[:, :, :, 0] == 255)
        frames = sorted((decoded / ("SUG_" + key + "_KEY_IMG.gif")).glob("frame-*.png"))
        assert len(frames) == count
        for tick, path in enumerate(frames):
            image = Image.open(path).convert("RGBA")
            reference = background.copy()
            reference.paste(image, mask=image.getchannel("A"))
            expected = quantize(np.asarray(reference))
            actual = data[tick, :, :, 1:]
            assert np.array_equal(actual, expected), (key, tick, (expected != actual).sum())
        report[key] = dict(exact_frames=count, exact_pixels=count * 233 * 110)
    return report


if __name__ == "__main__":
    print(json.dumps(compare(Path(sys.argv[1])), indent=2))
