"""Differential native LNG/name-table check against exact recovered originals."""
from __future__ import annotations

import argparse
import base64
import hashlib
import json
from pathlib import Path
import subprocess
import sys


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project_root", type=Path)
    args = parser.parse_args()
    root = args.project_root.resolve(strict=True)
    sys.path.insert(0, str(root))
    from k770.firmware import load_firmware
    original = root / "artifacts/android-launcher/resource-linker/linked-v1"
    language = json.loads((original / "language-en.json").read_text(encoding="utf-8"))
    links = json.loads((original / "menu-links.json").read_text(encoding="utf-8"))
    tables = json.loads((original / "original-symbol-tables.json").read_text(encoding="utf-8"))
    output = root / "artifacts/android-launcher/native-language-tests"
    output.mkdir(parents=True, exist_ok=True)
    encoded = (root / "android-launcher/native-shell/src/main/assets/sony/fs/tpa/preset/system/language/en.lng").read_bytes()
    if hashlib.sha256(encoded).hexdigest() != language["sha256"]:
        raise ValueError("Original compressed language source changed")
    (output / "en.lng").write_bytes(encoded)
    lines = []
    for row in language["rows"]:
        data = base64.b64encode(row["text"].encode("utf-16le", errors="surrogatepass")).decode("ascii")
        lines.append(f'{row["id"]}\t{row["bit_start"]}\t{row["bit_end"]}\t{row["length"]}\t{data}')
    (output / "strings.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8")
    firmware = load_firmware(root / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn")
    if firmware.sha256 != "86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52":
        raise ValueError("Original MAIN identity changed")
    for kind, group in (("icons", "icons"), ("text", "labels")):
        table = tables[kind]
        data = firmware.read(table["table_address"], table["count"] * 8)
        (output / f"{kind}.bin").write_bytes(data)
        rows = [f'{row["symbol"]}\t{row["hash"]}\t{row["id"]}\t{row["lookup"]}' for row in links[group]]
        (output / f"{kind}.tsv").write_text("\n".join(rows) + "\n", encoding="utf-8")
    classes = output / "classes"
    classes.mkdir(exist_ok=True)
    source = root / "android-launcher/native-shell/src/main/java/dev/k770/nativeui"
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", str(classes),
                    str(source / "OriginalLanguage.java"), str(source / "OriginalSymbolTable.java"),
                    str(root / "android-launcher/fidelity/LanguageFormatTest.java")], check=True)
    subprocess.run(["java", "-cp", str(classes), "dev.k770.nativeui.LanguageFormatTest", str(output)], check=True)


if __name__ == "__main__":
    main()
