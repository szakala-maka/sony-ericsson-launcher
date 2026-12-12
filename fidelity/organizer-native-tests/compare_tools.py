"""Compare the body of 240x320 synthetic utility screens with retained K770 captures."""
import json
from pathlib import Path
from PIL import Image, ImageChops

root = Path(__file__).resolve().parents[3]
source = root / 'artifacts/native-offline-exhaustive/utilities-live'
release = root / 'artifacts/android-launcher/release-0.20.0'
screens = {
    'calc': 6, 'minus': 7, 'five': 8, 'more8': 9, 'save': 10, 'clear': 11,
    'recall': 12, 'negative': 15, 'product': 16, 'quotient': 18, 'decimal': 19,
    'percent': 25, 'chain': 26, 'zero': 27, 'nine': 30, 'large': 39, 'timer': 48, 'three': 49,
    'partial': 64, 'two': 72, 'four': 76, 'watch': 78, 'lap4': 83, 'lap3': 84,
    'lap2': 85, 'lap1': 86, 'continue': 90,
}
report = {}
for name, step in screens.items():
    images = []
    for path in (source / f'step-{step:03}.png', release / 'frames' / f'organizer-tools-{name}.png'):
        with Image.open(path) as image:
            assert image.size == (240, 320)
            images.append(image.convert('RGB').crop((0, 28, 240, 290)))
    diff = ImageChops.difference(*images)
    counts = [max(pixel) for pixel in (diff.get_flattened_data() if hasattr(diff,'get_flattened_data') else diff.getdata())]
    report[name] = dict(step=step, pixels=len(counts), exact=counts.count(0),
                        within10=sum(v <= 10 for v in counts))
out = release / 'comparisons.json'
out.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
print('Within 10 RGB levels of each captured LCD')
for key, data in report.items():
    print(key, data['within10'], '/', data['pixels'])
