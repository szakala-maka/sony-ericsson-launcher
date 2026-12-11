"""Package recovered original symbol tables/icon records for a native resource provider."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT))
from k770.firmware import load_firmware


def main() -> None:
    linked = ROOT / "artifacts/android-launcher/resource-linker/linked-v2"
    output = ROOT / "android-launcher/native-shell/src/main/assets/sony/linked"
    output.mkdir(parents=True, exist_ok=True)
    main = load_firmware(ROOT / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn")
    if main.sha256 != "86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52":
        raise ValueError("Original MAIN identity changed")
    tables = json.loads((linked / "original-symbol-tables.json").read_text(encoding="utf-8"))
    links = json.loads((linked / "menu-links.json").read_text(encoding="utf-8"))
    files = []

    def write(name: str, data: bytes, provenance: dict) -> None:
        target = output / name
        target.parent.mkdir(parents=True, exist_ok=True)
        if target.exists() and target.read_bytes() != data:
            raise FileExistsError(f"Refusing to overwrite changed original linked bytes: {target}")
        if not target.exists():
            with target.open("xb") as stream:
                stream.write(data)
        files.append(dict(path=name, bytes=len(data), sha256=hashlib.sha256(data).hexdigest(), **provenance))

    for kind in ("icons", "text"):
        table = tables[kind]
        data = main.read(table["table_address"], table["count"] * 8)
        write(f"{kind}.tbl", data, dict(original_address=table["table_address"], count=table["count"]))
    for icon in links["icons"]:
        name = f'{icon["id"]}.bin'
        data = (linked / "original-icon-records" / name).read_bytes()
        if main.read(icon["image_address"], len(data)) != data:
            raise ValueError(f'Original icon bytes changed: {icon["symbol"]}')
        write(f'icons/{icon["id"]}.icn', data, dict(original_address=icon["image_address"], symbol=icon["symbol"], id=icon["id"]))
    write("menu-links.json", (linked / "menu-links.json").read_bytes(), dict(kind="derived exact original table linkage"))
    write("symbol-descriptors.json", (linked / "original-symbol-tables.json").read_bytes(), dict(kind="derived original descriptors/collision names"))
    manifest = dict(kind="source-backed-original-resource-linkage", original_main_sha256=main.sha256, files=files,
                    emulator_included=False, firmware_executable_included=False)
    encoded = (json.dumps(manifest, indent=2) + "\n").encode("utf-8")
    target = output / "provenance.json"
    if target.exists() and target.read_bytes() != encoded:
        raise FileExistsError("Existing original linkage manifest differs; do not silently repin")
    if not target.exists():
        target.write_bytes(encoded)
    print(json.dumps({"files": len(files), "bytes": sum(row["bytes"] for row in files), "output": str(output)}))


if __name__ == "__main__":
    main()
