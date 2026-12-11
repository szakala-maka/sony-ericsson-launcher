"""Compare a native LCD PNG to the preserved original menu frame, without acceptance inflation.

Run with the installed bundled Python/Pillow/NumPy runtime. No device controls.
Differences are reported, not repaired or copied into application artwork.
"""
import hashlib
import json
from pathlib import Path
import numpy as np
from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / 'artifacts/android-launcher/fidelity-visuals'


def main():
    original = OUT / 'original-menu.png'
    native = OUT / 'native-validation-menu-final.png'
    reference = Image.open(original).convert('RGB')
    rendered = Image.open(native).convert('RGB')
    if reference.size != (240, 320) or rendered.size != reference.size:
        raise ValueError('Compare the native LCD buffer before Android presentation scaling')
    a = np.asarray(reference).astype(np.int16)
    b = np.asarray(rendered).astype(np.int16)
    rows = []
    for label, rect in [('full_display', (0, 0, 240, 320)), ('body', (0, 28, 240, 290)),
                        ('grid', (0, 64, 240, 290)), ('title', (0, 28, 240, 64)),
                        ('softkeys', (0, 290, 240, 320))]:
        x, y, r, bottom = rect
        delta = np.abs(a[y:bottom, x:r] - b[y:bottom, x:r])
        rows.append(dict(region=label, rect=rect, exact_pixels=int(np.all(delta == 0, axis=2).sum()),
                         pixels=int(delta.shape[0] * delta.shape[1]),
                         max_channel_delta_at_most_8=int((np.max(delta, axis=2) <= 8).sum()),
                         mean_absolute_channel_error=float(delta.mean())))
    bounds = {}
    for label, pixels in [('original', a), ('native', b)]:
        ys, xs = np.where(pixels[28:64].max(2) < 100)
        bounds[label] = [int(xs.min()), int(ys.min() + 28), int(xs.max() + 1), int(ys.max() + 29)]
    report = dict(kind='original-vs-native-LCD-observation', full_fidelity_pass=False,
                  original=dict(path=str(original.relative_to(ROOT)), sha256=hashlib.sha256(original.read_bytes()).hexdigest()),
                  native=dict(path=str(native.relative_to(ROOT)), sha256=hashlib.sha256(native.read_bytes()).hexdigest()),
                  regions=rows, title_ink_bounds=bounds,
                  limitations=['Status time, radio and battery use actual Android state and differ deliberately.',
                               'Exact complete-frame equivalence has NOT passed.',
                               'Font raster and translucent icon composition still differ.',
                               'One settled Messaging menu does not validate all screens or transitions.'])
    (OUT / 'native-menu-comparison.json').write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
    comparison = Image.new('RGB', (720, 320))
    comparison.paste(reference, (0, 0)); comparison.paste(rendered, (240, 0))
    comparison.paste(ImageChops.difference(reference, rendered), (480, 0))
    comparison.save(OUT / 'original-native-difference.png')
    for row in rows:
        print(row['region'], f"{100 * row['exact_pixels'] / row['pixels']:.4f}% exact", f"MAE {row['mean_absolute_channel_error']:.4f}")
    print('Title ink bounds:', bounds)
    print('Observation complete; full fidelity remains unproved.')


if __name__ == '__main__':
    main()
