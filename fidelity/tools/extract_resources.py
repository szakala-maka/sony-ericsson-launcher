"""Read-only original K770 resource census/extraction. Never edits firmware.

Run with Python 3.12+ and Pillow. All writes are exclusive and confined to a NEW
directory below artifacts/android-launcher/fidelity-resources. No guest needed.
"""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import io
import json
from pathlib import Path, PurePosixPath
import re
import struct
import sys
import tarfile
import zlib

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from k770.firmware import load_firmware
from k770.semcfs import load_semcfs, _host_component, _no_link
from PIL import Image, __version__ as PILLOW_VERSION

ALLOWED = ROOT / "artifacts/android-launcher/fidelity-resources"
FS_SOURCE = "downloads/firmware/K770_R8BC004_FS_C_ASIA_RED53.fbn"
MAIN_SOURCE = "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn"
SIGNATURES = {"PNG": b"\x89PNG\r\n\x1a\n", "GIF87a": b"GIF87a",
              "GIF89a": b"GIF89a", "JPEG": b"\xff\xd8\xff", "BMP": b"BM"}


def sha(data):
    return hashlib.sha256(data).hexdigest()


def json_bytes(value):
    return (json.dumps(value, ensure_ascii=True, indent=2, sort_keys=True) + "\n").encode()


def safe_parts(name):
    parts = PurePosixPath(name).parts
    if not parts or name.startswith("/") or "\\" in name:
        raise ValueError(f"Unsafe resource path: {name!r}")
    for part in parts:
        _host_component(part)
    return parts


def new_root(output):
    raw = Path(output).absolute()
    if ".." in raw.parts:
        raise ValueError("Output cannot contain parent traversal")
    for part in (*reversed(raw.parents), raw):
        _no_link(part)
    if not raw.resolve().is_relative_to(ALLOWED.resolve()) or raw.resolve() == ALLOWED.resolve():
        raise ValueError(f"Output must be a NEW child of {ALLOWED}")
    raw.mkdir(parents=True, exist_ok=False)
    return raw.resolve()


class Writer:
    def __init__(self, root):
        self.root = root
        self.files = []

    def put(self, name, data):
        target = self.root.joinpath(*safe_parts(name))
        for parent in (*reversed(target.parents), target):
            if parent.is_relative_to(self.root):
                _no_link(parent)
        target.parent.mkdir(parents=True, exist_ok=True)
        with target.open("xb") as stream:
            stream.write(data)
        row = {"path": name, "bytes": len(data), "sha256": sha(data)}
        self.files.append(row)
        return row


def spans(image, address, size):
    """BABE payload mapping; offsets are in original container, NOT flat dump."""
    result = []
    remaining = size
    for segment in image.segments:
        if segment.address <= address < segment.end_address:
            count = min(remaining, segment.end_address - address)
            data = image.read(address, count)
            result.append({"address": address, "source_offset": segment.file_offset + address - segment.address,
                           "bytes": count, "sha256": sha(data)})
            address += count
            remaining -= count
            if not remaining:
                break
    if remaining:
        raise ValueError("Provenance range crosses a firmware hole")
    return result


def fs_spans(fs, image, entry):
    """FAT clusters -> mount sectors -> SEMC logical/physical blocks -> BABE."""
    volume = fs._volume(entry.path)
    result = []
    remaining, file_offset = entry.size, 0
    if not remaining:
        return result
    for cluster in volume.chain(entry.cluster):
        first = volume.data_start + (cluster - 2) * volume.sectors_per_cluster
        for sector in range(first, first + volume.sectors_per_cluster):
            if not remaining:
                break
            logical = volume.mount.start_block + sector // 2
            address = fs.physical_address(logical) + (sector % 2) * 512
            count = min(remaining, 512)
            for part in spans(image, address, count):
                result.append({**part, "file_offset": file_offset, "logical_block": logical})
                file_offset += part["bytes"]
                remaining -= part["bytes"]
    if remaining:
        raise ValueError("Incomplete FAT file provenance")
    return result


