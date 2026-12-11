"""Verify original bytes, provenance and decoded pixels; no firmware writes."""
from __future__ import annotations

import argparse
import io
import json
from pathlib import Path
import sys
import tarfile

sys.dont_write_bytecode = True
from extract_resources import (ROOT, ALLOWED, Image, PILLOW_VERSION, decode_wbmp,
                               image_end, image_kind, safe_parts, sha, json_bytes)
from k770.semcfs import _no_link


def verify(directory, compare=None):
    raw_directory = Path(directory).absolute()
    for parent in (*reversed(raw_directory.parents), raw_directory):
        _no_link(parent)
    directory = raw_directory.resolve()
    if not directory.is_relative_to(ALLOWED.resolve()):
        raise ValueError("Verification input must be in the fidelity artifact directory")
    manifest = directory / "inventory.json"
    report = json.loads(manifest.read_text(encoding="utf-8"))
    inputs = {}
    for key, source in report["sources"].items():
        path = ROOT.joinpath(*safe_parts(source["path"]))
        if not path.resolve().is_relative_to(ROOT):
            raise ValueError("Source escapes project")
        data = path.read_bytes()
        assert sha(data) == source["sha256"] and len(data) == source["bytes"], source["path"]
        inputs[key] = data
    output_count = 0
    for row in report["output_files"]:
        path = directory.joinpath(*safe_parts(row["path"]))
        for parent in (*reversed(path.parents), path):
            if parent.is_relative_to(directory):
                _no_link(parent)
        data = path.read_bytes()
        assert len(data) == row["bytes"] and sha(data) == row["sha256"], row["path"]
        output_count += 1

    def original(row):
        return directory.joinpath(*safe_parts(row["original"]["path"])).read_bytes()

    span_count = 0
    def reconstruct(parts, source):
        nonlocal span_count
        data = bytearray()
        for part in parts:
            start = part["source_offset"]
            payload = inputs[source][start:start + part["bytes"]]
            assert len(payload) == part["bytes"] and sha(payload) == part["sha256"]
            if "file_offset" in part:
                assert part["file_offset"] == len(data)
            data.extend(payload)
            span_count += 1
        return bytes(data)

    frame_count = 0
    class MemoryWriter:
        def __init__(self):
            self.pixels = []
        def put(self, name, data):
            with Image.open(io.BytesIO(data)) as frame:
                self.pixels.append(sha(frame.convert("RGBA").tobytes()))
            return {"path": name}

    def check_frames(row, payload):
        nonlocal frame_count
        spec = row["image"]
        if spec["format"] == "WBMP type 0":
            writer = MemoryWriter()
            decode_wbmp(writer, "verify", payload)
            expected = writer.pixels
        else:
            if image_kind(payload):
                assert image_end(payload, 0, image_kind(payload)) <= len(payload)
            expected = []
            with Image.open(io.BytesIO(payload)) as image:
                assert (image.width, image.height) == (spec["width"], spec["height"])
                assert getattr(image, "n_frames", 1) == spec["frame_count"]
                for index in range(spec["frame_count"]):
                    image.seek(index)
                    expected.append(sha(image.convert("RGBA").tobytes()))
                    assert image.info.get("duration") == spec["frames"][index]["duration_ms"]
                    assert getattr(image, "disposal_method", None) == spec["frames"][index]["disposal"]
        assert len(expected) == len(spec["frames"])
        for wanted, frame in zip(expected, spec["frames"]):
            path = directory.joinpath(*safe_parts(frame["path"]))
            with Image.open(path) as image:
                assert image.size == (spec["width"], spec["height"])
                assert sha(image.convert("RGBA").tobytes()) == wanted == frame["rgba_sha256"]
            frame_count += 1

    factory = {}
    for row in report["files"]:
        payload = original(row)
        assert reconstruct(row["source_spans"], "fs") == payload, row["original_path"]
        factory[row["original_path"]] = payload
        if "image" in row:
            check_frames(row, payload)
    for theme in report["themes"]:
        data = factory[theme["original_path"]]
        with tarfile.open(fileobj=io.BytesIO(data), mode="r:") as archive:
            members = archive.getmembers()
            assert len(members) == len(theme["members"])
            for member, row in zip(members, theme["members"]):
                assert member.name == row["name"] and member.offset_data == row["data_offset"]
                payload = archive.extractfile(member).read()
                assert original(row) == payload == data[member.offset_data:member.offset_data + member.size]
                if "image" in row:
                    check_frames(row, payload)
    for row in report["main_images"]:
        payload = original(row)
        assert reconstruct(row["source_spans"], "main") == payload
        check_frames(row, payload)
    for candidate in report["main_signature_candidates"]:
        assert reconstruct(candidate["signature_source_spans"], "main").hex() == candidate["signature_hex"]
    comparison = None
    if compare:
        other = Path(compare).absolute()
        for parent in (*reversed(other.parents), other):
            _no_link(parent)
        if not other.resolve().is_relative_to(ALLOWED.resolve()):
            raise ValueError("Comparison must stay in the fidelity artifact directory")
        assert (other / "inventory.json").read_bytes() == manifest.read_bytes(), "Nondeterministic manifest"
        comparison = "inventory bytes identical; all listed output hashes identical"
    return {"status": "PASS", "source_files_unchanged": len(inputs), "checked_output_files": output_count,
            "checked_source_spans": span_count, "checked_decoded_frames": frame_count,
            "pillow_version": PILLOW_VERSION, "determinism": comparison,
            "inventory_sha256": sha(manifest.read_bytes())}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("directory", type=Path)
    parser.add_argument("--compare", type=Path)
    parser.add_argument("--save", action="store_true", help="Exclusively create verification.json in artifact directory")
    args = parser.parse_args()
    result = verify(args.directory, args.compare)
    if args.save:
        with (args.directory / "verification.json").open("xb") as stream:
            stream.write(json_bytes(result))
    print(json.dumps(result, sort_keys=True))
