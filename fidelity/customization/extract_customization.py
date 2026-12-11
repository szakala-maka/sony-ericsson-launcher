"""Original customization -> new, confined, hash/offset-preserving inventory.

No extractall, original writes, guest control or screenshots used as artwork.
Requires the installed bundled Python/Pillow/NumPy runtime. See report.md.
"""
from __future__ import annotations

import argparse
from collections import Counter
import io
import json
from pathlib import Path
import re
import stat
import struct
import sys
import tarfile
import xml.etree.ElementTree as ET
import zipfile

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "android-launcher/fidelity/tools"))
from extract_resources import (Writer, safe_parts, _no_link, sha, json_bytes,
                               image_kind, image_end, decode_image, sfnt_tables,
                               Image, PILLOW_VERSION)
import numpy as np

SOURCE = "downloads/firmware/HB1-06_Gen_CDA102568_209_R2A_GENERIC_C_ASIA.zip"
ALLOWED = ROOT / "artifacts/android-launcher/fidelity-customization"
MAX_BYTES = 64 * 1024 * 1024


def archive_name(name, directory=False):
    value = name[:-1] if directory and name.endswith("/") else name
    # PurePosixPath normalizes '.' and repeated separators: reject before reuse.
    if not value or any(p in ("", ".", "..") for p in value.split("/")):
        raise ValueError(f"Noncanonical archive name: {name!r}")
    safe_parts(value)
    return value


def unique_name(name, seen):
    key = name.casefold()
    if key in seen:
        raise ValueError(f"Duplicate/case-colliding archive path: {name}")
    # Reject file/directory conflicts in either archive order.
    for existing, directory in seen.values():
        if name.casefold().startswith(existing.casefold() + "/") and not directory:
            raise ValueError("File/directory archive path conflict")


def xml_root(data):
    text = data.decode("utf-8-sig", errors="strict")
    if "\0" in text or "<!doctype" in text.lower() or "<!entity" in text.lower():
        raise ValueError("XML DTD/entities forbidden")
    return ET.fromstring(data)


