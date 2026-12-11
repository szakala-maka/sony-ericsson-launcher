"""Independent stdlib reference: original bytes -> tags/actions/bitmap hashes -> Java JSON and PNGs."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import struct
import zlib


class Bits:
    def __init__(self, data: bytes, pos: int = 0):
        self.data, self.bit = data, pos * 8

    @property
    def pos(self):
        return (self.bit + 7) // 8

    def align(self):
        self.bit = self.pos * 8

    def read(self, n: int, signed=False):
        result = 0
        for _ in range(n):
            result = (result << 1) | ((self.data[self.bit // 8] >> (7 - self.bit % 8)) & 1)
            self.bit += 1
        return result - (1 << n) if signed and n and result & (1 << (n - 1)) else result

    def ui(self, n):
        self.align()
        p = self.pos
        self.bit += n * 8
        return int.from_bytes(self.data[p:p+n], "little")


def rect(r):
    r.align()
    n = r.read(5)
    result = [r.read(n, True) for _ in range(4)]
    r.align()
    return result


def matrix(r):
    r.align()
    a = d = 1.
    b = c = 0.
    if r.read(1):
        n = r.read(5)
        a, d = (r.read(n, True) / 65536 for _ in range(2))
    if r.read(1):
        n = r.read(5)
        b, c = (r.read(n, True) / 65536 for _ in range(2))
    n = r.read(5)
    x, y = r.read(n, True), r.read(n, True)
    r.align()
    return [a, b, c, d, x, y]


def bitmap(payload, tag):
    cid, fmt, width, height = struct.unpack_from("<HBHH", payload)
    p = 7
    palette = 0
    if fmt == 3:
        palette = payload[p] + 1
        p += 1
    raw = zlib.decompress(payload[p:])
    alpha = tag == 36
    pixels = bytearray()
    for y in range(height):
        for x in range(width):
            a = 255
            if fmt == 3:
                entry_size = 4 if alpha else 3
                index = raw[palette * entry_size + y * ((width + 3) & ~3) + x]
                channels = raw[index * entry_size:(index+1) * entry_size]
                red, green, blue = channels[:3]
                if alpha:
                    a = channels[3]
            elif fmt == 5:
                a0, red, green, blue = raw[(y*width+x)*4:(y*width+x+1)*4]
                if alpha:
                    a = a0
                    red, green, blue = [min(255, (v * 255 + a // 2) // a) if a else 0 for v in (red, green, blue)]
            else:
                raise AssertionError(f"Reference not qualified for format {fmt}")
            pixels += bytes((a, red, green, blue))
    return cid, width, height, fmt, bytes(pixels)


def shape(payload, tag):
    r = Bits(payload)
    cid = r.ui(2)
    bounds = rect(r)
    fills, lines, edges = [], [], []

    def styles():
        n = r.ui(1)
        if n == 255 and tag != 2:
            n = r.ui(2)
        for _ in range(n):
            kind = r.ui(1)
            if kind == 0:
                for _ in range(4 if tag == 32 else 3):
                    r.ui(1)
            elif kind in (64, 65, 66, 67):
                r.ui(2)
                matrix(r)
            else:
                raise AssertionError(f"New corpus gradient/fill {kind}")
            fills.append(kind)
        n = r.ui(1)
        if n == 255 and tag != 2:
            n = r.ui(2)
        for _ in range(n):
            r.ui(2)
            for _ in range(4 if tag == 32 else 3):
                r.ui(1)
            lines.append(1)

    styles()
    r.align()
    fb, lb = r.read(4), r.read(4)
    x = y = f0 = f1 = line = base_f = base_l = 0
    while True:
        if not r.read(1):
            flags = r.read(5)
            if not flags:
                break
            if flags & 1:
                n = r.read(5)
                x, y = r.read(n, True), r.read(n, True)
            if flags & 2:
                v = r.read(fb)
                f0 = v + base_f if v else 0
            if flags & 4:
                v = r.read(fb)
                f1 = v + base_f if v else 0
            if flags & 8:
                v = r.read(lb)
                line = v + base_l if v else 0
            if flags & 16:
                r.align()
                base_f, base_l = len(fills), len(lines)
                styles()
                r.align()
                fb, lb = r.read(4), r.read(4)
        else:
            straight, n = r.read(1), r.read(4) + 2
            cx, cy = nx, ny = x, y
            if straight:
                if r.read(1):
                    nx, ny = x + r.read(n, True), y + r.read(n, True)
                elif r.read(1):
                    ny += r.read(n, True)
                else:
                    nx += r.read(n, True)
            else:
                cx, cy = x + r.read(n, True), y + r.read(n, True)
                nx, ny = cx + r.read(n, True), cy + r.read(n, True)
            edges.append([x, y, cx, cy, nx, ny, int(not straight), f0, f1, line])
            x, y = nx, ny
    return cid, bounds, edges


def actions(data, p, end):
    result = []
    while p < end:
        offset, code = p, data[p]
        p += 1
        if not code:
            break
        size = 0
        if code >= 128:
            size = struct.unpack_from("<H", data, p)[0]
            p += 2
        result.append((offset, code, data[p:p+size].hex()))
        p += size
    assert not any(data[p:end])
    return result


def scan(data, pos, end, timeline=0):
    tags, operations, images, shapes = [], [], {}, {}
    frame = 0
    while pos < end:
        offset = pos
        h = struct.unpack_from("<H", data, pos)[0]
        pos += 2
        code, size = h >> 6, h & 63
        if size == 63:
            size = struct.unpack_from("<I", data, pos)[0]
            pos += 4
        stop = pos + size
        assert stop <= end
        tags.append(dict(code=code, offset=offset, length=size, timeline=timeline, frame=frame))
        if code == 39:
            cid, count = struct.unpack_from("<HH", data, pos)
            sub = scan(data, pos+4, stop, cid)
            tags.extend(sub[0]); operations.extend(sub[1]); images.update(sub[2]); shapes.update(sub[3])
            assert sub[4] == count
        elif code in (20, 36):
            image = bitmap(data[pos:stop], code)
            images[image[0]] = image[1:]
        elif code in (2, 22, 32):
            cid, bounds, edges = shape(data[pos:stop], code)
            shapes[cid] = (bounds, edges)
        elif code == 12:
            operations.extend(actions(data, pos, stop))
        elif code == 34:
            # Conditional action offset is relative to the UI16 field at payload+3.
            action_offset = struct.unpack_from("<H", data, pos+3)[0]
            p = pos + 3 + action_offset
            if action_offset:
                while p < stop:
                    start = p
                    size, condition = struct.unpack_from("<HH", data, p)
                    p += 4
                    e = stop if not size else start + size
                    operations.extend(actions(data, p, e))
                    p = e
                    if not size:
                        break
        elif code == 1:
            frame += 1
        pos = stop
        if code == 0:
            break
    assert pos == end
    return tags, operations, images, shapes, frame


def png_argb(path):
    data = path.read_bytes()
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    compressed = bytearray(); pos = 8
    while pos < len(data):
        size, kind = struct.unpack_from(">I4s", data, pos)
        payload = data[pos+8:pos+8+size]
        if kind == b"IHDR":
            width, height, depth, color, _, _, interlace = struct.unpack(">IIBBBBB", payload)
            assert depth == 8 and color == 6 and interlace == 0
        if kind == b"IDAT":
            compressed += payload
        pos += 12 + size
    raw = zlib.decompress(compressed)
    stride = width*4; previous = bytearray(stride); pos = 0; argb = bytearray()
    for _ in range(height):
        mode = raw[pos]; row = bytearray(raw[pos+1:pos+1+stride]); pos += stride+1
        for x in range(stride):
            a = row[x-4] if x >= 4 else 0
            b = previous[x]
            c = previous[x-4] if x >= 4 else 0
            if mode == 1: row[x] = (row[x]+a) & 255
            elif mode == 2: row[x] = (row[x]+b) & 255
            elif mode == 3: row[x] = (row[x]+((a+b)//2)) & 255
            elif mode == 4:
                p = a+b-c; distances = [abs(p-a), abs(p-b), abs(p-c)]
                prediction = (a,b,c)[distances.index(min(distances))]
                row[x] = (row[x]+prediction) & 255
            else: assert mode == 0
        for x in range(0,stride,4): argb += bytes((row[x+3], row[x], row[x+1], row[x+2]))
        previous = row
    return bytes(argb)


def verify(root, output):
    report = json.loads((output / "inventory.json").read_text(encoding="utf-8"))
    totals = dict(movies=0, tags=0, actions=0, bitmaps=0, shapeEdges=0, pngs=0)
    for movie in report["movies"]:
        data = (root / movie["source"]).read_bytes()
        assert data[:4] == b"FWS\x04"
        assert hashlib.sha256(data).hexdigest() == movie["sha256"]
        assert len(data) == movie["bytes"] == struct.unpack_from("<I", data, 4)[0]
        r = Bits(data, 8)
        assert rect(r) == movie["boundsTwips"]
        assert r.ui(2)/256 == movie["fps"]
        frame_count = r.ui(2)
        tags, operations, images, shapes, frames = scan(data, r.pos, len(data))
        assert frame_count == frames == movie["root"]["declaredFrames"]
        assert tags == movie["tags"]
        java_ops = []
        timelines = [movie["root"]] + [s["timeline"] for s in movie["symbols"] if s["type"] == "Sprite"]
        for timeline in timelines:
            for frame in timeline["frames"]:
                for command in frame["commands"]:
                    if command["op"] == "actions":
                        assert command["executed"] is False
                        java_ops.extend((a["offset"], a["opcode"], a["payloadHex"]) for a in command["operations"])
        assert sorted(operations) == sorted(java_ops)
        for symbol in movie["symbols"]:
            if symbol["type"] == "BitmapSymbol":
                width, height, fmt, pixels = images[symbol["id"]]
                assert (width,height,fmt) == (symbol["width"],symbol["height"],symbol["format"])
                assert hashlib.sha256(pixels).hexdigest() == symbol["straightArgbSha256"]
                assert png_argb(output / symbol["png"]) == pixels
                totals["pngs"] += 1
            elif symbol["type"] == "Shape":
                bounds, edges = shapes[symbol["id"]]
                assert bounds == symbol["bounds"] and edges == symbol["edgeRecords"]
                totals["shapeEdges"] += len(edges)
        totals["movies"] += 1; totals["tags"] += len(tags); totals["actions"] += len(operations); totals["bitmaps"] += len(images)
    (output / "verification.json").write_text(json.dumps(dict(status="PASS", **totals), indent=2)+"\n", encoding="utf-8")
    print("PASS independent original-byte reference:", totals)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("root", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    verify(args.root, args.output)
