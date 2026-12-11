"""Copy verified, original factory resources for the native launcher, never the emulator."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path


def sha(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("project_root", type=Path)
    args = parser.parse_args()
    root = args.project_root.resolve(strict=True)
    original = root / "artifacts/android-launcher/fidelity-resources/extracted-v3"
    inventory = json.loads((original / "inventory.json").read_text(encoding="utf-8"))
    output = root / "android-launcher/native-shell/src/main/assets/sony"
    output.mkdir(parents=True, exist_ok=True)
    approved = {entry["path"]: entry for entry in inventory["output_files"]}
    selected = []
    for phone_path in (
        "tpa/preset/system/fonts/fonts.xml", "tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf",
        "tpa/preset/system/fonts/Sans-Serif_Europe_Bd.ttf", "tpa/preset/system/menu/menu.ml",
        "tpa/system/layout/layout.xml", "tpa/system/layout/cale_ui_layout.xml",
        "tpa/system/layout/CallInput.xml", "tpa/system/layout/CallStatusInfo.xml",
        "tpa/preset/system/language/en.lng", "tpa/user/theme/Aperture.thm",
        "tpa/user/theme/Clarity.thm", "tpa/user/theme/Grid line.thm",
    ):
        selected.append(("original-fs/" + phone_path, "fs/" + phone_path))
    for image in inventory["main_images"]:
        selected.append((image["original"]["path"], "main/" + Path(image["original"]["path"]).name))
    records = []
    for source_name, target_name in selected:
        if source_name not in approved:
            raise ValueError(f"Not in verified original export: {source_name}")
        source = original / source_name
        data = source.read_bytes()
        if sha(data) != approved[source_name]["sha256"]:
            raise ValueError(f"Original export hash mismatch: {source_name}")
        target = output / target_name
        if target.is_file() and target.read_bytes() != data:
            raise FileExistsError(f"Refusing to overwrite a changed resource: {target}")
        target.parent.mkdir(parents=True, exist_ok=True)
        if not target.exists():
            with target.open("xb") as stream:
                stream.write(data)
        records.append({"path": target_name, "original_export_path": source_name,
                        "bytes": len(data), "sha256": sha(data)})
    manifest = {"kind": "original-k770-native-ui-resources", "sources": inventory["sources"],
                "resources": records, "contains_emulator": False, "contains_firmware_executable": False,
                "internal_main_symbol_mapping": "unresolved; image addresses are not invented symbol IDs",
                "native_ui_fidelity": "not yet established"}
    manifest_path = output / "provenance.json"
    encoded = (json.dumps(manifest, indent=2) + "\n").encode("utf-8")
    if manifest_path.exists() and manifest_path.read_bytes() != encoded:
        raise FileExistsError("Existing resource-pack manifest differs; do not silently repin it")
    if not manifest_path.exists():
        manifest_path.write_bytes(encoded)
    print(json.dumps({"resources": len(records), "bytes": sum(r["bytes"] for r in records),
                      "emulator": False, "output": str(output), "manifest_sha256": sha(encoded)}))


if __name__ == "__main__":
    main()
