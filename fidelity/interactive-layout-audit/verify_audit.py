"""Read-only bounded source/frame audit; writes only this directory's verification.json.

Run with the already installed document Python (Pillow + NumPy), not Android/QEMU.
Source pins are checked before image decoding. This is observation evidence, not a
whole-screen fidelity gate or a test of the parent's subsequently edited Java.
"""
from __future__ import annotations

import hashlib
from io import BytesIO
import json
from pathlib import Path
import struct
import sys
import tarfile
import xml.etree.ElementTree as ET
import zlib

sys.dont_write_bytecode = True
import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parent
ROOT = OUT.parents[2]
ASSETS = "android-launcher/native-shell/src/main/assets/sony/"
PACK = "artifacts/android-launcher/resource-linker/linked-v2/"
APP = "artifacts/native-offline-apps/apps-interactive/"
EDIT = "artifacts/native-offline-editors/first/"
NATIVE = "artifacts/android-launcher/fidelity-visuals/native-validation-messaging.png"


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def rgb565(a):
    a = a.astype(np.int16)
    return np.stack([(a[..., 0] // 8) * 255 // 31,
                     (a[..., 1] // 4) * 255 // 63,
                     (a[..., 2] // 8) * 255 // 31], axis=-1)


def frame(path):
    image = Image.open(ROOT / path).convert("RGB")
    assert image.size == (240, 320), path
    return np.asarray(image).astype(np.int16)


def box(mask, x=0, y=0):
    yy, xx = np.where(mask)
    return None if len(xx) == 0 else [int(xx.min()+x), int(yy.min()+y),
                                    int(xx.max()+x+1), int(yy.max()+y+1)]


def match_icon(record, image, row):
    data = (ROOT / record).read_bytes()
    assert data[0] == 0xAA
    w, h = struct.unpack_from("<HH", data, 1)
    assert (w, h) == (25, 25) and data[5:7] == b"\0\0"
    if data[11] == 0x5A:
        rgba = np.frombuffer(zlib.decompress(data[12:]), dtype=np.uint8).reshape(h, w, 4)
    else:
        assert data[11] == 0x89
        rgba = np.asarray(Image.open(BytesIO(data[12:])).convert("RGBA"))
    yy, xx = np.where(rgba[..., 3] == 255)
    # Existing oracle's measured icon-only red/blue order; not a handset claim.
    colors = rgba[yy, xx, :3][:, ::-1].astype(np.int16)
    candidates = []
    for y in range(60+row*30, min(89+row*33, 290-h)):
        for x in range(2, 7):
            delta = np.abs(image[y+yy, x+xx] - colors)
            candidates.append((float(delta.mean()), x, y,
                               int((delta.max(axis=1) <= 8).sum())))
    mae, x, y, within = min(candidates)
    assert within == len(xx), (record, within, len(xx))
    return dict(x=x, y=y, width=w, height=h, opaque_pixels=len(xx),
                within8=within, mae=mae, source=record)


def main():
    pins = json.loads((OUT / "input-pins.json").read_text(encoding="utf-8"))
    for relative, expected in pins.items():
        path = (ROOT / relative).resolve(strict=True)
        assert path.is_relative_to(ROOT.resolve()), relative
        assert sha(path) == expected, "Changed audit input: " + relative
    for stem in ["25-messaging", "34-organizer-list", "66-note-editor", "07-contact-name-editor"]:
        metadata = json.loads((ROOT / (APP+stem+".json")).read_text())
        assert metadata["sha256"] == pins[APP+stem+".ppm"]
    editor_run = json.loads((ROOT / (EDIT+"report.json")).read_text())
    capture = next(c for c in editor_run["captures"] if c["file"] == "105-alarm-text-baseline.ppm")
    assert capture["sha256"] == pins[EDIT+"105-alarm-text-baseline.ppm"]
    assert editor_run["completed"] and editor_run["owned_process_closed"] and editor_run["flash_unchanged"]
    with tarfile.open(ROOT / (ASSETS + "custom/Theme_Sony Ericsson_6024.1.thm")) as theme:
        xml = theme.extractfile("Theme.xml").read()
        properties = {node.tag: node.attrib for node in ET.fromstring(xml)}
        images = {name: Image.open(BytesIO(theme.extractfile(name).read())).convert("RGBA")
                  for name in ["navigation.png", "Input1.png", "Input2.png", "RowTitle.png",
                               "Navigation+AF8-HighLightSmall.png"]}
    assert properties["Title_text"]["Color"] == "0x400040"
    assert properties["Desktop_title_text"]["Color"] == "0x47314f"
    assert properties["Input_small_image"]["Source"] == "Input2.png"
    layout = ET.parse(ROOT / (ASSETS + "fs/tpa/system/layout/layout.xml"))
    manager = layout.find("./object[@name='BackgroundManager']/attributes")
    pairs = [int(a.get("value")) for a in manager.findall("attr")]
    assert pairs[26:28] == [231, 33]  # HIHGLIGHT_FULL_SCREEN_LIST, original spelling.
    assert pairs[38:42] == [240, 262, 240, 226]  # INPUT, INPUT_SMALL.
    background = rgb565(np.asarray(images["navigation.png"])[..., :3])
    report = dict(kind="bounded-original-reference-audit", status="pass",
                  coordinates="240x320 LCD, exclusive right/bottom", input_pins=pins)

    titles = []
    for path in [APP+"25-messaging.ppm", APP+"34-organizer-list.ppm",
                 "artifacts/android-launcher/fidelity-reference-01/0008-settings.ppm", NATIVE]:
        # End before y63: the old native selector contaminates the desktop clip.
        a = frame(path)[28:62]
        dark = a.max(axis=2) < 100
        title_count = int(np.all(a == [65, 0, 65], axis=2).sum())
        desktop_count = int(np.all(a == [65, 48, 74], axis=2).sum())
        if path != NATIVE:
            assert title_count > 100 and desktop_count == 0
        else:
            assert desktop_count > 100 and title_count == 0
        clear = ~dark
        titles.append(dict(path=path, title_ink_box=box(dark, y=28),
                           title_color_pixels=title_count, desktop_color_pixels=desktop_count,
                           background_exact_non_dark_pixels=int(np.all(a == background[28:62], axis=2)[clear].sum()),
                           non_dark_pixels=int(clear.sum())))
    report["title_color"] = dict(original="Title_text 0x400040 -> RGB565(65,0,65)",
                                  native_old="Desktop_title_text 0x47314f -> RGB565(65,48,74)",
                                  frames=titles)

    menu = ET.parse(ROOT / (ASSETS + "fs/tpa/preset/system/menu/menu.ml"))
    links = {a["symbol"]: a for a in json.loads((ROOT / (ASSETS+"linked/menu-links.json")).read_text())["icons"]}
    list_results = []
    for owner, path in [("Messaging", APP+"25-messaging.ppm"),
                        ("Organizer", APP+"34-organizer-list.ppm"), ("Messaging", NATIVE)]:
        entries = menu.find(".//element[@id='" + owner + "']/menu").findall("element")
        symbols = [i.text for e in entries for i in e.findall("icon") if i.get("pos") == "left"][:7]
        a = frame(path)
        matches = [match_icon(ASSETS+f"linked/icons/{links[s]['id']}.icn", a, i)
                   for i, s in enumerate(symbols)]
        expected = [66+32*i for i in range(7)] if path == NATIVE else [68+31*i for i in range(7)]
        assert [m["y"] for m in matches] == expected
        # x210 is clean of text/icons in these three captured first-row selections.
        changed = np.any(a[62:99, 210] != background[62:99, 210], axis=1)
        rows = (np.where(changed)[0] + 62).tolist()
        assert rows == (list(range(63, 95)) if path == NATIVE else list(range(64, 96)))
        list_results.append(dict(owner=owner, path=path, matches=matches,
                                 selected_strip_x=210, selected_strip_rows=rows,
                                 unchanged_navigation_at_x215_230_y75_90=int(np.all(
                                     a[[75, 90], 215:231] == background[[75, 90], 215:231], axis=2).sum()),
                                 tested_right_strip_pixels=32))
    report["single_line_lists"] = list_results

    editor_results = []
    for path, expected_runs in [
        (APP+"66-note-editor.ppm", [[21, 158, 22, 175]]),
        (APP+"07-contact-name-editor.ppm", [[23, 165, 89, 182], [21, 190, 22, 207]]),
        (EDIT+"105-alarm-text-baseline.ppm", [[21, 165, 138, 182]])]:
        a = frame(path)
        candidates = []
        for name in ["Input1.png", "Input2.png"]:
            for h in sorted({images[name].height, 226, 262, 266}):
                source = np.asarray(images[name].resize((240, h), Image.Resampling.NEAREST)).astype(np.int16)
                gy, gx = np.indices(source.shape[:2])
                yy, xx = np.where((source[..., 3] == 255) & (gx >= 200) & (gx < 220))
                colors = source[yy, xx, :3]
                for y in range(24, 73):
                    keep = yy+y < 290
                    delta = np.abs(a[yy[keep]+y, xx[keep]] - colors[keep])
                    candidates.append((float(delta.mean()), name, h, y,
                                       int((delta.max(axis=1) <= 8).sum()), int(keep.sum())))
        best = min(candidates)
        assert best[1:] == ("Input2.png", 226, 64, 4340, 4340)
        mask = a[155:230, 18:200].max(axis=2) < 100
        occupied = np.where(mask.any(axis=1))[0].tolist()
        groups = []
        for row in occupied:
            if not groups or row != groups[-1][-1]+1:
                groups.append([row])
            else:
                groups[-1].append(row)
        runs = [box(mask[g[0]:g[-1]+1], 18, 155+g[0]) for g in groups]
        assert runs == expected_runs
        small = rgb565(np.asarray(images["Input2.png"])[..., :3])
        info = []
        for x, right in [(120, 159), (159, 195)]:
            delta = np.abs(a[74:103, x:right] - small[10:39, x:right])
            info.append(box(delta.max(axis=2) > 8, x, 74))
        assert info[0] == [128, 78, 158, 98]
        assert info[1] == (None if path.startswith(EDIT) else [159, 78, 189, 98])
        editor_results.append(dict(path=path, clean_probe_x=[200, 220],
                                   best_source=dict(member=best[1], height=best[2], x=0, y=best[3],
                                                    opaque_within8=best[4], opaque_pixels=best[5], mae=best[0]),
                                   second_best=list(sorted(candidates)[1]),
                                   current_old_input1_y24=list(next(v for v in candidates if v[1:4] == ("Input1.png", 266, 24))),
                                   observed_ink_runs=runs, info_footprints=info,
                                   title_ink_box=box(a[28:64].max(axis=2) < 100, y=28)))
    report["small_editors"] = editor_results
    language = json.loads((ROOT / (PACK+"language-en.json")).read_text(encoding="utf-8"))
    report["original_language"] = {s: [r["id"] for r in language["rows"] if r["text"] == s]
                                    for s in ["Note", "Edit", "Name:", "Alarm text", "Alarm text:", "Save", "More", "OK"]}
    report["theme_members"] = {name: dict(width=im.width, height=im.height) for name, im in images.items()}
    report["qualifications"] = [
        "Original development-oracle captures use compatibility startup; not physical-handset qualification.",
        "No device/guest was launched, no Java build ran, and no production code was changed by this verifier.",
        "Preserved native screenshot proves old behavior; current integrated Java is deliberately not a frozen input.",
        "Ink boxes are measured masks, not baseline/em/font/advance claims. No guessed Android font metrics.",
        "31px pitch/icon placement applies to sampled single-line Messaging/Organizer profiles, not every list type.",
        "Small editor match is only the three named profiles and clean opaque strip, not complete-frame equivalence or SMS layout.",
        "Input modes and large edit pictograms remain missing resources/behavior; do not generate substitutes.",
        "Theme Title_image exists, but these original nested headers retain navigation pixels; unconditional overlay is unsupported.",
        "Selector alpha composition, row typography, dynamic disabled-state policy and scroll behavior remain unresolved."]
    target = OUT / "verification.json"
    target.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(dict(status="pass", frozen_inputs=len(pins), title_frames=len(titles),
                          matched_icons=sum(len(r["matches"]) for r in list_results),
                          opaque_icon_pixels=sum(m["opaque_pixels"] for r in list_results for m in r["matches"]),
                          small_editor_frames=len(editor_results), small_editor_opaque_pixels=3*4340,
                          output=str(target)), indent=2))


if __name__ == "__main__":
    main()
