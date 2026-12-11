"""Compare native Java PNG raw sample decoding against independent Pillow originals."""
from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import subprocess
from PIL import Image


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project_root", type=Path)
    args = parser.parse_args()
    root = args.project_root.resolve(strict=True)
    originals = root / "artifacts/android-launcher/fidelity-resources/extracted-v3"
    paths = sorted((originals / "original-main").glob("*.png"))
    paths += sorted((originals / "themes").glob("*/*.png"))
    paths += sorted((originals / "original-fs").rglob("*.png"))
    output = root / "artifacts/android-launcher/native-png-tests"
    output.mkdir(parents=True, exist_ok=True)
    rows = []
    for path in paths:
        if not path.read_bytes().startswith(b"\x89PNG\r\n\x1a\n"):
            print(f"Non-PNG archive member preserved, excluded from PNG decoding: {path.name}")
            continue
        with Image.open(path) as image:
            rgba = image.convert("RGBA")
            rows.append(f"{path}\t{rgba.width}\t{rgba.height}\t{hashlib.sha256(rgba.tobytes()).hexdigest()}")
    manifest = output / "originals.tsv"
    manifest.write_text("\n".join(rows) + "\n", encoding="utf-8")
    classes = output / "classes"
    classes.mkdir(exist_ok=True)
    source = root / "android-launcher/native-shell/src/main/java/dev/k770/nativeui/OriginalPng.java"
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", str(classes), str(source),
                    str(root / "android-launcher/fidelity/PngFormatTest.java")], check=True)
    subprocess.run(["java", "-cp", str(classes), "dev.k770.nativeui.PngFormatTest", str(manifest)], check=True)


if __name__ == "__main__":
    main()