def image_kind(data):
    for kind, signature in SIGNATURES.items():
        if data.startswith(signature):
            return "GIF" if kind.startswith("GIF") else kind
    return None


def image_end(data, offset, kind):
    """Locate a complete image structurally, before independent Pillow decode."""
    start = offset
    if kind == "PNG":
        offset += 8
        first = True
        while offset + 12 <= len(data):
            size = int.from_bytes(data[offset:offset + 4], "big")
            tag = data[offset + 4:offset + 8]
            end = offset + size + 12
            if end > len(data) or size > 32 * 1024 * 1024:
                raise ValueError("PNG chunk exceeds input")
            if first and (tag != b"IHDR" or size != 13):
                raise ValueError("PNG missing IHDR")
            if zlib.crc32(data[offset + 4:end - 4]) & 0xFFFFFFFF != int.from_bytes(data[end - 4:end], "big"):
                raise ValueError("PNG CRC mismatch")
            first = False
            offset = end
            if tag == b"IEND":
                if size:
                    raise ValueError("PNG nonempty IEND")
                return end
    elif kind == "GIF":
        if start + 13 > len(data):
            raise ValueError("Truncated GIF header")
        packed = data[start + 10]
        offset = start + 13 + (3 * (2 << (packed & 7)) if packed & 128 else 0)
        def subblocks(pos):
            while pos < len(data):
                count = data[pos]
                pos += 1
                if not count:
                    return pos
                pos += count
            raise ValueError("Truncated GIF subblocks")
        while offset < len(data):
            tag = data[offset]
            offset += 1
            if tag == 0x3B:
                return offset
            if tag == 0x21:
                offset = subblocks(offset + 1)
            elif tag == 0x2C and offset + 9 <= len(data):
                packed = data[offset + 8]
                offset += 9 + (3 * (2 << (packed & 7)) if packed & 128 else 0)
                offset = subblocks(offset + 1)  # LZW minimum code size
            else:
                raise ValueError("Unsupported/malformed GIF block")
    elif kind == "JPEG":
        offset += 2
        while offset < len(data):
            if data[offset] != 255:
                raise ValueError("JPEG expected marker")
            while offset < len(data) and data[offset] == 255:
                offset += 1
            if offset >= len(data):
                break
            marker = data[offset]
            offset += 1
            if marker == 0xD9:
                return offset
            if marker in (0xD8, 0, *range(0xD0, 0xD8)):
                raise ValueError("Unexpected JPEG standalone marker")
            size = int.from_bytes(data[offset:offset + 2], "big")
            if size < 2 or offset + size > len(data):
                raise ValueError("Invalid JPEG segment length")
            offset += size
            if marker == 0xDA:
                while True:
                    next_ff = data.find(b"\xff", offset)
                    if next_ff < 0 or next_ff + 1 >= len(data):
                        raise ValueError("Truncated JPEG entropy data")
                    cursor = next_ff + 1
                    while cursor < len(data) and data[cursor] == 255:
                        cursor += 1
                    if cursor >= len(data):
                        raise ValueError("Truncated JPEG marker")
                    if data[cursor] == 0 or 0xD0 <= data[cursor] <= 0xD7:
                        offset = cursor + 1
                    else:
                        offset = next_ff
                        break
    elif kind == "BMP":
        if start + 26 > len(data):
            raise ValueError("Truncated BMP header")
        size = int.from_bytes(data[start + 2:start + 6], "little")
        dib = int.from_bytes(data[start + 14:start + 18], "little")
        pixel_offset = int.from_bytes(data[start + 10:start + 14], "little")
        if dib not in (12, 40, 52, 56, 64, 108, 124) or not 26 <= pixel_offset < size <= len(data) - start:
            raise ValueError("Invalid BMP bounds/DIB")
        return start + size
    raise ValueError("Truncated image")


