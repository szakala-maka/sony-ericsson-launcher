"""Verify the Accept calls indicator against K770 MAIN and native captures."""
from pathlib import Path
import struct
import sys
from unittest.mock import patch
import zlib

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "event-status-tests"))
import verify_event_status as events
from icon_bank import validate_png

FRAMES = events.ROOT / "artifacts/native-offline-exhaustive/settings-deep-b"
SCREENING = 58876
DIVERT = 60057
SILENT = 61091


def status_row(step):
    # Native offline PNGs use RGB8, one IDAT and filter 0 on each scanline.
    png = (FRAMES / f"step-{step}.png").read_bytes()
    validate_png(png, 240, 320)
    assert png[24:29] == bytes((8, 2, 0, 0, 0))
    size, kind = struct.unpack_from(">I4s", png, 33)
    assert kind == b"IDAT" and len(png) == 45 + size + 12
    raw = zlib.decompress(png[41:41 + size])
    stride = 1 + 240 * 3
    assert len(raw) == stride * 320 and not any(raw[::stride])
    return b"".join(raw[i + 1:i + stride] for i in range(0, stride * 28, stride))


def opaque(records, rid, width, height, x):
    record = records[rid]
    assert (events.ASSETS / "bank" / f"{rid}.icn").read_bytes() == record
    art = events.decode_record(record)
    assert (art["width"], art["height"], art["x_offset"], art["y_offset"]) == (width, height, 0, 0)
    # Same channel order and RGB565 expansion as event-status-tests/check_android.py.
    pixels = {}
    for i, (b, g, r, a) in enumerate(struct.iter_unpack("4B", art["raw_rgba"])):
        if a == 255:
            offset = 3 * ((2 + i // width) * 240 + x + i % width)
            pixels[offset] = bytes(((r >> 3) * 255 // 31, (g >> 2) * 255 // 63, (b >> 3) * 255 // 31))
    return pixels


def check_frames(fw):
    records = {row["id"]: row["record"] for row in events.read_bank(fw)[1]}
    silent = opaque(records, SILENT, 26, 24, 32)
    screening = opaque(records, SCREENING, 25, 25, 60)
    assert (len(silent), len(screening)) == (183, 224)
    baseline = status_row(518)
    assert all(baseline[p:p + 3] == rgb for p, rgb in silent.items())
    expected = bytearray(baseline)
    for p, rgb in screening.items():
        assert baseline[p:p + 3] != rgb
        expected[p:p + 3] = rgb
    for step in (519, 532):
        actual = status_row(step)
        if actual != expected:
            pixel = next(i for i, (a, b) in enumerate(zip(actual, expected)) if a != b) // 3
            raise AssertionError(f"step {step} differs at ({pixel % 240}, {pixel // 240})")
    print("PASS 183 silent pixels and exactly 224 changed pixels in both 240x28 rows")


def check_order(fw):
    icons = events.descriptor(fw, 0x458BC36C)
    assert [h for h, rid in icons["pairs"] if rid == SCREENING] == [0x8DC27A]
    rows = struct.iter_unpack("<HBB", fw.read(events.PLACEMENTS, 155 * 4))
    known = {**events.STATUS, SCREENING: (72, 0x8DC27A, 5)}
    order = list(events.STATUS)
    order.insert(order.index(DIVERT) + 1, SCREENING)
    assert [row for row in rows if row[0] in known] == [(rid, known[rid][2], 1) for rid in order]
    # Group 5 shares a slot. Exercise screening in place of diversion so the
    # original harness can still expect one cell per active indicator.
    with patch.dict(events.STATUS, {rid: known[rid] for rid in order if rid != DIVERT}, clear=True):
        events.exercise(fw, events.layout())


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable verification")
    firmware = events.load_firmware(events.ROOT / events.MAIN)
    assert firmware.sha256 == events.MAIN_SHA
    check_frames(firmware)
    check_order(firmware)
