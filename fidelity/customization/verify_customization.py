"""Read-only independent ZIP/TAR/artifact pixel verification; no guest needed."""
import argparse
import hashlib
import io
import json
from pathlib import Path
import sys
import tarfile
import zipfile

sys.dont_write_bytecode = True
from extract_customization import ROOT, ALLOWED, SOURCE, archive_name, _no_link, Image


def digest(body):
    return hashlib.sha256(body).hexdigest()


def verify(output):
    output = output.absolute()
    for path in (*reversed(output.parents), output):
        _no_link(path)
    if not output.resolve().is_relative_to(ALLOWED.resolve()):
        raise ValueError("Verification root outside allowed artifacts")
    manifest = json.loads((output / "manifest.json").read_bytes())
    source = (ROOT / SOURCE).read_bytes()
    assert digest(source) == manifest["source"]["sha256"] == "eb19fe671ccf24d259375ca6a9bf9b77d1e59a90af61db09fd0faeedc3c2a3a4"
    for record in manifest["files"]:
        name = archive_name(record["path"])
        path = output.joinpath(*name.split("/"))
        for component in (*reversed(path.parents), path):
            _no_link(component)
        body = path.read_bytes()
        assert len(body) == record["bytes"] and digest(body) == record["sha256"], name
    inventory = json.loads((output / "inventory.json").read_bytes())
    with zipfile.ZipFile(io.BytesIO(source)) as archive:
        for row in inventory["zip"]:
            body = archive.read(row["name"])
            assert digest(body) == row["sha256"]
            if row["directory"]:
                continue
            assert (output / row["original"]["path"]).read_bytes() == body
            start = row["compressed_data_offset"]
            assert digest(source[start:start + row["compressed_bytes"]]) == row["compressed_sha256"]
            if "members" in row:
                with tarfile.open(fileobj=io.BytesIO(body), mode="r:") as tar:
                    by_name = {m.name: m for m in tar.getmembers()}
                    for member in row["members"]:
                        payload = tar.extractfile(by_name[member["name"]]).read()
                        assert digest(payload) == member["sha256"]
                        assert (output / member["original"]["path"]).read_bytes() == payload
                        assert body[member["data_offset"]:member["data_offset"] + member["bytes"]] == payload
    frames = 0
    for item in inventory["images"]:
        with Image.open(output / item["original"]["path"]) as original:
            assert original.size == (item["image"]["width"], item["image"]["height"])
            for frame in item["image"]["frames"]:
                original.seek(int(Path(frame["path"]).stem.split("-")[-1]))
                with Image.open(output / frame["path"]) as decoded:
                    actual = original.convert("RGBA").tobytes()
                    assert decoded.convert("RGBA").tobytes() == actual
                    assert digest(actual) == frame["rgba_sha256"]
                frames += 1
    comparisons = json.loads((output / "reference-comparison.json").read_bytes())
    checks = []
    theme_root = output / "containers/tpa/preset/custom/Theme_Sony Ericsson_6024.1.thm"
    for reference in comparisons["references"]:
        refpath = ROOT / reference["reference"]
        assert digest(refpath.read_bytes()) == reference["sha256"]
        best = reference["best"]
        with Image.open(refpath) as ref, Image.open(theme_root / best["candidate"]) as candidate:
            candidate.seek(best["frame"])
            source_rgb = candidate.convert("RGB")
            target_rgb = ref.convert("RGB")
            source_pixels = source_rgb.get_flattened_data()
            target_pixels = target_rgb.get_flattened_data()
            # Scalar independent check of the winning diagnostic interpretation.
            exact = 0
            for (r, g, b), target in zip(source_pixels, target_pixels):
                if best["interpretation"].startswith("BGR"):
                    r, b = b, r
                if "565" in best["interpretation"]:
                    r, g, b = (r // 8) * 255 // 31, (g // 4) * 255 // 63, (b // 8) * 255 // 31
                exact += (r, g, b) == target
            assert exact == best["exact_pixels"]
            checks.append({"reference": reference["reference"], "exact_pixels": exact,
                           "candidate": best["candidate"], "frame": best["frame"]})
    print(json.dumps({"status": "PASS", "manifest_files": len(manifest["files"]),
                      "source_zip_entries": len(inventory["zip"]), "decoded_frames": frames,
                      "pixel_checks": checks}, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ALLOWED)
    verify(parser.parse_args().output)