def decode_image(writer, name, data):
    """Original canvas size, all animation frames, duration/disposal; no redraw."""
    result = {"status": "decoded", "frames": []}
    with Image.open(io.BytesIO(data)) as image:
        result.update(format=image.format, width=image.width, height=image.height,
                      mode=image.mode, loop=image.info.get("loop"), frame_count=getattr(image, "n_frames", 1))
        for index in range(result["frame_count"]):
            image.seek(index)
            rgba = image.convert("RGBA")
            output = io.BytesIO()
            rgba.save(output, format="PNG", optimize=False, compress_level=9)
            record = writer.put(f"decoded/{name}/frame-{index:04d}.png", output.getvalue())
            result["frames"].append({**record, "rgba_sha256": sha(rgba.tobytes()),
                                     "duration_ms": image.info.get("duration"),
                                     "disposal": getattr(image, "disposal_method", None)})
    return result


def decode_wbmp(writer, name, data):
    if data[:2] != b"\0\0":
        raise ValueError("Unsupported WBMP type/fixed header")
    offset = 2
    def integer():
        nonlocal offset
        value = 0
        for _ in range(5):
            byte = data[offset]
            offset += 1
            value = (value << 7) | (byte & 127)
            if not byte & 128:
                return value
        raise ValueError("Oversized WBMP integer")
    width, height = integer(), integer()
    stride = (width + 7) // 8
    if not 0 < width <= 4096 or not 0 < height <= 4096 or len(data) != offset + stride * height:
        raise ValueError("WBMP dimensions/length mismatch")
    # WBMP type 0: a set bit is black; PNG/Pillow mode 1 uses a set bit for white.
    image = Image.frombytes("1", (width, height), bytes(b ^ 255 for b in data[offset:]))
    buffer = io.BytesIO()
    image.save(buffer, format="PNG")
    return decode_image(writer, name, buffer.getvalue()) | {"format": "WBMP type 0", "source_header_bytes": offset}


def sfnt_tables(data):
    if data[:4] not in (b"\0\1\0\0", b"OTTO", b"true") or len(data) < 12:
        raise ValueError("No supported sfnt header")
    count = int.from_bytes(data[4:6], "big")
    if not 1 <= count <= 128 or 12 + count * 16 > len(data):
        raise ValueError("Invalid sfnt table count")
    result = []
    for index in range(count):
        tag, checksum, offset, size = struct.unpack_from(">4sIII", data, 12 + index * 16)
        if not all(32 <= c <= 126 for c in tag) or offset + size > len(data):
            raise ValueError("Invalid sfnt table range/tag")
        result.append({"tag": tag.decode("ascii"), "offset": offset, "bytes": size,
                       "declared_checksum": checksum, "sha256": sha(data[offset:offset + size])})
    if not {"head", "name", "cmap"}.issubset({t["tag"] for t in result}):
        raise ValueError("sfnt lacks head/name/cmap")
    return result


