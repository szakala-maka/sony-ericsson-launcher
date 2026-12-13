"""Read local K770 originals and exercise the isolated StatusRow allocator."""
from itertools import combinations
from pathlib import Path
import struct
import sys
import xml.etree.ElementTree as ET

from unicorn import Uc, UC_ARCH_ARM, UC_HOOK_CODE, UC_MODE_THUMB
from unicorn.arm_const import UC_ARM_REG_LR, UC_ARM_REG_PC, UC_ARM_REG_R0, UC_ARM_REG_R1, UC_ARM_REG_SP

ROOT = Path(__file__).resolve().parents[3]
ASSETS = ROOT / "android-launcher/native-shell/src/main/assets/sony"
sys.path.insert(0, str(ROOT / "android-launcher/fidelity/resource-linker"))
from link_resources import MAIN, MAIN_SHA, descriptor, load_firmware, resolve
from icon_bank import decode_record, read_bank

# Expected in placement table order. Values are (switch case, name hash, group byte).
STATUS = {
    58868: (65, 0x927F1B, 2),
    61091: (2, 0xF013A8, 3),
    60057: (29, 0xC9D754, 5),
    62309: (17, 0xA8A493, 12),
    60839: (5, 0xC617BC, 12),
    58920: (40, 0x24114A, 13),
    60443: (1, 0xC5E3A1, 14),
    62232: (12, 0x53ED99, 17),
    60974: (30, 0x4976CC, 19),
}
# Hash-consistent interpretations only. MAIN need not store the original spelling.
CANDIDATES = {
    "CALLS_INCOMING_ICN": 58862,
    "CALLS_MISSED_ICN": 58866,
    "CALLS_MISSED_STATUS_ICN": 58868,
    "CALLS_OUTGOING_ICN": 58872,
    "DIVERTED_ICN": 60057,
    "KEYLOCK_ICN": 60443,
    "MSG_UI_MESSAGE_STATUS_BAR_ICN": 60773,
    "MSG_UI_TEXT_MESSAGE_STATUS_BAR_ICN": 60839,
    "SILENT_MODE_ICN": 61091,
    "VOICEMAIL_ICN": 62309,
    "VOICEMAIL_LINE1_ICN": 62312,
}
EMPTY = 0xFFFF
IDS = 0x45CDD43C
GROUPS = IDS + 163 * 2
PLACEMENTS = GROUPS + 49 * 4


def check_resources(fw):
    icons = descriptor(fw, 0x458BC36C)
    for candidate, rid in CANDIDATES.items():
        assert resolve(candidate, icons)[0] == rid, candidate
    records = {row["id"]: row["record"] for row in read_bank(fw)[1]}
    rows = list(struct.iter_unpack("<HBB", fw.read(PLACEMENTS, 155 * 4)))
    assert 60773 not in {i for i, _, _ in rows}  # stacked envelopes
    assert [(i, g, field) for i, g, field in rows if i in STATUS] == [
        (i, group, 1) for i, (_, _, group) in STATUS.items()]
    for rid, (_, name_hash, _) in STATUS.items():
        assert [h for h, i in icons["pairs"] if i == rid] == [name_hash]
        assert not any(c["id"] == rid for c in icons["collisions"])
        assert (ASSETS / "bank" / f"{rid}.icn").read_bytes() == records[rid]
        art = decode_record(records[rid])
        assert (art["width"], art["height"], art["x_offset"], art["y_offset"]) == (26, 24, 0, 0)
        assert art["format"] == "zlib-RGBA"
    for rid in (58866, 60510, 61067, 61026):  # call list and ActivityMenu rows
        art = decode_record(records[rid])
        assert (art["width"], art["height"]) == (25, 25)
        assert rid not in {i for i, _, _ in rows}
    print("PASS original records, hashes, bounds and separate ActivityMenu artwork")


def layout():
    xml = ET.parse(ASSETS / "fs/tpa/system/layout/layout.xml")
    row = xml.find("./object[@name='StatusRow']")
    assert row.find("./settings/sett[@name='Height']").get("value") == "28"
    attrs = [int(a.get("value")) for a in row.find("attributes")]
    assert attrs[:5] == [114, 195, 7, 23, 11] and len(attrs) == 71
    cells = [attrs[n:n+6] for n in range(5, len(attrs), 6)]
    assert cells[1:7] == [[x, x+26, 2, 26, 1, 1] for x in range(32, 173, 28)]
    assert [cell[5] for cell in cells] == [0] + [1]*6 + [2, 3, 4, 5]
    return b"".join(struct.pack("<4hBB", *cell) for cell in cells)


