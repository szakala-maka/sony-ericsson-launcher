"""Verify native GIF decoding against existing independent customization PNG frames."""
from pathlib import Path
import argparse
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project_root", type=Path)
    root = parser.parse_args().project_root.resolve(strict=True)
    source = root / "android-launcher/native-shell/src/main/java/dev/k770/nativeui"
    with tempfile.TemporaryDirectory(prefix="k770-gif-tests-") as output:
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                        "-d", output, str(source / "OriginalGif.java"),
                        str(source / "OriginalPng.java"), str(source / "OriginalTheme.java"),
                        str(root / "android-launcher/fidelity/GifFormatTest.java")], check=True)
        subprocess.run(["java", "-cp", output, "dev.k770.nativeui.GifFormatTest", str(root)], check=True)


if __name__ == "__main__":
    main()
