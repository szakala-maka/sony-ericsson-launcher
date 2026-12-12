"""Read preserved original LCDs and bank; no guest/device/network control."""
from pathlib import Path
import sys, json
sys.dont_write_bytecode = True
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT/'android-launcher/fidelity/editor-firmware-study'))
from search_bank import ASSETS,PACK,decode,sha,search,np,Image
rows=[]
for row in json.loads((PACK/'icon-bank.json').read_text())['records']:
    raw=(ASSETS/'bank'/f"{row['id']}.icn").read_bytes()
    rgba=decode(raw)
    if rgba is not None and 10<=rgba.shape[0]<=32 and 8<=rgba.shape[1]<=35: rows.append(dict(row,rgba=rgba))


capture=ROOT/'artifacts/native-offline-exhaustive/pim-followup-01'
report={}
for step,regions in [(73,[(0,y,32,y+35) for y in (63,121,153,185,217)]),(89,[(0,64,32,97),(0,95,32,128)]),(97,[(0,254,34,288)])]:
    path=capture/f'step-{step:03d}.png'
    frame=np.asarray(Image.open(path).convert('RGB')).astype(np.int32)
    hits=[search(frame,region,rows)[0] for region in regions]
    assert all(hit['max_error']==0 for hit in hits)
    assert [hit['id'] for hit in hits]=={73:[61077]*5,89:[58914,60983],97:[61064]}[step]
    report[path.name]=dict(sha256=sha(path.read_bytes()),icons=hits)
    print(step,[(i['id'],i['x'],i['y'],i['max_error'],i['opaque_pixels']) for i in hits])
Path(__file__).with_name('rss-icons.json').write_text(json.dumps(report,indent=2)+'\n')
