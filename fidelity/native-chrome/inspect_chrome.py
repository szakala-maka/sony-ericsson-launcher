"""Read-only original-bank/frame inspection; outputs stay beside this script."""
from __future__ import annotations
import importlib.util
import json
from pathlib import Path
import sys

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
OUT = Path(__file__).resolve().parent
PACK = ROOT / "artifacts/android-launcher/resource-linker/linked-v2"
spec = importlib.util.spec_from_file_location("frames", ROOT / "android-launcher/fidelity/desktop-behavior/measure_frames.py")
frames = importlib.util.module_from_spec(spec)
spec.loader.exec_module(frames)


def match_status():
    _, rgb = frames.read_ppm(ROOT / "artifacts/android-launcher/fidelity-reference-01/0006-main-menu-visible.ppm")
    (OUT / "original-menu.png").write_bytes(frames.png(240, 320, rgb))
    bank = json.loads((PACK / "icon-bank.json").read_text())["records"]
    results = []
    for row in bank:
        image = row["image"]
        if not (1 <= image.get("width", 0) <= 40 and 1 <= image.get("height", 0) <= 28):
            continue
        if image.get("format") != "zlib-RGBA":
            continue  # This inspection pass only compares the decoded RGBA bank records.
        w, h, raw = frames.decode_png((PACK / image["path"]).read_bytes())
        opaque = [(i % w, i // w, raw[i*4:i*4+3]) for i in range(w*h) if raw[i*4+3] == 255]
        if len(opaque) < 20:
            continue
        sample = opaque[::max(1, len(opaque)//12)]
        for side, xs in [("left", range(0, min(51, 241-w))), ("right", range(190, 241-w))]:
            best = (float("inf"), 0, 0, "")
            for swapped in (False, True):
                points = [(dx, dy, c[::-1] if swapped else c) for dx, dy, c in sample]
                for y in range(29-h):
                    for x in xs:
                        score = sum(sum(abs(rgb[((y+dy)*240+x+dx)*3+k]-color[k]) for k in range(3)) for dx,dy,color in points)
                        best = min(best, (score, x, y, "BGRA" if swapped else "RGBA"))
            score, x, y, order = best
            pixels = [(dx, dy, c[::-1] if order == "BGRA" else c) for dx,dy,c in opaque]
            error = sum(sum(abs(rgb[((y+dy)*240+x+dx)*3+k]-color[k]) for k in range(3)) for dx,dy,color in pixels)
            within = sum(all(abs(rgb[((y+dy)*240+x+dx)*3+k]-color[k]) <= 8 for k in range(3)) for dx,dy,color in pixels)
            results.append(dict(id=row["id"], side=side, x=x, y=y, width=w, height=h, channels=order,
                                opaque=len(opaque), within8=within, mae=error/(3*len(opaque))))
    results.sort(key=lambda r:r["mae"])
    (OUT / "status-matches.json").write_text(json.dumps(dict(comparisons=len(results), best=results[:40]), indent=2)+"\n")
    print(json.dumps(results[:35], indent=2))


def sheet():
    # Inspection labels only; none of this bitmap is packaged in Android.
    digits = ['111101101101111','010110010010111','111001111100111','111001111001111','101101111001001',
              '111100111001111','111100111101111','111001001001001','111101111101111','111101111001111']
    ids = list(range(58771,58813)) + [60171]
    width, height = 600, ((len(ids)+5)//6)*75
    rgb = bytearray([210,200,225]*(width*height))
    for index, rid in enumerate(ids):
        x0,y0=(index%6)*100,(index//6)*75
        for n,ch in enumerate(str(rid)):
            for p,pixel in enumerate(digits[int(ch)]):
                if pixel=='1':
                    x,y=x0+4+n*8+(p%3)*2,y0+3+(p//3)*2
                    for dx in range(2):
                        for dy in range(2):rgb[((y+dy)*width+x+dx)*3:((y+dy)*width+x+dx)*3+3]=b'\x00\x00\x00'
        w,h,raw=frames.decode_png((PACK/'icons'/f'{rid}.png').read_bytes())
        for y in range(h*2):
            for x in range(w*2):
                r,g,b,a=raw[((y//2)*w+x//2)*4:((y//2)*w+x//2)*4+4]
                offset=((y0+20+y)*width+x0+2+x)*3
                for k,c in enumerate([b,g,r]):rgb[offset+k]=(c*a+rgb[offset+k]*(255-a)+127)//255
    (OUT/'status-bank-sheet.png').write_bytes(frames.png(width,height,rgb))


if __name__ == "__main__":
    sheet() if '--sheet' in sys.argv else match_status()
