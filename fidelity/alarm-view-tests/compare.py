"""Compare the body of 240x320 synthetic alarm screens with retained K770 captures."""
import json
from pathlib import Path
from PIL import Image, ImageChops

root = Path(__file__).resolve().parents[3]
source = root / 'artifacts/native-offline-exhaustive/alarms-deep-retry'
release = root / 'artifacts/android-launcher/release-0.19.0'
screens = {
    'list9': 3, 'info': 4, 'form9': 6, 'time': 8, 'week': 11, 'all': 12, 'marked': 13,
    'tab9': 14, 'text': 17, 'picture': 20, 'call': 23, 'contour': 24, 'attached': 25,
    'silent': 28, 'muted': 29, 'enabled': 30, 'on': 31, 'subset': 36, 'replace': 39,
    'delete': 41, 'silentinfo': 45, 'off': 55, 'source': 60, 'sounds': 61, 'sony': 62,
    'signal': 63, 'disabled': 118,
}
report = {}
for name, step in screens.items():
    images = []
    for path in (source / f'step-{step:03}.png', release / 'frames' / f'organizer-alarm-{name}.png'):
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