def main(output):
    writer = Writer(new_root(output))
    images = {"fs": load_firmware(ROOT / FS_SOURCE), "main": load_firmware(ROOT / MAIN_SOURCE)}
    fs = load_semcfs(images["fs"])
    report = {"schema_version": 1, "pillow_version": PILLOW_VERSION, "sources": {},
              "files": [], "themes": [], "main_images": [], "main_signature_candidates": [],
              "fonts": [], "languages": [], "menu": {}, "unknowns": []}
    for key, path in (("fs", FS_SOURCE), ("main", MAIN_SOURCE)):
        image = images[key]
        report["sources"][key] = {"path": path, "sha256": image.sha256,
                                  "bytes": (ROOT / path).stat().st_size,
                                  "segments": [s.to_dict() for s in image.segments]}
    entries = fs.entries()
    for entry in entries:
        if entry.is_dir:
            continue
        data = fs.read_file(entry.path)
        row = {"original_path": entry.path, "signature_hex": data[:32].hex(),
               "source_spans": fs_spans(fs, images["fs"], entry),
               "original": writer.put("original-fs/" + entry.path.lstrip("/"), data)}
        kind = image_kind(data)
        if kind or entry.path.lower().endswith(".wbmp"):
            row["image"] = (decode_image(writer, "fs" + entry.path, data) if kind else
                            decode_wbmp(writer, "fs" + entry.path, data))
        if entry.path.lower().endswith(".ttf"):
            report["fonts"].append({"original_path": entry.path, "status": "sfnt table directory validated; original TTF copied",
                                    "tables": sfnt_tables(data), "original": row["original"]})
        if "/language/" in entry.path:
            report["languages"].append({"original_path": entry.path, "signature_hex": data[:64].hex(),
                                        "status": "binary preserved; string/dictionary format NOT decoded", "original": row["original"]})
        if entry.path.endswith("/menu.ml"):
            import xml.etree.ElementTree as ET
            root = ET.fromstring(data)
            report["menu"] = {"original": row["original"], "root_tag": root.tag,
                              "menus": [n.attrib for n in root.iter("menu")],
                              "icons": [{**n.attrib, "symbol": n.text} for n in root.iter("icon")],
                              "labels": [n.attrib for n in root.iter("label")]}
            previous = ROOT / "research/offline-feature-inventory/menu-00.xml"
            report["menu"]["offline_inventory_copy_sha256"] = sha(previous.read_bytes())
            report["menu"]["offline_inventory_copy_equal"] = previous.read_bytes() == data
        if entry.path.lower().endswith(".thm"):
            theme = {"original_path": entry.path, "container": "TAR (validated by tarfile; no ustar magic required)", "members": []}
            with tarfile.open(fileobj=io.BytesIO(data), mode="r:") as archive:
                members = archive.getmembers()
                names = {m.name for m in members}
                for member in members:
                    if not member.isfile():
                        raise ValueError("Theme contains nonregular TAR entry")
                    payload = archive.extractfile(member).read()
                    if payload != data[member.offset_data:member.offset_data + member.size]:
                        raise ValueError("TAR payload offset mismatch")
                    item = {"name": member.name, "header_offset": member.offset,
                            "data_offset": member.offset_data, "bytes": member.size,
                            "signature_hex": payload[:32].hex(),
                            "original": writer.put("themes/" + entry.name + "/" + member.name, payload)}
                    if image_kind(payload):
                        item["image"] = decode_image(writer, "themes/" + entry.name + "/" + member.name, payload)
                    elif member.name.lower().endswith(".xml"):
                        refs = [m.decode("ascii") for m in re.findall(rb'\bSource="([^"\x80-\xff]+)"', payload)]
                        item["source_references"] = [
                            {"name": name, "present_in_archive": name in names,
                             "factory_fs_matches": [e.path for e in entries if not e.is_dir and e.name == name]}
                            for name in refs]
                        try:
                            import xml.etree.ElementTree as ET
                            item["xml_root"] = ET.fromstring(payload).tag
                            item["status"] = "XML parsed"
                        except ET.ParseError as exc:
                            item["status"] = "original XML not parseable without alteration"
                            item["xml_error"] = str(exc)
                    elif payload[:3] in (b"FWS", b"CWS") and len(payload) >= 8:
                        item["format"] = "SWF " + payload[:3].decode("ascii")
                        item["version"] = payload[3]
                        item["declared_uncompressed_bytes"] = int.from_bytes(payload[4:8], "little")
                        item["status"] = "original SWF copied; vector/timeline bytecode NOT rendered"
                    elif payload[:4] == bytes.fromhex("00051607"):
                        item["format"] = "AppleDouble metadata (magic 00051607); not an image"
                        item["status"] = "original copied; metadata not decoded"
                    else:
                        item["status"] = "original copied; content not decoded"
                    theme["members"].append(item)
            report["themes"].append(theme)
        report["files"].append(row)
    main_image = images["main"]
    raw = main_image.read(main_image.base_address, main_image.end_address - main_image.base_address)
    for signature_name, signature in SIGNATURES.items():
        offset = 0
        while (offset := raw.find(signature, offset)) >= 0:
            address = main_image.base_address + offset
            kind = "GIF" if signature_name.startswith("GIF") else signature_name
            candidate = {"signature": signature_name, "address": address, "payload_offset": offset,
                         "signature_hex": signature.hex(), "signature_source_spans": spans(main_image, address, len(signature))}
            try:
                end = image_end(raw, offset, kind)
                payload = raw[offset:end]
                # Validate every frame before writing any decoded data.
                with Image.open(io.BytesIO(payload)) as probe:
                    if probe.width * probe.height > 16_000_000:
                        raise ValueError("Image exceeds bounded decoder canvas")
                    for frame in range(getattr(probe, "n_frames", 1)):
                        probe.seek(frame)
                        probe.load()
            except (ValueError, OSError, SyntaxError, EOFError, IndexError, struct.error) as exc:
                candidate["status"] = "rejected signature candidate"
                # Pillow includes an allocator address in UnidentifiedImageError.
                # It is process noise, not firmware evidence or a stable reason.
                candidate["reason"] = re.sub(r"<_io.BytesIO object at 0x[0-9A-Fa-f]+>", "<_io.BytesIO>", str(exc))
            else:
                # I/O failures must abort, never be mislabeled as bad firmware.
                stem = f"main/{address:08x}.{kind.lower()}"
                original = writer.put("original-main/" + stem.split("/", 1)[1], payload)
                image = decode_image(writer, stem, payload)
                report["main_images"].append({"address": address, "payload_offset": offset,
                                               "source_spans": spans(main_image, address, len(payload)),
                                               "original": original, "image": image,
                                               "resource_id": None})
                candidate["status"] = "structurally validated and decoded"
                candidate["sha256"] = sha(payload)
            report["main_signature_candidates"].append(candidate)
            offset += len(signature)
    # No guessed Sony raw/RLE decoder: record exact observed decoder/format strings.
    markers = []
    for match in re.finditer(rb"[\x20-\x7e]{8,180}", raw):
        value = match.group()
        if re.search(rb"(?i)(png|jpeg|gif|bitmap|rle|font|image).*(decode|format|\.c\b)|(?:decode|format).*(png|jpeg|gif|bitmap|rle)", value):
            markers.append({"address": main_image.base_address + match.start(), "text": value.decode("ascii")})
    report["main_format_strings"] = markers
    report["unknowns"] = [
        "MAIN internal icon symbol -> address/resource table mapping is not decoded; carved images have no inferred IDs.",
        "No proprietary Sony raw/RLE/compressed image decoder or exhaustive image census is claimed.",
        "Binary .lng string tables and T9 dictionaries are preserved but not decoded.",
        "Original TTF outlines are reusable; Android text rendering does not prove original rasterizer metrics/pixels.",
        "SWF originals are preserved; their vectors/animation bytecode are not rendered or emulated.",
        "Static resource extraction does not establish runtime layout, conditional menus, or original behavior."]
    report["summary"] = {"factory_files": len(report["files"]), "theme_archives": len(report["themes"]),
                         "theme_members": sum(len(t["members"]) for t in report["themes"]),
                         "main_decoded_images": len(report["main_images"]),
                         "main_decoded_formats": dict(Counter(r["image"]["format"] for r in report["main_images"])),
                         "factory_decoded_images": sum("image" in r for r in report["files"]),
                         "theme_decoded_images": sum("image" in m for t in report["themes"] for m in t["members"]),
                         "fonts": len(report["fonts"]), "language_files": len(report["languages"])}
    for source in report["sources"].values():
        if sha((ROOT / source["path"]).read_bytes()) != source["sha256"]:
            raise ValueError("Input changed during extraction")
    report["output_files"] = writer.files.copy()
    report["inputs_unchanged_after_extraction"] = True
    writer.put("inventory.json", json_bytes(report))
    print(json.dumps(report["summary"], sort_keys=True))
    print(str(writer.root / "inventory.json"))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ALLOWED / "extracted-v1")
    args = parser.parse_args()
    main(args.output)
