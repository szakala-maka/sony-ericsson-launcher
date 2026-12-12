"""Compare unscaled Android KeypadDeviceChecks PNG exports to the original LCD and icon bank."""
import json
import sys
from pathlib import Path
from verify import GENERAL, SMS, bank, decode, frame, np, quant


def compare(folder):
    result = {}
    for label, source, icons, x, y, bounds in [
        ("writing", GENERAL / "076-writing-language-list.png", [58916]*7, 4, 68, (0, 64, 240, 281)),
        ("writingmarks", GENERAL / "078-writing-language-restored.png", [58912]*2 + [58916]*5, 4, 68, (0, 64, 240, 281)),
        ("writingpicker", SMS / "sms-hash-held.png", [58914] + [60983]*5, 18, 90, (13, 41, 226, 276)),
        ("writingoptions", SMS / "writing-options.png", [], 0, 0, (13, 44, 228, 272)),
    ]:
        device = frame(folder / ("keys-" + label + ".png"))
        original = frame(source)
        opaque = changed = 0
        for row, icon in enumerate(icons):
            a = decode(bank(icon))
            mask = a[:, :, 3] == 255
            top = y + row * 31
            pixels = device[top:top+25, x:x+25][mask]
            expected = quant(a[mask, :3][:, ::-1])
            assert np.array_equal(expected, original[top:top+25, x:x+25][mask])
            opaque += len(pixels)
            changed += int((pixels != expected).any(1).sum())
        left, top, right, bottom = bounds
        diff = (device != original).any(2)[top:bottom, left:right]
        result[label] = dict(opaque=opaque, opaque_changes=changed, size=int(diff.size), differences=int(diff.sum()))
    for name in ("picker", "reveal"):
        images = [frame(folder / ("keys-" + name + str(i) + ".png")) for i in range(11)]
        count = len({im.tobytes() for im in images})
        assert count >= 8, (name, count)
        result[name] = dict(samples=len(images), distinct=count)
    return result


if __name__ == "__main__":
    print(json.dumps(compare(Path(sys.argv[1])), indent=2))
