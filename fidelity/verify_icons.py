"""Compare native Java original icon decoder to independently decoded source-backed PNGs."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import subprocess
from PIL import Image


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project_root", type=Path)
    args = parser.parse_args()
    root = args.project_root.resolve(strict=True)
    originals = root / "artifacts/android-launcher/resource-linker/linked-v2"
    bank = json.loads((originals / "icon-bank.json").read_text(encoding="utf-8"))
    output = root / "artifacts/android-launcher/native-icon-tests"
    output.mkdir(parents=True, exist_ok=True)
    rows = []
    for record in bank["records"]:
        source = originals / "original-icon-records" / f'{record["id"]}.bin'
        if hashlib.sha256(source.read_bytes()).hexdigest() != record["sha256"]:
            raise ValueError(f'Original icon record changed: {record["id"]}')
        image = record["image"]
        if image.get("status") == "undecoded":
            rows.append(f"{source}\tunsupported")
            continue
        with Image.open(originals / image["path"]) as decoded:
            rgba = decoded.convert("RGBA")
            rows.append(f'{source}\t{rgba.width}\t{rgba.height}\t{image["x_offset"]}\t{image["y_offset"]}\t{hashlib.sha256(rgba.tobytes()).hexdigest()}')
    manifest = output / "originals.tsv"
    manifest.write_text("\n".join(rows) + "\n", encoding="utf-8")
    classes = output / "classes"
    classes.mkdir(exist_ok=True)
    java = root / "android-launcher/native-shell/src/main/java/dev/k770/nativeui"
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", str(classes),
                    str(java / "OriginalPng.java"), str(java / "OriginalIcon.java"),
                    str(root / "android-launcher/fidelity/IconFormatTest.java")], check=True)
    subprocess.run(["java", "-cp", str(classes), "dev.k770.nativeui.IconFormatTest", str(manifest)], check=True)


if __name__ == "__main__":
    main()
