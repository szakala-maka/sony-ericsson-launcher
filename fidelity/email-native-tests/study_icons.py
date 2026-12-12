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

capture=ROOT/'artifacts/native-offline-exhaustive/settings-finish-full-shell-06'
report={}
for name,regions in [('email-settings-list',[(0,62,35,100)]),('email-root-actual',[(0,63+i*31,31,96+i*31) for i in range(7)])]:
    path=capture/(name+'.png')
    frame=np.asarray(Image.open(path).convert('RGB')).astype(np.int32)
    hits=[search(frame,region,rows)[0] for region in regions]
    report[name]=dict(sha256=sha(path.read_bytes()),icons=hits)
    print(name,[(i['id'],i['x'],i['y'],i['max_error'],i['opaque_pixels']) for i in hits])
    assert all(i['max_error']==0 for i in hits)
Path(__file__).with_name('email-icons.json').write_text(json.dumps(report,indent=2)+'\n')
