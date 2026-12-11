"""Bounded original MAIN routines only: explicit inputs, no phone/guest globals.

The header reader uses read/seek interface adapters over the supplied record.
Its actual byte helpers run unmodified. The A1_P getter is a pure original
32-byte routine, executed for every pixel. No allocator, firmware boot, device,
saved RAM, filesystem driver, or renderer is executed.
"""
from __future__ import annotations

import hashlib
import struct

from capstone import Cs, CS_ARCH_ARM, CS_MODE_THUMB
from unicorn import (Uc, UC_ARCH_ARM, UC_MODE_THUMB, UC_PROT_READ, UC_PROT_WRITE,
                     UC_PROT_EXEC, UC_HOOK_CODE, UC_HOOK_MEM_READ,
                     UC_HOOK_MEM_WRITE, UC_MEM_WRITE)
from unicorn.arm_const import (UC_ARM_REG_R0, UC_ARM_REG_R1, UC_ARM_REG_R2,
                               UC_ARM_REG_R3, UC_ARM_REG_SP, UC_ARM_REG_LR,
                               UC_ARM_REG_PC)

MAIN_SHA = "86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52"
BANK_SHA = "da4cd962257b089bce09a283c718ab1623ad5c39a3c02502907f27874b822c82"

# Literal pools are included where relevant; disassembly is evidence, not used
# as the test oracle. The CPU executes original machine bytes.
WINDOWS = [
    ("bank_mode", 0x44b6aa80, 0x44b6aaba),
    ("record_header", 0x44b6af9c, 0x44b6b0ac),
    ("byte_helpers", 0x44b3de24, 0x44b3de3a),
    ("record_loader", 0x44b6b224, 0x44b6b3e0),
    ("image_create_dispatch", 0x44b63810, 0x44b6381c),
    ("image_create_thunk", 0x44b6427c, 0x44b6428c),
    ("image_create", 0x442bbaa0, 0x442bbad8),
    ("format_registry", 0x442bdca0, 0x442bde10),
    ("format_A1_P_thunk", 0x442be1a8, 0x442be1b0),
    ("format_A1_P_descriptor_getter", 0x44b0f798, 0x44b0f7a0),
    ("format_A1_P_constructor", 0x44b0f81c, 0x44b0f8f0),
    ("format_A1_P_set_pixel", 0x44b0f968, 0x44b0f998),
    ("format_A1_P_get_pixel", 0x44b0f998, 0x44b0f9b8),
]


def sha(b):
    return hashlib.sha256(b).hexdigest()


def need(condition, message):
    if not condition:
        raise ValueError(message)


def source_evidence(f):
    need(f.sha256 == MAIN_SHA, "MAIN SHA256 mismatch")
    need(f.read(0x457cc5e8, 4) == struct.pack("<I", 0x1015), "A1_P format ID changed")
    need(f.read(0x457cc5f8, 5) == b"A1_P\0", "A1_P descriptor name changed")
    need(f.read(0x457cc62c, 4) == struct.pack("<I", 0x44b0f999), "pixel getter binding changed")
    need(f.read(0x44b6b3d8, 4) == struct.pack("<I", 0x1015), "record loader format literal changed")
    c = Cs(CS_ARCH_ARM, CS_MODE_THUMB)
    c.skipdata = True
    windows = []
    for name, lo, hi in WINDOWS:
        b = f.read(lo, hi-lo)
        windows.append(dict(name=name, start=hex(lo), end_exclusive=hex(hi),
                            sha256=sha(b), raw_hex=b.hex(),
                            instructions=[dict(address=hex(i.address), bytes=i.bytes.hex(),
                                               mnemonic=i.mnemonic, operands=i.op_str)
                                          for i in c.disasm(b, lo)]))
    for name, lo, size in [("bank_header", 0x458f4fe4, 72),
                           ("format_A1_P_descriptor", 0x457cc5e8, 0x7c)]:
        b = f.read(lo, size)
        windows.append(dict(name=name, start=hex(lo), end_exclusive=hex(lo+size),
                            sha256=sha(b), raw_hex=b.hex(), kind="data"))
    return dict(main_sha256=f.sha256, bank_sha256=BANK_SHA, windows=windows)


