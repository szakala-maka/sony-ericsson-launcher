"""Cross-check factory data in a locally built launcher APK using the production decoders."""
from pathlib import Path
import argparse
import hashlib
import json
import struct
import subprocess
import tempfile
import zipfile


def check(archive):
    def asset(name):
        return archive.read("assets/sony/" + name)

    descriptors = json.loads(asset("linked/symbol-descriptors.json"))
    for name in ("text", "icons"):
        pairs = list(struct.iter_unpack("<II", asset("linked/" + name + ".tbl")))
        assert [list(pair) for pair in pairs] == descriptors[name]["pairs"]
    assert not descriptors["icons"]["collisions"]
    index = bytearray()
    bank = json.loads(asset("bank/provenance.json"))["records"]
    assert len({row["id"] for row in bank}) == len(bank) == 1926
    for row in sorted(bank, key=lambda x: x["id"]):
        data = asset(f"bank/{row['id']}.icn")
        digest = hashlib.sha256(data).digest()
        assert len(data) == row["bytes"] and digest.hex() == row["sha256"]
        index.extend(struct.pack(">II", row["id"], len(data)) + digest)
    for row in descriptors["text"]["collisions"]:
        symbol = row["symbol"].encode("ascii")
        index.extend(struct.pack(">IIH", row["hash"], row["id"], len(symbol)) + symbol)
    assert index == archive.read("assets/lookup.bin")
    print("PASS symbol tables, exact names and 1,926 bank SHA-256 records")

    here = Path(__file__).resolve().parent
    ui = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui"
    with tempfile.TemporaryDirectory() as folder:
        root = Path(folder)
        theme, cache = root / "source.thm", root / "factory.bin"
        theme.write_bytes(asset("custom/Theme_Sony Ericsson_6024.1.thm"))
        cache.write_bytes(archive.read("assets/factory.bin"))
        files = [ui / (name + ".java") for name in ("OriginalTheme", "OriginalGif", "OriginalPng", "FactoryArtwork")]
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", root,
                        *files, here / "FactoryCheck.java"], check=True)
        subprocess.run(["java", "-Xmx64m", "-cp", root, "dev.k770.nativeui.FactoryCheck",
                        theme, cache], check=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    with zipfile.ZipFile(parser.parse_args().apk) as apk:
        check(apk)