def exercise(fw, cells):
    cpu = Uc(UC_ARCH_ARM, UC_MODE_THUMB)
    ram, stop = 0x100000, 0x110000
    cpu.mem_map(ram, 0x10000)
    for page in (0x44F1F000, 0x44F29000, 0x44F31000, 0x45184000, 0x453F9000,
                 0x45407000, 0x45457000, 0x4548C000, 0x4548D000, 0x4548E000,
                 0x45494000, 0x454AE000, 0x45CDB000, 0x45CDD000):
        cpu.mem_map(page, 0x1000)
        cpu.mem_write(page, fw.read(page, 0x1000))

    def call(pc, r0, r1=0):
        for reg, value in ((UC_ARM_REG_R0, r0), (UC_ARM_REG_R1, r1),
                           (UC_ARM_REG_SP, stop-16), (UC_ARM_REG_LR, stop+1)):
            cpu.reg_write(reg, value)
        cpu.emu_start(pc | 1, stop, count=500000)
        assert cpu.reg_read(UC_ARM_REG_PC) == stop
        return cpu.reg_read(UC_ARM_REG_R0)

    for rid, (case, _, _) in STATUS.items():
        assert call(0x454074F0, case) == rid

    # Observe the setter arguments. Supply only the result of the call-log query.
    seen = []

    def observe(uc, address, size, data):
        args = uc.reg_read(UC_ARM_REG_R0), uc.reg_read(UC_ARM_REG_R1)
        if address == 0x44F29DB8:
            assert args == (31, 0)
            uc.reg_write(UC_ARM_REG_R0, query)
        else:
            seen.append(args)
        uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))

    for address in (0x44F29DB8, 0x453F9910):
        cpu.hook_add(UC_HOOK_CODE, observe, begin=address, end=address)
    for query in (1, 0):
        call(0x44F1FD5C, 0)
        call(0x44F319EC, 0)
        call(0x45184318, 1, query)
    assert seen == [(58868, 1), (60839, 1), (58868, 0), (60839, 0)], seen
    print("PASS call and message paths to common status setter")

    def allocator(uc, address, size, data):
        nonlocal heap
        block = 0
        if address == 0x45457488:
            block = heap
            heap += (uc.reg_read(UC_ARM_REG_R1) + 7) & ~7
            assert heap < stop - 0x1000
        uc.reg_write(UC_ARM_REG_R0, block)
        uc.reg_write(UC_ARM_REG_PC, uc.reg_read(UC_ARM_REG_LR))

    # Supply temporary buffers and ignore frees. MAIN does the selection and placement.
    for address in (0x45457488, 0x45457470):
        cpu.hook_add(UC_HOOK_CODE, allocator, begin=address, end=address)
    owner, slots, result = ram+0x100, ram+0x200, ram+0x300
    cpu.mem_write(owner+0xB4, struct.pack("<I", ram))
    heap = ram+0x400
    call(0x454AE7B8, owner)
    flags, *tables = struct.unpack("<9I", cpu.mem_read(ram, 36))
    assert tables == [PLACEMENTS, 155, 0, 0, IDS, 163, GROUPS, 49]
    ids = struct.unpack("<163H", fw.read(IDS, 326))
    cpu.mem_write(ram+12, struct.pack("<II", slots, 11))
    cpu.mem_write(slots, cells)
    checked = 0
    for n in range(7):  # up to six available field-1 slots
        for active in combinations(STATUS, n):
            heap = ram + 0x500
            mask = sum(1 << ids.index(i) for i in (*active, 60171, 58774))
            cpu.mem_write(flags, mask.to_bytes(21, "little"))
            cpu.mem_write(ram+0x24, bytes(4))  # invalidate cached output
            cpu.mem_write(result, bytes(4))
            call(0x4548CF0C, ram, result)
            ptr, = struct.unpack("<I", cpu.mem_read(result, 4))
            actual = struct.unpack("<11H", cpu.mem_read(ptr, 22))
            expected = (EMPTY,) + active + (EMPTY,)*(6-n) + (60171, 58774, EMPTY, EMPTY)
            assert actual == expected, (active, actual, expected)
            checked += 1
    print(f"PASS MAIN switch, table setup and {checked} combinations with radio and battery")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O to enable verification")
    firmware = load_firmware(ROOT / MAIN)
    assert firmware.sha256 == MAIN_SHA
    check_resources(firmware)
    exercise(firmware, layout())