def tar_members(data):
    """Strict plain uncompressed TAR; offsets refer to original THM/ITM bytes.

    The original THM has only ONE trailing zero block; do not require two.
    Reject links, devices, PAX/GNU indirection, duplicate names and dirty tail.
    """
    result, seen, offset, total = [], {}, 0, 0
    while offset + 512 <= len(data):
        header = data[offset:offset + 512]
        if not any(header):
            if any(data[offset:]) or len(data) % 512:
                raise ValueError("Nonzero/truncated TAR tail")
            return result
        member = tarfile.TarInfo.frombuf(header, encoding="utf-8", errors="strict")
        if member.type not in (tarfile.REGTYPE, tarfile.AREGTYPE):
            raise ValueError("Only regular TAR files allowed; links/extensions forbidden")
        name = archive_name(member.name)
        unique_name(name, seen)
        if any(existing.casefold().startswith(name.casefold() + "/") for existing, _ in seen.values()):
            raise ValueError("File/directory TAR path conflict")
        seen[name.casefold()] = (name, False)
        total += member.size
        start, end = offset + 512, offset + 512 + member.size
        padded_end = start + ((member.size + 511) // 512) * 512
        if member.size < 0 or end > len(data) or padded_end > len(data) or total > MAX_BYTES:
            raise ValueError("TAR range/size limit")
        payload = data[start:end]
        result.append(({"name": name, "header_offset": offset, "data_offset": start,
                        "bytes": len(payload), "sha256": sha(payload),
                        "header_sha256": sha(header),
                        "padding_offset": end, "padding_bytes": padded_end - end,
                        "padding_sha256": sha(data[end:padded_end]),
                        "padding_nonzero_bytes": sum(b != 0 for b in data[end:padded_end]),
                        "name_field_hex": header[:100].split(b"\0", 1)[0].hex(),
                        "prefix_field_hex": header[345:500].split(b"\0", 1)[0].hex()}, payload))
        offset = padded_end
        if len(result) > 1024:
            raise ValueError("TAR member count limit")
    raise ValueError("TAR missing zero end block")


def zip_members(data):
    """Preflight ALL names, local/central headers, CRCs, size bounds and TARs."""
    result, seen, spans = [], {}, []
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        infos = archive.infolist()
        if len(infos) > 512 or sum(i.file_size for i in infos) > MAX_BYTES:
            raise ValueError("ZIP count/uncompressed size limit")
        for info in infos:
            name = archive_name(info.filename, info.is_dir())
            unique_name(name, seen)
            mode = (info.external_attr >> 16) & 0xFFFF
            if stat.S_IFMT(mode) not in (0, stat.S_IFREG, stat.S_IFDIR):
                raise ValueError("ZIP link/device forbidden")
            if info.is_dir() and info.file_size:
                raise ValueError("Nonempty ZIP directory")
            if (info.flag_bits & ~0x800 or info.compress_type not in (0, 8)
                    or info.file_size < 0 or info.file_size > MAX_BYTES):
                raise ValueError("ZIP encrypted/descriptor/unsupported flags or size")
            if not info.is_dir() and any(p.casefold().startswith(name.casefold() + "/") for p, _ in seen.values()):
                raise ValueError("File/directory ZIP path conflict")
            seen[name.casefold()] = (name, info.is_dir())
            p = info.header_offset
            if p < 0 or p + 30 > archive.start_dir:
                raise ValueError("ZIP local header range")
            fields = struct.unpack_from("<4s5H3I2H", data, p)
            signature, _, flags, method, _, _, crc, compressed, size, namesize, extrasize = fields
            raw_name = data[p + 30:p + 30 + namesize]
            decoded = raw_name.decode("utf-8" if flags & 0x800 else "cp437")
            start = p + 30 + namesize + extrasize
            end = start + compressed
            if (signature != b"PK\x03\x04" or decoded != info.filename or flags != info.flag_bits
                    or method != info.compress_type or crc != info.CRC
                    or compressed != info.compress_size or size != info.file_size
                    or end > archive.start_dir or start > end):
                raise ValueError("ZIP local/central metadata mismatch or range")
            if any(p < previous_end and end > previous_start for previous_start, previous_end in spans):
                raise ValueError("Overlapping ZIP entries")
            spans.append((p, end))
            payload = archive.read(info)  # independently validates CRC and size
            if len(payload) != info.file_size:
                raise ValueError("ZIP payload length")
            row = {"name": info.filename, "directory": info.is_dir(),
                   "local_header_offset": p, "compressed_data_offset": start,
                   "compressed_bytes": compressed, "compression_method": method,
                   "compressed_sha256": sha(data[start:end]),
                   "local_name_hex": raw_name.hex(), "bytes": len(payload),
                   "crc32": f"{crc:08x}", "sha256": sha(payload)}
            nested = tar_members(payload) if name.lower().endswith((".thm", ".itm")) else []
            result.append((row, payload, nested))
    return result


def gif_metadata(data):
    if data[:6] not in (b"GIF87a", b"GIF89a"):
        raise ValueError("GIF signature")
    width, height, packed, background, aspect = struct.unpack_from("<HHBBB", data, 6)
    pos = 13 + (3 * (2 << (packed & 7)) if packed & 128 else 0)
    result = {"logical_width": width, "logical_height": height,
              "background_palette_index": background, "pixel_aspect_byte": aspect,
              "global_palette_offset": 13 if packed & 128 else None,
              "global_palette_entries": (2 << (packed & 7)) if packed & 128 else 0,
              "frames": [], "extensions": []}
    gce = None

    def blocks(p):
        chunks, ranges = [], []
        while p < len(data):
            n = data[p]
            p += 1
            if not n:
                return p, b"".join(chunks), ranges
            if p + n > len(data):
                break
            chunks.append(data[p:p + n])
            ranges.append({"offset": p, "bytes": n})
            p += n
        raise ValueError("Truncated GIF subblocks")

    while pos < len(data):
        offset, tag = pos, data[pos]
        pos += 1
        if tag == 0x3B:
            if pos != len(data):
                raise ValueError("GIF trailing bytes")
            result["trailer_offset"] = offset
            result["total_declared_duration_ms"] = sum(f["delay_ms"] for f in result["frames"])
            return result
        if tag == 0x21:
            label = data[pos]
            pos, content, ranges = blocks(pos + 1)
            record = {"offset": offset, "label": label, "subblocks": ranges, "sha256": sha(content)}
            if label == 0xF9:
                if len(content) != 4:
                    raise ValueError("GIF GCE length")
                flags, delay, transparent = struct.unpack("<BHB", content)
                gce = {"gce_offset": offset, "delay_centiseconds": delay, "delay_ms": delay * 10,
                       "disposal": (flags >> 2) & 7, "user_input": bool(flags & 2),
                       "transparent_palette_index": transparent if flags & 1 else None}
                record.update(gce)
            elif label == 0xFF:
                record["application_identifier_hex"] = content[:11].hex()
                if content[:11] == b"NETSCAPE2.0" and content[11:12] == b"\x01":
                    result["loop_count"] = int.from_bytes(content[12:14], "little")
            result["extensions"].append(record)
        elif tag == 0x2C:
            left, top, w, h, flags = struct.unpack_from("<HHHHB", data, pos)
            pos += 9
            palette_entries = (2 << (flags & 7)) if flags & 128 else 0
            palette_offset = pos if palette_entries else None
            pos += palette_entries * 3
            lzw = data[pos]
            pos, content, ranges = blocks(pos + 1)
            if not w or not h or left + w > width or top + h > height:
                raise ValueError("GIF image descriptor exceeds logical canvas")
            result["frames"].append({"index": len(result["frames"]), "descriptor_offset": offset,
                "extent": [left, top, left + w, top + h], "interlaced": bool(flags & 64),
                "local_palette_offset": palette_offset, "local_palette_entries": palette_entries,
                "lzw_minimum_code_size": lzw, "lzw_subblocks": ranges,
                "lzw_sha256": sha(content),
                **(gce or {"gce_offset": None, "delay_centiseconds": 0, "delay_ms": 0,
                          "disposal": 0, "user_input": False, "transparent_palette_index": None})})
            gce = None
        else:
            raise ValueError("Unexpected GIF block")
    raise ValueError("Missing GIF trailer")


def theme_bindings(data, names):
    root = xml_root(data)
    bindings = []
    for match in re.finditer(rb"<([A-Za-z_][\w.-]*)\s+([^<>]*?)/>", data):
        tag = match.group(1).decode("ascii")
        attributes = {}
        offsets = {}
        for attribute in re.finditer(rb'([A-Za-z_][\w.-]*)="([^"]*)"', match.group(2)):
            key, value = attribute.group(1).decode(), attribute.group(2).decode("utf-8")
            attributes[key] = value
            offsets[key] = {"offset": match.start(2) + attribute.start(2),
                            "bytes": len(attribute.group(2)), "hex": attribute.group(2).hex()}
        bindings.append({"property": tag, "attributes": attributes,
                         "element_offset": match.start(), "element_bytes": len(match.group()),
                         "attribute_value_spans": offsets,
                         **({"source_present": attributes["Source"] in names} if "Source" in attributes else {})})
    if [(e.tag, e.attrib) for e in root] != [(b["property"], b["attributes"]) for b in bindings]:
        raise ValueError("Exact XML binding scan differs from parsed XML")
    if any(not b.get("source_present", True) for b in bindings):
        raise ValueError("Theme references an absent original member")
    return {"root": root.tag, "version": root.attrib.get("version"), "bindings": bindings}


def compare_images(candidates, references):
    results = []
    for reference in references:
        raw = reference.read_bytes()
        with Image.open(io.BytesIO(raw)) as im:
            target = np.asarray(im.convert("RGB"), dtype=np.int16)
        scores = []
        for name, data in candidates.items():
            with Image.open(io.BytesIO(data)) as im:
                if im.size != (target.shape[1], target.shape[0]):
                    continue
                for frame in range(getattr(im, "n_frames", 1)):
                    im.seek(frame)
                    array = np.asarray(im.convert("RGB"), dtype=np.int16)
                    for swap in (False, True):
                        rgb = array[:, :, ::-1] if swap else array
                        for quantize in (False, True):
                            pixels = ((rgb >> np.array([3, 2, 3])) * 255 // np.array([31, 63, 31])) if quantize else rgb
                            same = np.all(pixels == target, axis=2)
                            error = np.abs(pixels - target)
                            scores.append({"candidate": name, "frame": frame,
                                "interpretation": ("BGR" if swap else "RGB") + ("-565-floor-expand" if quantize else "-source"),
                                "exact_pixels": int(same.sum()), "total_pixels": int(same.size),
                                "exact_fraction": float(same.mean()), "mean_absolute_channel_error": float(error.mean()),
                                "max_absolute_channel_error": int(error.max())})
        scores.sort(key=lambda s: (-s["exact_pixels"], s["mean_absolute_channel_error"], s["candidate"], s["frame"], s["interpretation"]))
        best = scores[0]
        with Image.open(io.BytesIO(candidates[best["candidate"]])) as im:
            im.seek(best["frame"])
            pixels = np.asarray(im.convert("RGB"), dtype=np.int16)
        if best["interpretation"].startswith("BGR"):
            pixels = pixels[:, :, ::-1]
        if "565" in best["interpretation"]:
            pixels = (pixels >> np.array([3, 2, 3])) * 255 // np.array([31, 63, 31])
        same = np.all(pixels == target, axis=2)
        results.append({"reference": reference.relative_to(ROOT).as_posix(), "bytes": len(raw),
                        "sha256": sha(raw), "width": target.shape[1], "height": target.shape[0],
                        "best": best, "best_exact_pixels_by_row": [int(n) for n in same.sum(axis=1)],
                        "scores": scores})
    return {"method": "All pixels, identical canvas coordinates; no resize, crop, translation, mask, alpha overlay or screenshot artwork.",
            "rgb565_conversion": "((R>>3)*255//31, (G>>2)*255//63, (B>>3)*255//31)",
            "meaning": "RGB565 is a diagnostic display conversion only; source RGB/RGBA frames remain intact. UI overlays and animation timing prevent whole-screen equality.",
            "references": results}


def new_output(path):
    raw = Path(path).absolute()
    if ".." in raw.parts:
        raise ValueError("Output parent traversal")
    for part in (*reversed(raw.parents), raw):
        _no_link(part)
    if not raw.resolve().is_relative_to(ALLOWED.resolve()):
        raise ValueError(f"Output must be inside {ALLOWED}")
    # ALLOWED itself is permitted when new. Replays use new child directories.
    raw.mkdir(parents=True, exist_ok=False)
    return raw.resolve()


def main(output):
    source = ROOT / SOURCE
    data = source.read_bytes()
    archive = zip_members(data)  # full archive validated BEFORE output creation
    contents = {r["name"]: payload for r, payload, _ in archive if not r["directory"]}
    custom_path = next(p for p in contents if p.endswith("/Customize.xml"))
    custom = xml_root(contents[custom_path])
    default = custom.findtext("mmi/settings/default-theme")
    media = [dict(e.attrib, source=(e.text or "").strip(), kind=e.tag) for e in custom.findall("media/*")]
    matching = [m for m in media if m["kind"] == "theme" and m.get("unicode-name") == default]
    if len(matching) != 1:
        raise ValueError("Default theme must resolve uniquely via Customize.xml media mapping")
    theme_path = custom_path.rsplit("/", 1)[0] + "/" + matching[0]["source"]
    theme_members = dict((row["name"], payload) for row, payload in tar_members(contents[theme_path]))
    bindings = theme_bindings(theme_members["Theme.xml"], theme_members)
    preloaded_path = next(p for p in contents if p.endswith("/preloaded_config.xml"))
    preloaded = xml_root(contents[preloaded_path])
    preloaded_hits = [e.tag for e in preloaded.iter() if any(s in e.tag.lower() for s in ("theme", "wallpaper", "standby", "hook", "layout", "font"))]
    for _, payload, nested in archive:
        for item, body in [(None, payload)] + [(r, b) for r, b in nested]:
            kind = image_kind(body)
            if kind:
                if image_end(body, 0, kind) != len(body):
                    raise ValueError("Image has nonimage suffix")
                with Image.open(io.BytesIO(body)) as probe:
                    frames = getattr(probe, "n_frames", 1)
                    if probe.width * probe.height * frames > 16_000_000 or frames > 256:
                        raise ValueError("Image decode limit")
                    for frame in range(frames):
                        probe.seek(frame)
                        probe.load()
            if body.lstrip(b"\xef\xbb\xbf \r\n\t").startswith(b"<?xml"):
                xml_root(body)
    writer = Writer(new_output(output))
    report = {"source": {"path": SOURCE, "bytes": len(data), "sha256": sha(data)},
              "tools": {"python": sys.version.split()[0], "pillow": PILLOW_VERSION, "numpy": np.__version__},
              "default_theme": {"customize_path": custom_path, "default_name": default,
                                "original_zip_path": theme_path, "media": media},
              "preloaded_config": {"path": preloaded_path, "root": preloaded.tag,
                                   "operator_records": len(list(preloaded)), "theme_hook_layout_font_tags": preloaded_hits},
              "theme": bindings, "zip": [], "images": [], "hooks": [], "swf": [], "fonts": [], "layout_files": []}
    candidates = {}

    def resource(name, payload, row):
        kind = image_kind(payload)
        if kind:
            row["image"] = decode_image(writer, name, payload)
            if kind == "GIF":
                row["image"]["gif_structure"] = gif_metadata(payload)
            report["images"].append({"resource": name, "original": row["original"], "image": row["image"]})
        if payload[:3] in (b"FWS", b"CWS", b"ZWS"):
            report["swf"].append({"resource": name, "signature": payload[:3].decode(), "bytes": len(payload)})
        if payload[:4] in (b"\0\1\0\0", b"OTTO", b"true"):
            report["fonts"].append({"resource": name, "tables": sfnt_tables(payload)})
        if name.lower().endswith((".ml", ".lay", ".layout")):
            report["layout_files"].append(name)
        if name.lower().endswith(".xml"):
            tree = xml_root(payload)
            row["xml_root"] = tree.tag
            if tree.tag == "MenuItem":
                report["hooks"].append({"resource": name, "original": row["original"],
                                         "texts": [e.attrib for e in tree.iter("TEXT")],
                                         "actions": [e.attrib for e in tree.iter("ACTION")]})

    for row, payload, nested in archive:
        if not row["directory"]:
            row["original"] = writer.put("original/" + row["name"], payload)
            resource(row["name"], payload, row)
        if nested:
            row["members"] = []
            for item, body in nested:
                name = "containers/" + row["name"] + "/" + item["name"]
                item["original"] = writer.put(name, body)
                resource(name, body, item)
                row["members"].append(item)
                if row["name"] == theme_path and image_kind(body):
                    candidates[item["name"]] = body
        report["zip"].append(row)
    report["counts"] = {"zip_files": len(contents), "zip_directories": len(archive) - len(contents),
                        "theme_members": len(theme_members), "images": len(report["images"]),
                        "image_formats": dict(Counter(i["image"]["format"] for i in report["images"])),
                        "decoded_frames": sum(i["image"]["frame_count"] for i in report["images"]),
                        "hooks": len(report["hooks"]), "swf": len(report["swf"]), "fonts": len(report["fonts"]),
                        "layout_files": len(report["layout_files"])}
    writer.put("theme-bindings.json", json_bytes(bindings))
    comparisons = compare_images(candidates, [ROOT / f"research/home-startup/templates/{name}.ppm" for name in ("home", "menu")])
    writer.put("reference-comparison.json", json_bytes(comparisons))
    writer.put("inventory.json", json_bytes(report))
    # Do not put manifest into its own hash list.
    writer.put("manifest.json", json_bytes({"source": report["source"], "files": list(writer.files)}))
    print(json.dumps({"output": str(writer.root), "counts": report["counts"],
                      "default_theme": default, "reference_best": [r["best"] for r in comparisons["references"]]}, indent=2))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ALLOWED)
    main(parser.parse_args().output)
