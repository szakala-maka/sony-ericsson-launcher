"""Verify native chrome's original assets, LNG slots, layout and frame anchors.

No device, firmware execution, dependency install or files outside this directory.
Only opaque source pixels are compared; alpha composition/font raster are unproved.
"""
from __future__ import annotations
import hashlib
import importlib.util
import json
from pathlib import Path
import struct
import sys
import xml.etree.ElementTree as ET
import zlib

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
OUT = Path(__file__).resolve().parent
PACK = ROOT / "artifacts/android-launcher/resource-linker/linked-v2"
sys.path.insert(0, str(ROOT))
from k770.firmware import load_firmware

MAIN_SHA = "86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52"
IDS = list(range(58771, 58783)) + list(range(58807, 58813)) + [60171]


def sha(b):
    return hashlib.sha256(b).hexdigest()


def original_frame(path):
    source = (ROOT / path).read_bytes()
    magic, dims, maxv, rgb = source.split(b"\n", 3)
    assert (magic, dims, maxv, len(rgb)) == (b"P6", b"240 320", b"255", 240*320*3)
    return source, rgb


def compare(raw, w, h, rgb, x, y):
    opaque = [p for p in range(w*h) if raw[p*4+3] == 255]
    within = 0
    error = 0
    for p in opaque:
        source = raw[p*4:p*4+3][::-1]  # Oracle's explicitly measured B/G/R order.
        destination = rgb[((y+p//w)*240+x+p%w)*3:((y+p//w)*240+x+p%w)*3+3]
        differences = [abs(a-b) for a,b in zip(source, destination)]
        within += max(differences) <= 8
        error += sum(differences)
    return dict(opaque_pixels=len(opaque), within8=within, mae=error/(3*len(opaque)))


def font_metrics(path):
    b = path.read_bytes()
    tables = {}
    for n in range(struct.unpack_from(">H", b, 4)[0]):
        tag, checksum, at, size = struct.unpack_from(">4sIII", b, 12+n*16)
        tables[tag.decode()] = (at, size)
    head, hhea = tables["head"][0], tables["hhea"][0]
    return dict(sha256=sha(b), units_per_em=struct.unpack_from(">H", b, head+18)[0],
                hhea_ascent_descent_linegap=struct.unpack_from(">hhh", b, hhea+4),
                raster_metrics_verified=False)


def main():
    firmware = load_firmware(ROOT / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn")
    assert firmware.sha256 == MAIN_SHA
    bank = {r["id"]:r for r in json.loads((PACK/"icon-bank.json").read_text())["records"]}
    table = json.loads((PACK/"original-symbol-tables.json").read_text())["icons"]
    assets, raw_icons = [], {}
    for rid in IDS:
        row = bank[rid]
        record = (PACK/"original-icon-records"/f"{rid}.bin").read_bytes()
        assert sha(record) == row["sha256"]
        assert firmware.read(row["address"], len(record)) == record
        assert record[0] == 0xaa and record[11] == 0x5a
        w,h = struct.unpack_from("<HH", record, 1)
        assert record[5:7] == b"\x00\x00"
        assert struct.unpack_from("<HH", record, 7) == (w,h)
        assert (w,h) == ((39,24) if rid < 58800 else (29,24))
        decompressor = zlib.decompressobj()
        raw = decompressor.decompress(record[12:], w*h*4+1)
        assert len(raw) == w*h*4 and decompressor.eof and not decompressor.unused_data
        assert sha(raw) == row["image"]["raw_rgba_sha256"]
        entries = []
        for i,(name_hash, original_id) in enumerate(table["pairs"]):
            if original_id == rid:
                address = table["table_address"] + i*8
                assert struct.unpack("<II", firmware.read(address, 8)) == (name_hash,rid)
                entries.append(dict(address=hex(address), name_hash=hex(name_hash)))
        assert len(entries) == 1
        assets.append(dict(id=rid, address=hex(row["address"]), bytes=len(record), sha256=sha(record),
                           size=[w,h], original_hash_records=entries, literal_symbol_name=None))
        raw_icons[rid] = (w,h,raw)

    xml_path = ROOT/"android-launcher/native-shell/src/main/assets/sony/fs/tpa/system/layout/layout.xml"
    xml = ET.fromstring(xml_path.read_bytes())
    status = xml.find("./object[@name='StatusRow']")
    settings = {s.attrib['name']:s.attrib['value'] for s in status.find('settings')}
    assert settings['Height'] == '28' and settings['FontType'] == 'FontE_16B'
    attributes = [int(a.attrib['value']) for a in status.find('attributes')]
    assert len(attributes) == 71 and attributes[:5] == [114,195,7,23,11]
    icon_rects = [attributes[5+i*6:11+i*6] for i in range(attributes[4])]
    assert icon_rects[7] == [1,30,2,26,18,2]
    assert icon_rects[8] == [200,239,2,26,5,3]
    assert icon_rects[9] == [200,239,2,26,1,4]
    softkeys = xml.find("./object[@name='SoftKeys']")
    base = {s.attrib['name']:s.attrib['value'] for s in softkeys.find('settings')}
    assert (base['YPos'],base['Height'],base['TopOffset']) == ('290','30','2')
    assert softkeys.find("./settings[@layout='1']/sett[@name='FontType']").attrib['value']=='FontE_24R'

    captures = []
    for path in [
        "artifacts/android-launcher/fidelity-reference-01/0006-main-menu-visible.ppm",
        "artifacts/android-launcher/fidelity-reference-01/0007-menu-after-wake.ppm",
        "artifacts/android-launcher/fidelity-reference-01/0008-settings.ppm",
    ]:
        source, rgb = original_frame(path)
        measurements=[]
        for rid,x,y in [(58774,200,2),(60171,1,2)]:
            w,h,raw = raw_icons[rid]
            metric = compare(raw,w,h,rgb,x,y)
            assert metric['opaque_pixels'] == metric['within8']
            measurements.append(dict(id=rid,x=x,y=y,**metric))
        captures.append(dict(path=path,sha256=sha(source),measurements=measurements))

    english = json.loads((PACK/"language-en.json").read_text())["rows"]
    expected = {'Calls':[2164,3519,3529,4013,5380], 'Menu':[2223,3087,6425],
                'Select':[2270,3117,6895,7771,7773,7777], 'More':[2232,2233,3100]}
    for text,slots in expected.items():
        assert [r['id'] for r in english if r['text']==text] == slots
    assert not any(r['text']=='select' for r in english)
    assert not any(r['text']=='Select ' for r in english)
    report=dict(status='pass', original_main_sha256=firmware.sha256, assets=assets,
                layout_sha256=sha(xml_path.read_bytes()), source_frame_matches=captures,
                english_duplicate_slots=expected, english_lookup_policy='exact text; lowest matching original slot',
                fonts={name:font_metrics(ROOT/'android-launcher/native-shell/src/main/assets/sony/fs/tpa/preset/system/fonts'/name)
                       for name in ['Sans-Serif_Europe_Reg.ttf','Sans-Serif_Europe_Bd.ttf']},
                guest_execution=False, device_used=False, android_state_runtime_verified=False,
                font_raster_metrics_verified=False, literal_status_symbol_names_recovered=False,
                limits=['opaque pixels only; no partial-alpha blend qualification',
                        'battery decile and signal-level mapping are Android adaptations',
                        'charging overlay original state/animation policy is not recovered'])
    (OUT/'verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(dict(status='pass', original_assets=len(assets), source_frames=len(captures),
                          matched_opaque_pixels=sum(m['within8'] for c in captures for m in c['measurements']),
                          font_raster_metrics_verified=False, android_runtime_verified=False)))


if __name__ == '__main__':
    main()
