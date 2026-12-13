"""Compare native 240x320 MusicDeviceTest frames with local K770 captures."""
import argparse
import json
from pathlib import Path

from PIL import Image, ImageChops, ImageStat

# Ordered actions in files-recovery-a. Voice comes from the later preset run.
CASES = {
    "root": 69, "artists": 70, "albums": 73, "album-tracks": 74,
    "tracks": 78, "lists": 80, "name": 81, "picker": 82, "marked": 84,
    "tones": 87, "playlist": 88, "playlist-more": 89, "sort": 90,
    "delete-track": 99, "stopped": 107, "more": 108, "settings": 109,
    "mode": 110, "both": 112, "shuffle": 113, "normal": 121, "bass": 125,
    "treble": 126, "manual": 127, "adjusted": 128, "reopened": 132,
    "stereo-off": 137, "stereo-on": 138, "voice": 175,
}
BODY = (0, 28, 240, 290)


def body(path):
    with Image.open(path) as image:
        if image.size != (240, 320):
            raise ValueError(f"{path} has unexpected dimensions {image.size}")
        return image.convert("RGB").crop(BODY)


def compare(frames, references):
    results = {}
    for key, step in CASES.items():
        run = "files-final-b" if key == "voice" else "files-recovery-a"
        lcd = Path(run) / f"step-{step:03}.png"
        actual = body(frames / f"music27-{key}.png")
        expected = body(references / lcd)
        delta = ImageChops.difference(actual, expected)
        red, green, blue = delta.split()
        exact = ImageChops.lighter(ImageChops.lighter(red, green), blue).histogram()[0]
        area = delta.width * delta.height
        results[key] = dict(lcd=lcd.as_posix(), area_px=area, exact=exact,
                            exact_pct=round(100 * exact / area, 2),
                            mae=round(sum(ImageStat.Stat(delta).mean) / 3, 3))
    return results


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("frames", type=Path, help="directory with music27-*.png exports")
    parser.add_argument("references", type=Path, help="parent of files-recovery-a and files-final-b")
    args = parser.parse_args()
    print(json.dumps(compare(args.frames, args.references), indent=2))
