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
path=ROOT/'research/offline-messaging-route/runs/mms-local-route-cold-02/step-023.png'
frame=np.asarray(Image.open(path).convert('RGB')).astype(np.int32)
out={'source':str(path.relative_to(ROOT)),'sha256':sha(path.read_bytes()),'toolbar':[]}
for i in range(6):
    roi=[i*40,255,min(240,i*40+40),289]
    found=search(frame,roi,rows)
    out['toolbar'].append({'slot':i,'best':found[:3]})
    print(i,json.dumps(found[:1]),flush=True)
dest=ROOT/'artifacts/android-launcher/mms-study/toolbar.json'
dest.parent.mkdir(parents=True,exist_ok=True)
dest.write_text(json.dumps(out,indent=2)+'\n')
