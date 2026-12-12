"""Compare the body of 240x320 synthetic planner screens with retained K770 captures."""
import json
from pathlib import Path
from PIL import Image, ImageChops

root = Path(__file__).resolve().parents[3]
source = root / 'artifacts/native-offline-exhaustive/pim-deep-01'
release = root / 'artifacts/android-launcher/release-0.18.0'
screens = {'month': 217, 'week': 219, 'general': 229, 'duration': 237,
           'details': 243, 'eventfields': 249, 'repeat': 251, 'daily': 253}
report = {}
for name, step in screens.items():
    images = []
    for path in (source / f'step-{step:03}.png', release / 'frames' / f'organizer-{name}.png'):
        with Image.open(path) as image:
            assert image.size == (240, 320)
            images.append(image.convert('RGB').crop((0, 28, 240, 290)))
    diff = ImageChops.difference(*images)
    counts = [max(pixel) for pixel in (diff.get_flattened_data() if hasattr(diff, "get_flattened_data") else diff.getdata())]
    report[name] = dict(step=step, pixels=len(counts), exact=counts.count(0),
                        within10=sum(v <= 10 for v in counts))
out = release / 'comparisons.json'
out.write_text(json.dumps(report, indent=2) + '\n', encoding='utf-8')
print(report)
