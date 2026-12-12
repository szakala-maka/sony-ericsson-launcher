"""Bounded comparison of synthetic native exports to preserved original firmware screens.

Run with the installed Pillow/NumPy runtime, from the research project root.
Writes only artifacts/android-launcher/fidelity-improvements-04/comparison.json.
Regions are explicit; no score is treated as complete screen fidelity.
"""
from pathlib import Path
import hashlib,json
import numpy as np
from PIL import Image

ROOT=Path(__file__).resolve().parents[2]
OUT=ROOT/'artifacts/android-launcher/fidelity-improvements-04'
REF=ROOT/'artifacts/native-offline-exhaustive/settings-finish-ui-reference-05'

def read(path):
    raw=path.read_bytes()
    return np.asarray(Image.open(path).convert('RGB')).astype(np.int16),hashlib.sha256(raw).hexdigest()

def compare(name,original,regions):
    a,ha=read(OUT/(name+'.png'));b,hb=read(original)
    assert a.shape==b.shape==(320,240,3)
    values=[]
    for label,(x0,y0,x1,y1) in regions:
        delta=np.abs(a[y0:y1,x0:x1]-b[y0:y1,x0:x1]);maximum=delta.max(2)
        values.append(dict(region=label,box=[x0,y0,x1,y1],pixels=maximum.size,
          exact=int((maximum==0).sum()),within8=int((maximum<=8).sum()),
          mean_absolute_channel_error=float(delta.mean()),maximum_channel_error=int(maximum.max())))
    return dict(native=name+'.png',native_sha256=ha,original=original.relative_to(ROOT).as_posix(),original_sha256=hb,regions=values)

def main():
    rows=[compare('blankSMS',REF/'sms-off-entry.png',[
       ('body excluding top status and softkeys',(0,28,240,290)),
       ('Aa indicator',(138,32,168,56)),('blank caret',(11,68,12,85)),
       ('panel clean right strip',(205,62,220,280))]),
      compare('bodyA',REF/'sms-off-first-letter.png',[
       ('body',(0,28,240,290)),('first A ink and native caret',(9,65,33,96)),
       ('original A ink rectangle',(12,75,27,92)),('lower-a indicator',(138,32,168,56))]),
      compare('chooser',REF/'new-popup.png',[
       ('popup',(13,41,227,275)),('clean body strip',(205,205,220,260)),
       ('title',(23,44,218,80)),('text icon',(18,90,43,115)),
       ('picture icon',(18,121,43,146)),('voice icon',(18,152,43,177)),('email icon',(18,183,43,208))]),
      compare('smallnote',ROOT/'artifacts/native-offline-apps/apps-interactive/66-note-editor.ppm',[
       ('small input',(0,64,240,290)),('context',(10,80,120,160)),
       ('Aa indicator',(128,76,158,100)),('caret',(21,158,22,175))]),
      compare('contact-name',ROOT/'artifacts/native-offline-apps/apps-interactive/07-contact-name-editor.ppm',[
       ('small input',(0,64,240,290)),('context',(10,80,120,160)),
       ('Name field and caret',(20,160,119,208))]),
      compare('symbolPalette',REF/'sms-symbol-palette.png',[
       ('palette',(13,44,228,272)),('clean fill',(205,244,215,267))])]
    # Actual original glyph box vs Android glyph, excluding the native caret.
    native,_=read(OUT/'bodyA.png');original,_=read(REF/'sms-off-first-letter.png')
    def ink(frame,box):
        x0,y0,x1,y1=box;ys,xs=np.where(frame[y0:y1,x0:x1].max(2)<100)
        return [int(xs.min()+x0),int(ys.min()+y0),int(xs.max()+x0+1),int(ys.max()+y0+1)] if xs.size else None
    result=dict(kind='bounded native versus original firmware screen comparison',
      qualification='Different actual Android status/time and synthetic text are excluded where stated. Exact asset probes and screen scores do not prove complete fidelity.',
      comparisons=rows,first_A_dark_bounds=dict(original=ink(original,(11,73,28,96)),native=ink(native,(11,73,28,96))))
    probe,_=read(OUT/'fontProbe.png');ref=original[68:99,8:35];candidates=[]
    for size,baseline in zip(range(22,27),(70,110,150,190,230)):
        patch=probe[baseline-25:baseline+6,8:35]
        for dx in range(-2,3):
            for dy in range(-2,3):
                # Pad with the constant input body, without wrapping pixels at the edges.
                shifted=np.empty_like(patch);shifted[:]=probe[baseline+5,35]
                x0=max(0,dx);x1=min(27,27+dx);y0=max(0,dy);y1=min(31,31+dy)
                shifted[y0:y1,x0:x1]=patch[y0-dy:y1-dy,x0-dx:x1-dx]
                diff=np.abs(shifted-ref);candidates.append(dict(size=size,x=11+dx,baseline=93+dy,exact=int((diff.max(2)==0).sum()),pixels=837,mae=float(diff.mean()),maximum=int(diff.max())))
    result['isolated_first_A_font_candidates']=sorted(candidates,key=lambda x:(x['mae'],-x['exact']))[:10]
    (OUT/'comparison.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(result,indent=2))

if __name__=='__main__':main()
