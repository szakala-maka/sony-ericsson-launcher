"""Read-only bank search against preserved firmware frames; no guest connection.

Writes only artifacts/android-launcher/editor-firmware-study-01/search.json.
Candidate discovery uses opaque pixels, with unscaled source and measured BGR
icon order. Results require independent full-mask/alpha verification.
"""
from pathlib import Path
from io import BytesIO
import hashlib, json, struct, sys, zlib
sys.dont_write_bytecode = True
import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
ASSETS = ROOT / 'android-launcher/native-shell/src/main/assets/sony'
OUT = ROOT / 'artifacts/android-launcher/editor-firmware-study-01'
PACK = ROOT / 'artifacts/android-launcher/resource-linker/linked-v2'

def sha(b): return hashlib.sha256(b).hexdigest()
def quant(a):
    a = a.astype(np.int32)
    return np.stack((a[...,0]//8*255//31,a[...,1]//4*255//63,a[...,2]//8*255//31),-1)

def decode(b):
    if b[0] != 0xaa: return None
    w,h=struct.unpack_from('<HH',b,1)
    if b[11]==0x5a: a=np.frombuffer(zlib.decompress(b[12:]),np.uint8).reshape(h,w,4)
    elif b[11]==0x89: a=np.asarray(Image.open(BytesIO(b[12:])).convert('RGBA'))
    else: raise ValueError(b[:12].hex())
    return a

def search(frame, roi, rows):
    x0,y0,x1,y1=roi
    results=[]
    for row in rows:
        a=row['rgba']
        if a is None: continue
        h,w=a.shape[:2]
        if w>x1-x0 or h>y1-y0: continue
        yy,xx=np.where(a[...,3]==255)
        if len(xx)<15: continue
        # Spread sample points over opaque pixels, followed by full opaque mask.
        ii=np.linspace(0,len(xx)-1,min(24,len(xx)),dtype=int)
        sy,sx=yy[ii],xx[ii]
        gy,gx=np.mgrid[y0:y1-h+1,x0:x1-w+1]
        gy,gx=gy.ravel(),gx.ravel()
        colors=quant(a[yy,xx,:3][:,::-1])
        scores=np.abs(frame[gy[:,None]+sy,gx[:,None]+sx]-colors[ii]).mean((1,2))
        for index in np.argsort(scores)[:3]:
            y,x=int(gy[index]),int(gx[index])
            delta=np.abs(frame[y+yy,x+xx]-colors)
            results.append(dict(id=row['id'],x=x,y=y,width=w,height=h,
                opaque_pixels=len(xx),mae=float(delta.mean()),max_error=int(delta.max()),
                within8=int((delta.max(1)<=8).sum()),record_sha256=row['sha256']))
    return sorted(results,key=lambda r:r['mae'])[:30]

def main():
    rows=[]
    index=json.loads((PACK/'icon-bank.json').read_text())
    for row in index['records']:
        b=(ASSETS/'bank'/f"{row['id']}.icn").read_bytes()
        assert sha(b)==row['sha256']
        rows.append(dict(row,rgba=decode(b)))
    cases=[
      ('note','artifacts/native-offline-apps/apps-interactive/66-note-editor.ppm'),
      ('name','artifacts/native-offline-apps/apps-interactive/07-contact-name-editor.ppm'),
      ('alarm','artifacts/native-offline-editors/first/105-alarm-text-baseline.ppm'),
      ('write-new','artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm')]
    if '--context-only' in sys.argv: cases=cases[:3]
    report={'bank_count':len(rows),'decoded':sum(r['rgba'] is not None for r in rows),
            'bank_manifest_sha256':sha((PACK/'icon-bank.json').read_bytes()),'cases':[]}
    for name,path in cases:
        a=np.asarray(Image.open(ROOT/path).convert('RGB')).astype(np.int32)
        regions= [('context',[0,64,125,160]),('info',[120,70,195,110])] if name!='write-new' else [('popup',[10,80,65,230])]
        if '--context-only' in sys.argv: regions=regions[:1]
        for kind,roi in regions:
            found=search(a,roi,rows)
            report['cases'].append(dict(name=name,kind=kind,path=path,sha256=sha((ROOT/path).read_bytes()),roi=roi,best=found))
            print(name,kind,json.dumps(found[:5]),flush=True)
    OUT.mkdir(parents=True,exist_ok=True)
    (OUT/('context-search.json' if '--context-only' in sys.argv else 'search.json')).write_text(json.dumps(report,indent=2)+'\n')

if __name__=='__main__': main()
