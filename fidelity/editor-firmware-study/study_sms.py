"""Bounded study of the preserved original settled SMS body frame."""
from search_bank import *
import tarfile
HERE=Path(__file__).resolve().parent
FRAME='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/sms-continue.png'

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def main():
    theme=ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm'
    pins={str(theme.relative_to(ROOT)):sha(theme.read_bytes()),FRAME:sha((ROOT/FRAME).read_bytes())}
    for rid in (60322,60323):
        path=ASSETS/'bank'/f'{rid}.icn';pins[str(path.relative_to(ROOT))]=sha(path.read_bytes())
    if '--freeze' in sys.argv:
        with (HERE/'sms-pins.json').open('x') as out: json.dump(pins,out,indent=2)
        print('Pinned SMS inputs');return
    assert pins==json.loads((HERE/'sms-pins.json').read_text())
    frame=np.asarray(Image.open(ROOT/FRAME).convert('RGB')).astype(np.int32)
    rows=[dict(id=rid,sha256=sha((ASSETS/'bank'/f'{rid}.icn').read_bytes()),rgba=decode((ASSETS/'bank'/f'{rid}.icn').read_bytes())) for rid in (60322,60323)]
    icons=search(frame,[120,24,220,65],rows)
    icons=[r for r in icons if r['max_error']==0]
    assert [(r['id'],r['x'],r['y']) for r in icons]==[(60322,169,32),(60323,138,32)]
    with tarfile.open(theme) as t:
        images={s:Image.open(BytesIO(t.extractfile(s).read())).convert('RGBA') for s in ('Input1.png','Input2.png')}
        navigation=np.asarray(Image.open(BytesIO(t.extractfile('navigation.png').read())).convert('RGB')).astype(np.int32)
    candidates=[]
    for name,img in images.items():
        for height in sorted({img.height,226,262,266}):
            a=np.asarray(img.resize((240,height),Image.Resampling.NEAREST))
            gy,gx=np.indices(a.shape[:2]);yy,xx=np.where((a[...,3]==255)&(gx>=200)&(gx<220))
            for y in range(0,65):
                keep=yy+y<290;sy,sx=yy[keep],xx[keep]
                delta=np.abs(frame[y+sy,sx]-quant(a[sy,sx,:3]))
                candidates.append(dict(member=name,height=height,x=0,y=y,pixels=len(sx),
                  exact=int((delta.max(-1)==0).sum()),within8=int((delta.max(-1)<=8).sum()),mae=float(delta.mean()),max_error=int(delta.max())))
    candidates.sort(key=lambda r:r['mae']);best=candidates[0]
    full=[]
    for name,img in images.items():
        raw=np.asarray(img)
        for height in sorted({img.height,226,262,266}):
            for mode in ('nearest_center','nearest_floor'):
                a=np.asarray(img.resize((240,height),Image.Resampling.NEAREST)) if mode=='nearest_center' else raw[np.arange(height)*raw.shape[0]//height]
                gy,gx=np.indices(a.shape[:2]);colors=quant(a[...,:3])
                for y in range(24,35):
                    yy=gy+y
                    clean=(a[...,3]==255)&(yy<290)&~((gx>=130)&(gx<205)&(yy<60))&~((gx>=8)&(gx<15)&(yy>=65)&(yy<90))
                    sy,sx=np.where(clean);delta=np.abs(frame[y+sy,sx]-colors[sy,sx])
                    composite=navigation.copy();n=min(height,290-y);alpha=a[:n,...,3:4].astype(np.int32)
                    composite[y:y+n]=(a[:n,...,:3].astype(np.int32)*alpha+composite[y:y+n]*(255-alpha))//255
                    yy0,xx0=np.indices((320,240));whole=(yy0>=28)&(yy0<290)&~((xx0>=130)&(xx0<205)&(yy0<60))&~((xx0>=8)&(xx0<15)&(yy0>=65)&(yy0<90))
                    dd=np.abs(quant(composite)-frame)[whole]
                    full.append(dict(member=name,height=height,x=0,y=y,sampling=mode,pixels=len(sx),exact=int((delta.max(-1)==0).sum()),mae=float(delta.mean()),max_error=int(delta.max()),
                      full_composite_mae=float(dd.mean()),full_composite_max_error=int(dd.max()),full_composite_within9=int((dd.max(-1)<=9).sum()),full_composite_pixels=int(whole.sum())))
    full.sort(key=lambda r:r['full_composite_mae'])
    assert (full[0]['member'],full[0]['height'],full[0]['y'])==('Input1.png',266,28)
    assert full[0]['full_composite_max_error']<=9 and full[0]['exact']==58668
    # Empty editor: dark ink in body ROI is isolated from icon row and counter.
    caret=bbox(frame[60:100,8:30].max(-1)<100,8,60)
    assert caret==[11,68,12,85]
    report=dict(status='pass',pins=pins,frame=FRAME,icons=icons,input_candidates=candidates[:8],full_opaque_input_candidates=full[:8],
      caret_ink_box=caret,softkeys_observed=['Continue','More'],
      limits=['Empty settled frame only; caret blink/scroll/wrap and text metrics unproved.',
        'Dark ink box is an observed mark, not a literal vertical-bar glyph or text baseline.'])
    (HERE/'sms-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))

if __name__=='__main__':main()
