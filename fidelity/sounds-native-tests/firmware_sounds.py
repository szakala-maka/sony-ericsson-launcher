"""Audit the native sound pack. --pack copies missing originals after inventory verification."""
from argparse import ArgumentParser
from collections import Counter
from hashlib import sha256
import json
from pathlib import Path, PurePosixPath
import subprocess

ROOT = Path(__file__).resolve().parents[3]
SOURCE = ROOT / "artifacts/android-launcher/fidelity-resources/extracted-v3"
TARGET = ROOT / "android-launcher/native-shell/src/main/assets/sony/sounds"
EXPECTED = {".3gp": 49, ".amr": 2, ".mp3": 1, ".mid": 2, ".m4a": 1}


def include(path):
    directory = str(path.parent)
    return (
        directory == "original-fs/tpa/preset/system/sound" and path.suffix in (".3gp", ".amr")
        or directory == "original-fs/tpa/user/music" and path.suffix in (".mid", ".m4a")
        or str(path) == "original-fs/tpa/preset/system/settings/STARTUP_SOUND_SEMC.mp3"
    )


def compare(path, data, pack):
    if path.is_symlink() or path.resolve().parent != TARGET.resolve():
        raise ValueError(f"Unexpected destination {path}")
    if pack and not path.exists():
        with path.open("xb") as stream:
            stream.write(data)
    if path.read_bytes() != data:
        raise ValueError(f"Review differing asset {path.name}")


def main():
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--pack", action="store_true")
    parser.add_argument("--decode", action="store_true", help="Decode non-MIDI audio with FFmpeg")
    options = parser.parse_args()
    inventory = (SOURCE / "inventory.json").read_bytes()
    records = json.loads(inventory)
    originals = {row["original"]["path"]: row["original"] for row in records["files"]}
    entries = []
    data = {}
    for row in sorted(records["output_files"], key=lambda item: item["path"]):
        path = PurePosixPath(row["path"])
        if not include(path):
            continue
        source = SOURCE / path
        if source.is_symlink() or not source.resolve().is_relative_to(SOURCE.resolve()):
            raise ValueError(f"Invalid source {path}")
        raw = source.read_bytes()
        digest = sha256(raw).hexdigest()
        for expected in (row, originals[str(path)]):
            if (len(raw), digest) != (expected["bytes"], expected["sha256"]):
                raise ValueError(f"Inventory mismatch {path}")
        if path.suffix == ".mid" and not raw.startswith(b"MThd\0\0\0\6"):
            raise ValueError(f"Invalid MIDI header {path}")
        data[path.name] = raw
        entries.append(dict(path=f"sounds/{path.name}", original_export_path=str(path),
                            bytes=len(raw), sha256=digest))
    if len(entries) != len(data) or Counter(Path(n).suffix for n in data) != EXPECTED:
        raise ValueError("Unexpected filename collision or inventory composition")
    provenance = dict(kind="original-factory-sounds", source_inventory_sha256=sha256(inventory).hexdigest(),
                      resources=entries, contains_firmware_executable=False, transcoded=False)
    data["provenance.json"] = (json.dumps(provenance, indent=2) + "\n").encode()
    if options.pack:
        TARGET.mkdir(parents=True, exist_ok=True)
    for name, raw in data.items():
        dest = TARGET / name
        compare(dest, raw, options.pack)
        if options.decode and dest.suffix not in (".json", ".mid"):
            # Some 3GP containers have overlapping packet timestamps. Check decoded
            # samples, keeping the original timestamps and bytes in the pack untouched.
            subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-xerror", "-i", str(dest),
                            "-map", "0:a:0", "-af", "asetpts=N/SR/TB", "-f", "null", "-"], check=True)
    if {child.name for child in TARGET.iterdir()} != set(data):
        raise ValueError("Unexpected files in the packaged sound directory")
    print(f"{len(entries)} original sounds, {sum(r['bytes'] for r in entries)} bytes, "
          f"provenance SHA-256 {sha256(data['provenance.json']).hexdigest()}")


if __name__ == "__main__":
    main()
