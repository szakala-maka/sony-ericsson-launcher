"""Run the Java 8 guide tests. Use --private to also check the original local HID archives."""
import argparse
from pathlib import Path
import subprocess
import tarfile
import tempfile
import xml.etree.ElementTree as ET


HERE = Path(__file__).resolve().parent
LAUNCHER = HERE.parents[1]
PROFILE = LAUNCHER / "native-shell/src/main/java/dev/k770/nativeui/remote/RemoteProfile.java"


def original_map(name):
    archive = (LAUNCHER.parent / "artifacts/android-launcher/fidelity-resources/extracted-v3"
               / "original-fs/tpa/system/loconn/remote/archive" / (name + ".hid"))
    with tarfile.open(archive) as source, source.extractfile(name + ".kcf") as config:
        keymap = ET.parse(config).getroot().find("KEYMAP")
    entries = []
    for key in keymap:
        if not key.tag.startswith("KEY_") or len(key) != 1 or key[0].tag != "ACTION" or len(key[0]) != 1:
            raise ValueError(f"Unexpected {name} key definition for {key.tag}")
        action = key[0][0]
        if action.tag != "KEYBOARD":
            raise ValueError(f"Unexpected {name} action for {key.tag}")
        modifiers = int(action.attrib["MODIFIERS"], 16)
        usage = int(action.attrib["USAGEID"], 16)
        entries.append(f"{key.tag[4:]}:{modifiers:02X}{usage:02X}")
    return " ".join(entries)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--private", action="store_true", help="compare all keys with local KCF files")
    args = parser.parse_args()
    originals = []
    if args.private:
        originals = [original_map(name) for name in ("Desktop", "MediaPlayer", "Presenter")]
    with tempfile.TemporaryDirectory(dir=HERE) as out:
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", out,
                        PROFILE, HERE / "RemoteProfileTest.java"], check=True)
        subprocess.run(["java", "-cp", out, "dev.k770.nativeui.remote.RemoteProfileTest",
                        *originals], check=True)


if __name__ == "__main__":
    main()