class OriginalRoutines:
    """Strictly bounded isolated execution, no full guest execution."""
    HEADER = (0x44b6af9c, 0x44b6b0ac)
    HELPERS = (0x44b3de24, 0x44b3de3a)
    PIXEL = (0x44b0f998, 0x44b0f9b8)
    SCRATCH = 0x21000000
    STACK = 0x22000000
    STOP = 0x23000000
    READ = 0x24000000
    SEEK = 0x24000002
    OBJECT = SCRATCH
    STREAM = SCRATCH + 0x200
    OUTPUT = SCRATCH + 0x300
    PIXEL_OBJECT = SCRATCH + 0x400
    BITS = SCRATCH + 0x1000

    def __init__(self, firmware):
        self.u = Uc(UC_ARCH_ARM, UC_MODE_THUMB)
        self.instructions = 0
        self.calls = 0
        self.intervals = [self.HEADER, self.HELPERS, self.PIXEL]
        for lo, hi in self.intervals:
            self.u.mem_map(lo & ~4095, ((hi+4095) & ~4095)-(lo & ~4095), UC_PROT_READ | UC_PROT_EXEC)
            self.u.mem_write(lo, firmware.read(lo, hi-lo))
        self.u.mem_map(self.SCRATCH, 0x4000, UC_PROT_READ | UC_PROT_WRITE)
        self.u.mem_map(self.STACK, 4096, UC_PROT_READ | UC_PROT_WRITE)
        self.u.mem_map(self.STOP, 4096, UC_PROT_READ | UC_PROT_EXEC)
        self.u.mem_map(self.READ, 4096, UC_PROT_READ | UC_PROT_EXEC)
        self.u.mem_write(self.READ, b"\x70\x47\x70\x47")  # Adapter return, bx lr.
        self.ranges = []
        self.reads = []
        self.record = b""
        self.cursor = 0
        self.u.hook_add(UC_HOOK_CODE, self._code)
        self.u.hook_add(UC_HOOK_MEM_READ | UC_HOOK_MEM_WRITE, self._memory)

    def _memory(self, u, access, a, size, value, unused):
        write = access == UC_MEM_WRITE
        need(any(lo <= a and a+size <= hi and (not write or writable)
                 for lo, hi, writable in self.ranges),
             f"original routine escaped explicit data ranges: {a:#x}+{size}")
        if write:
            self.writes.append((a, size))

    def _code(self, u, a, size, unused):
        self.instructions += 1
        if a in (self.READ, self.SEEK):
            need(self.active == "header", "adapter used by pure pixel getter")
            need(u.reg_read(UC_ARM_REG_R0) == self.STREAM, "unexpected stream object")
            r1 = u.reg_read(UC_ARM_REG_R1)
            r2 = u.reg_read(UC_ARM_REG_R2)
            if a == self.SEEK:
                need(r1 == 0 and r2 == 0, "header seek escaped supplied record")
                self.cursor = r1
                u.reg_write(UC_ARM_REG_R0, self.cursor)
            else:
                need(r2 == 1 and self.cursor < len(self.record), "header adapter read bounds")
                need(any(lo <= r1 and r1+1 <= hi and writable
                         for lo, hi, writable in self.ranges), "adapter destination bounds")
                u.mem_write(r1, self.record[self.cursor:self.cursor+1])
                self.reads.append(self.cursor)
                self.cursor += 1
                u.reg_write(UC_ARM_REG_R0, 1)
            return
        allowed = [self.HEADER, self.HELPERS] if self.active == "header" else [self.PIXEL]
        need(any(lo <= a and a+size <= hi for lo, hi in allowed),
             f"original execution escaped allowed functions: {a:#x}")

    def _run(self, start, r0, r1, r2):
        self.writes = []
        for reg, value in [(UC_ARM_REG_R0, r0), (UC_ARM_REG_R1, r1),
                           (UC_ARM_REG_R2, r2), (UC_ARM_REG_R3, 0),
                           (UC_ARM_REG_SP, self.STACK+4096),
                           (UC_ARM_REG_LR, self.STOP | 1)]:
            self.u.reg_write(reg, value)
        self.u.emu_start(start | 1, self.STOP, count=2000)
        need(self.u.reg_read(UC_ARM_REG_PC) == self.STOP, "original routine did not return within instruction bound")
        need(self.u.reg_read(UC_ARM_REG_SP) == self.STACK+4096, "unbalanced scratch stack")
        self.calls += 1
        return self.u.reg_read(UC_ARM_REG_R0)

    def header(self, record):
        self.active = "header"
        self.record = record
        self.reads = []
        self.cursor = 0
        # Explicit bank mode 0 and offset 0; no original global state supplied.
        self.u.mem_write(self.OBJECT, bytes(0x100))
        self.u.mem_write(self.OBJECT+0x30, struct.pack("<I", self.STREAM))
        self.u.mem_write(self.STREAM, bytes(0x20))
        self.u.mem_write(self.STREAM+4, struct.pack("<I", self.READ | 1))
        self.u.mem_write(self.STREAM+12, struct.pack("<I", self.SEEK | 1))
        self.u.mem_write(self.OUTPUT, b"\xa5"*16)
        self.ranges = [(self.OBJECT, self.OBJECT+0x100, False),
                       (self.STREAM, self.STREAM+0x20, False),
                       (self.OUTPUT, self.OUTPUT+16, True),
                       (self.STACK+4000, self.STACK+4096, True)]
        result = self._run(self.HEADER[0], self.OBJECT, 0, self.OUTPUT)
        need(result == 1 and self.cursor == 7 and self.reads == list(range(7)),
             "original header did not consume exact seven bytes")
        output = bytes(self.u.mem_read(self.OUTPUT, 16))
        need(output[0] == 0 and output[14] == 1, "unexpected original type fields")
        return output, struct.unpack_from("<HHhhhh", output, 2)

    def coverage(self, record):
        self.active = "pixel"
        w, h = record[1:3]
        payload = record[7:]
        self.u.mem_write(self.PIXEL_OBJECT, bytes(0x58))
        self.u.mem_write(self.PIXEL_OBJECT+0x4c, struct.pack("<II", self.BITS, w))
        self.u.mem_write(self.BITS, payload)
        self.ranges = [(self.PIXEL_OBJECT, self.PIXEL_OBJECT+0x58, False),
                       (self.BITS, self.BITS+len(payload), False),
                       (self.STACK+4000, self.STACK+4096, True)]
        result = bytearray()
        for y in range(h):
            for x in range(w):
                word = self._run(self.PIXEL[0], self.PIXEL_OBJECT, x, y)
                need(word in (0, 0xff000000), "unexpected original A1_P pixel word")
                result.append(word >> 24)
        return bytes(result)
