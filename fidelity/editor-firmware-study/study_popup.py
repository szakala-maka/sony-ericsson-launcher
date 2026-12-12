"""Read-only bounded source placement search for original Write new popup."""
from search_bank import *
import tarfile
HERE=Path(__file__).resolve().parent
OLD='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/new-popup.png'
NEW='artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm'

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def main():
    theme=ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm'
    pins={str(theme.relative_to(ROOT)):sha(theme.read_bytes()),OLD:sha((ROOT/OLD).read_bytes()),NEW:sha((ROOT/NEW).read_bytes())}
    if '--freeze' in sys.argv:
        with (HERE/'popup-pins.json').open('x') as out: json.dump(pins,out,indent=2)
        print('Pinned popup inputs');return
    assert pins==json.loads((HERE/'popup-pins.json').read_text())
    members=['PopUp.png','PopUp+AF8-title.png','PopUp+AF8-HighLight.png']
    with tarfile.open(theme) as t:
        sources={s:np.asarray(Image.open(BytesIO(t.extractfile(s).read())).convert('RGBA')) for s in members}
        member_pins={s:sha(t.extractfile(s).read()) for s in members}
    results=[]
    for path in [OLD,NEW]:
        frame=np.asarray(Image.open(ROOT/path).convert('RGB')).astype(np.int32)
        matches=[]
        for name,a in sources.items():
            h,w=a.shape[:2];gy,gx=np.indices((h,w));colors=quant(a[...,:3]);opaque=a[...,3]==255
            options=[]
            if name=='PopUp.png': xr=range(8,19);yr=range(35,49)
            elif name=='PopUp+AF8-title.png': xr=range(10,20);yr=range(36,47)
            else: xr=range(14,32);yr=range(78,93)
            for y in yr:
                for x in xr:
                    xx,yy=gx+x,gy+y
                    if name=='PopUp.png':
                        clean=((xx<=17)|(xx>=219)|(yy>=230))&(yy>=82)
                    elif name=='PopUp+AF8-title.png':
                        clean=(yy<52)|(yy>=71)|(xx<70)|(xx>=171)
                    else:
                        clean=(xx>=193)&(xx<216)&(yy>=81)&(yy<=125)
                    mask=opaque&clean
                    delta=np.abs(frame[y:y+h,x:x+w]-colors)[mask]
                    options.append(dict(x=x,y=y,width=w,height=h,pixels=int(mask.sum()),
                      exact=int((delta.max(-1)==0).sum()),within8=int((delta.max(-1)<=8).sum()),mae=float(delta.mean()),max_error=int(delta.max())))
            options.sort(key=lambda r:r['mae'])
            if name=='PopUp.png':
                assert (options[0]['x'],options[0]['y'])==(13,41)
                assert options[0]['exact']==options[0]['pixels']==11090
            matches.append(dict(member=name,source_sha256=member_pins[name],opaque_box=bbox(opaque),
                positive_alpha_box=bbox(a[...,3]>0),best=options[:5]))
        # Exact theme-color text masks, isolated from each original icon.
        texts=[]
        for label,roi,color in [
          ('Write new',[30,45,210,79],[65,0,65]),
          ('Text message',[44,90,201,117],[213,210,213]),
          ('Picture msg',[44,120,213,151],[65,0,65]),
          ('Voice message',[44,151,216,182],[65,0,65]),
          ('Email',[44,182,214,214],[65,0,65])]:
            x0,y0,x1,y1=roi;crop=frame[y0:y1,x0:x1]
            # Raw ink footprint includes anti-aliasing; selected text uses deviation
            # from row background measured by clean right-hand vertical strip.
            mask=(crop.max(-1)<100) if label!='Text message' else (crop.min(-1)>140)
            texts.append(dict(label=label,roi=roi,ink_box=bbox(mask,x0,y0),
              exact_theme_color_pixels=int(np.all(crop==color,-1).sum())))
        # Compare actual client-sized source compositions, recording competing
        # hypotheses rather than equating a solid-color crop with a draw call.
        models=[]
        for name,x,y,w,h in [('PopUp+AF8-title.png',23,44,195,36),('PopUp+AF8-HighLight.png',27,86,176,33)]:
            source=sources[name]
            variants={'crop_top_left':source[:h,:w],
              'nearest_floor':source[np.arange(h)*source.shape[0]//h][:,np.arange(w)*source.shape[1]//w],
              'nearest_resize':np.asarray(Image.fromarray(source).resize((w,h),Image.Resampling.NEAREST)),
              'bilinear_resize':np.asarray(Image.fromarray(source).resize((w,h),Image.Resampling.BILINEAR))}
            # Remove only uniform middle columns/rows, preserving source corners.
            variants['remove_middle']=np.concatenate([source[:h//2],source[-(h-h//2):]],0)
            variants['remove_middle']=np.concatenate([variants['remove_middle'][:,:w//2],variants['remove_middle'][:,-(w-w//2):]],1)
            for kind,source in variants.items():
                # Popup body is independently matched at(13,41).
                body=sources['PopUp.png'][y-41:y-41+h,x-13:x-13+w,:3].astype(np.int32)
                alpha=source[...,3:4].astype(np.int32)
                blended=(source[...,:3].astype(np.int32)*alpha+body*(255-alpha))//255
                actual=frame[y:y+h,x:x+w]
                gy,gx=np.indices((h,w));xx,yy=gx+x,gy+y
                clean=((yy<52)|(yy>=71)|(xx<70)|(xx>=171)) if 'title' in name else ((xx>=193)&(xx<203))
                delta=np.abs(quant(blended)-actual)[clean]
                models.append(dict(member=name,model=kind,x=x,y=y,width=w,height=h,pixels=int(clean.sum()),
                  exact=int((delta.max(-1)==0).sum()),within9=int((delta.max(-1)<=9).sum()),mae=float(delta.mean()),max_error=int(delta.max())))
        floors=[m for m in models if m['model']=='nearest_floor']
        assert floors[0]['mae']<0.061 and floors[0]['max_error']<=25
        assert floors[1]['exact']==floors[1]['pixels']==330
        results.append(dict(path=path,matches=matches,texts=texts,client_composition_models=models))
    report=dict(status='pass',pins=pins,results=results,limitations=['Ink boxes are not baselines or font metrics.','Placement scores use opaque source pixels in clean strips only.','Best title transform retains31 mismatching edge pixels in5101 clean pixels; not exact recovered composition.','Full popup alpha edges and background dimming remain unverified.'])
    (HERE/'popup-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))

if __name__=='__main__':main()
