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
    if rgba is not None and (10<=rgba.shape[0]<=32 and 8<=rgba.shape[1]<=35 or rgba.shape[:2]==(80,110)): rows.append(dict(row,rgba=rgba))


capture=ROOT/'artifacts/native-offline-exhaustive/pim-followup-01'
report={}

for step,regions in [(113,[(8,78,122,162),(126,74,160,103)]),(121,[(0,94,32,128)]),(129,[(0,94,32,128)]),(145,[(0,64,32,97),(0,95,32,128)]),(149,[(0,64,32,97),(0,95,32,128)])]:
    path=capture/f'step-{step:03d}.png'
    frame=np.asarray(Image.open(path).convert('RGB')).astype(np.int32)
    hits=[search(frame,region,rows if region[0]>100 or region[2]<100 else [r for r in rows if r['rgba'].shape[:2]==(80,110)])[0] for region in regions]
    report[path.name]=dict(sha256=sha(path.read_bytes()),icons=hits)
    print(step,[(i['id'],i['x'],i['y'],i['max_error'],i['opaque_pixels']) for i in hits])
    expected={113:[60197,60314],121:[58916],129:[58912],145:[60983,58914],149:[58916,58912]}
    assert [hit['id'] for hit in hits]==expected[step]
    assert all(hit['max_error']==0 for hit in hits)
Path(__file__).with_name('area-icons.json').write_text(json.dumps(report,indent=2)+'\n')
