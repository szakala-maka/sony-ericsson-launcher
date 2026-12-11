"""Read original XML/THM/bank and measure against existing LCD captures. No guest IO.

Run with the installed document Python (Pillow + numpy); output stays here.
Only opaque source pixels contribute to icon matching; no font comparison claim.
"""
from pathlib import Path
from io import BytesIO
import hashlib
import json
import tarfile
import xml.etree.ElementTree as ET
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
OUT = Path(__file__).resolve().parent
ASSETS = ROOT / 'android-launcher/native-shell/src/main/assets'
PACK = ROOT / 'artifacts/android-launcher/resource-linker/linked-v2'


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def match(icon, frame, xs, ys):
    rgba = np.asarray(icon.convert('RGBA'), dtype=np.int16)
    dy, dx = np.where(rgba[:, :, 3] == 255)
    colors = rgba[dy, dx, :3]
    sampled = np.arange(0, len(dx), max(1, len(dx) // 40))
    best = None
    for order in ['RGBA', 'BGRA']:
        value = colors if order == 'RGBA' else colors[:, ::-1]
        for y in ys:
            for x in xs:
                inside = (x + dx[sampled] >= 0) & (x + dx[sampled] < 240)
                sx, sy, sc = dx[sampled][inside], dy[sampled][inside], value[sampled][inside]
                score = np.abs(frame[y+sy, x+sx] - sc).sum()
                if best is None or score < best[0]: best = int(score), x, y, order
    score, x, y, order = best
    inside = (x + dx >= 0) & (x + dx < 240)
    dx, dy, colors = dx[inside], dy[inside], colors[inside]
    if order == 'BGRA': colors = colors[:, ::-1]
    error = np.abs(frame[y+dy, x+dx] - colors)
    return dict(x=x, y=y, width=icon.width, height=icon.height, channels=order,
                opaque=len(dx), within8=int((error.max(axis=1) <= 8).sum()),
                mean_absolute_channel_error=float(error.mean()))


def main():
    layout_path = ASSETS / 'sony/fs/tpa/system/layout/layout.xml'
    menu_path = ASSETS / 'sony/fs/tpa/preset/system/menu/menu.ml'
    theme_path = ASSETS / 'sony/custom/Theme_Sony Ericsson_6024.1.thm'
    layout = ET.parse(layout_path)
    bar = next(x for x in layout.iter('object') if x.get('name') == 'TabMenuBar')
    attributes = [x.get('value') for x in bar.find('attributes')]
    assert attributes == ['68','4','33','39','48','10','240','68','5','33','39','48','11','55']
    roots = [m for m in ET.parse(menu_path).iter('menu') if m.get('layout') == 'TabMenu']
    assert [m.get('id') for m in roots] == ['Messaging_UnifiedSettingsTabMenuId','SettingsTabMenuId']
    icons = {x['symbol']: x for x in json.loads((PACK/'menu-links.json').read_text())['icons']}
    with tarfile.open(theme_path) as archive:
        theme = ET.fromstring(archive.extractfile('Theme.xml').read())
        theme_images = {}
        for x in theme:
            if x.tag in ['Tab_image','Tab_selected_image','Tab_unselected_image','Highlight_image','Highlight_small_image']:
                image = Image.open(BytesIO(archive.extractfile(x.get('Source')).read())).convert('RGBA')
                theme_images[x.tag] = dict(source=x.get('Source'), width=image.width, height=image.height)
                image.save(OUT/(x.tag+'.png'))
    frames = [
        ('artifacts/native-home/gui-first-settings.ppm', 0),
        ('artifacts/native-offline-settings/third/011-display.ppm', 2),
        ('artifacts/native-offline-settings/third/055-connectivity-actual.ppm', 4),
    ]
    results = []
    entries = roots[1].findall('element')
    for path, focus in frames:
        source = ROOT/path
        image = Image.open(source).convert('RGB')
        assert image.size == (240,320)
        image.save(OUT/(source.stem+'.png'))
        frame = np.asarray(image,dtype=np.int16)
        matches=[]
        for i, entry in enumerate(entries):
            symbol = next(x.text for x in entry.findall('icon') if x.get('pos') == ('selected' if i == focus else 'unselected'))
            item=icons[symbol]
            icon_path=PACK/item['image_path']
            icon=Image.open(icon_path).convert('RGBA')
            target_x=max(0,min(170,i*48-11)) if i==focus else i*48
            width=69 if i==focus else 48
            expected_x=target_x+(width-icon.width)//2
            m=match(icon,frame,range(expected_x-5,expected_x+6),range(28,66-icon.height+1))
            assert (m['x'],m['y']) == (expected_x,30), 'original icon placement differs from source geometry'
            if i == focus:
                assert m['within8'] == m['opaque'], 'selected original icon pixel comparison failed'
            m.update(index=i, symbol=symbol, original_id=item['id'], source_sha256=sha(icon_path))
            matches.append(m)
        results.append(dict(source=path,source_sha256=sha(source),focus=focus,matches=matches))
    report=dict(layout_attributes=attributes,theme_images=theme_images,
                pins={str(p.relative_to(ROOT)).replace('\\','/'):sha(p) for p in [layout_path,menu_path,theme_path]},
                tab_roots=[dict(id=m.get('id'),tabs=[dict(id=e.get('id'),labels=[x.attrib for x in e.findall('label')],
                    icons=[dict(x.attrib,symbol=x.text) for x in e.findall('icon')],
                    children=[x.attrib for x in e.findall('menu')]) for e in m.findall('element')]) for m in roots],
                frames=results,status='pass',placements=15,selected_opaque_pixels=sum(
                    x['opaque'] for f in results for x in f['matches'] if x['index']==f['focus']),
                qualification='Original-frame icon location/bytes only. No Android bitmap/font equivalence assertion.')
    (OUT/'evidence.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(results,indent=2))


if __name__ == '__main__': main()
