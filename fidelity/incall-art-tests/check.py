"""Verify K770 call resources. Use --sheet for a Pillow contact sheet."""
import argparse
from hashlib import sha256
import json
from pathlib import Path
import struct
import zlib


LAUNCHER = Path(__file__).resolve().parents[2]
ROOT = LAUNCHER.parent if LAUNCHER.name == "android-launcher" else LAUNCHER
SONY = LAUNCHER / "native-shell/src/main/assets/sony"
MAIN = ROOT / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn"
SHEET = ROOT / "artifacts/android-launcher/release-0.24.0/call-art.png"

# Numeric hashes pin records whose text names have not been established.
NAMES = {
    58859: "CALL_BT_HF_CONNECTED_ICN",
    60881: "OFF_HOOK_ICN",
    60882: "OHF_ICN",
    60883: "ON_HOOK_ICN",
    62233: "UMTS_CALL_HANDLING_ICN",
    62234: "UMTS_CALLHANDLING_BG_ICN",
    62235: 0x57EE78,
    62242: "UMTS_INCOMING_VIDEO_CALL_BT_HF_CONNECTED_ICN",
    62244: 0x21618F,
    62245: 0x8FD610,
    62246: 0xC8810A,
    62247: "UMTS_MIC_MUTED_ICN",
    62248: "UMTS_MO_CALL_ICN",
    62249: "UMTS_MT_CALL_ICN",
    62250: "UMTS_MUTED_ICN",
    62257: "UMTS_OUTGOING_VIDEO_CALL_BT_HF_CONNECTED_ICN",
}
for frame in range(6):
    if frame < 5:
        NAMES[60308 + frame] = f"INCOMING_CALL_ANIM_{frame:02d}_ICN"
    NAMES[60889 + frame] = f"OUTGOING_CALL_ANIM_{frame:02d}_ICN"
    NAMES[62236 + frame] = 0x74514C ^ frame
    NAMES[62251 + frame] = 0x64C504 ^ frame

SIZES = {
    58859: (240, 196), 62233: (240, 196), 62235: (240, 196),
    62234: (240, 266), 60881: (20, 20), 60883: (20, 20),
    60882: (26, 24), 62250: (26, 24), 62244: (25, 25),
    **{i: (240, 194) for i in (62245, 62246, 62247)},
}

# MAIN file offset, first bank ID, frame count
SEQUENCES = [
    (0x1B9FFC4, 60308, 5), (0x1B9FF5C, 60889, 5),
    (0x1BA0234, 62236, 6), (0x1BA01BC, 62251, 6),
]


def name_hash(name):
    # OriginalSymbolTable.nameHash, restricted to uppercase icon symbols.
    value = 0
    for char in name:
        digit = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ_".index(char)
        value = ((value << 6 | digit) ^ (value >> 18)) & 0xFFFFFF
    return value


def verify_art():
    table = (SONY / "linked/icons.tbl").read_bytes()
    assert sha256(table).hexdigest() == "6c98d251df00cbad500527826e49b76ad6215b98836d97ec8c29fb5ba81fbdff"
    pairs = list(struct.iter_unpack("<II", table))
    symbols = dict(pairs)
    assert len(symbols) == len(pairs) == 2005 and pairs == sorted(pairs)
    bank = SONY / "bank"
    provenance = json.loads((bank / "provenance.json").read_bytes())
    records = {record["id"]: record for record in provenance["records"]}
    pixels = {}
    for number, name in NAMES.items():
        key = name_hash(name) if isinstance(name, str) else name
        assert symbols.get(key) == number, (number, name)
        raw = (bank / f"{number}.icn").read_bytes()
        assert sha256(raw).hexdigest() == records[number]["sha256"], number
        w, h = SIZES.get(number, (195, 94))
        assert struct.unpack_from("<BHHbbHHB", raw) == (0xAA, w, h, 0, 0, w, h, 0x5A), number
        decoder = zlib.decompressobj()
        pixels[number] = decoder.decompress(raw[12:])
        assert decoder.eof and not decoder.unused_data and len(pixels[number]) == w*h*4, number
    assert pixels[62234] == bytes.fromhex("dedbdeff") * (240 * 266)
    assert pixels[62235] == pixels[58859]
    assert pixels[62241] == pixels[62256]
    named = sum(isinstance(name, str) for name in NAMES.values())
    print(f"PASS {named} symbol names, {len(NAMES)-named} numeric hashes, {len(pixels)} bank records")
    return pixels


def verify_main():
    data = MAIN.read_bytes()
    assert sha256(data).hexdigest() == "86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52"
    assert struct.unpack_from("<5I", data, 0xDADAF4) == (62246, 62245, 62247, 62235, 62233)
    for offset, first, count in SEQUENCES:
        for frame in range(count):
            entry = struct.unpack_from("<9H", data, offset + 18*frame)
            assert entry == (first + frame, 0, 0, 0, 0, 0, 300, 0x0200, 0), entry
        descriptor = (offset + 18*count + 3) & ~3
        assert struct.unpack_from("<HHII", data, descriptor) == (1, first, count, offset + 0x4413CAC0)
        print(f"PASS MAIN {offset:#x}  {first}-{first+count-1}  {count} frames  timing field 300")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run with Python assertions enabled")
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sheet", action="store_true")
    parser.add_argument("--require-main", action="store_true")
    args = parser.parse_args()
    pixels = verify_art()
    if MAIN.exists() or args.require_main:
        verify_main()
    else:
        print("SKIP original MAIN sequences (private firmware unavailable)")
    if args.sheet:
        from sheet import render
        render(pixels, SIZES, SHEET)
