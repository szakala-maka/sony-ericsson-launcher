"""Pinned original SMS T9-off/mode observations; never drives a guest/device."""
from search_bank import *
import tarfile
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
HERE=Path(__file__).resolve().parent
BASE='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/'
STEMS=['sms-off-entry','sms-off-first-letter','sms-case-one','sms-case-two','sms-case-three','sms-hash-held']

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def main():
    theme=ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm'
    inputs=[str(theme.relative_to(ROOT)),'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn',
        str((PACK/'icon-bank.json').relative_to(ROOT)),str((ASSETS/'linked/icons.tbl').relative_to(ROOT)),
        str((ASSETS/'linked/symbol-descriptors.json').relative_to(ROOT))]+[BASE+s+'.png' for s in STEMS]
    pins={p:sha((ROOT/p).read_bytes()) for p in inputs}
    if '--freeze' in sys.argv:
        with (HERE/'sms-mode-pins.json').open('x') as out: json.dump(pins,out,indent=2)
        print('Pinned SMS mode inputs');return
    assert pins==json.loads((HERE/'sms-mode-pins.json').read_text())
    firmware=load_firmware(ROOT/inputs[1])
    assert firmware.sha256=='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
    index=json.loads((PACK/'icon-bank.json').read_text())
    descriptors=json.loads((ASSETS/'linked/symbol-descriptors.json').read_text())['icons']
    table=(ASSETS/'linked/icons.tbl').read_bytes()
    assert table==firmware.read(descriptors['table_address'],len(table))
    pairs=list(struct.iter_unpack('<II',table))
    records={r['id']:r for r in index['records']}
    with tarfile.open(theme) as t:
        input1=np.asarray(Image.open(BytesIO(t.extractfile('Input1.png').read())).convert('RGBA'))
        navigation=np.asarray(Image.open(BytesIO(t.extractfile('navigation.png').read())).convert('RGB')).astype(np.int32)
    # Original unscaled SMS panel model established independently in study_sms.py.
    background=navigation.copy();alpha=input1[:262,...,3:4].astype(np.int32)
    background[28:290]=(input1[:262,...,:3].astype(np.int32)*alpha+background[28:290]*(255-alpha))//255
    panel=quant(background)
    result=[]
    for stem in STEMS:
        frame=np.asarray(Image.open(ROOT/(BASE+stem+'.png')).convert('RGB')).astype(np.int32)
        indicators=[]
        if stem!='sms-hash-held':
            for rid,x,y in [(60318,138,32),(60323,138,32),(60322,169,32)]:
                record=records[rid];raw=(ASSETS/'bank'/f'{rid}.icn').read_bytes()
                assert sha(raw)==record['sha256'] and firmware.read(record['address'],len(raw))==raw
                assert struct.unpack('<H',firmware.read(record['id_address'],2))[0]==rid
                original_offset=int.from_bytes(firmware.read(record['offset_address'],3),'little')
                assert index['data_address']+original_offset==record['address']
                rgba=decode(raw);opaque=rgba[...,3]==255
                delta=np.abs(quant(rgba[...,:3][...,::-1])[opaque]-frame[y:y+24,x:x+30][opaque])
                if delta.max()==0:
                    indicators.append(dict(id=rid,x=x,y=y,width=30,height=24,opaque_exact=int(opaque.sum()),
                      record_sha256=sha(raw),raw_rgba_sha256=sha(rgba.tobytes()),record_address=hex(record['address']),
                      bank_id_address=hex(record['id_address']),bank_offset_address=hex(record['offset_address']),
                      symbol_table_rows=[dict(hash=hex(h),id=rr,address=hex(descriptors['table_address']+8*j)) for j,(h,rr) in enumerate(pairs) if rr==rid]))
            # Clean broad body region excludes the short typed text/caret and
            # upper information fields. It includes bottom shape/alpha edges.
            yy,xx=np.indices((320,240));clean=(yy>=28)&(yy<290)&~((xx>=130)&(yy<60))&~((xx<50)&(yy>=60)&(yy<130))
            dd=np.abs(frame-panel)[clean]
            assert dd.max()<=9
            off=np.abs(frame[32:56,169:199]-panel[32:56,169:199])
            occupied=frame[60:130,8:50].max(-1)<100
            runs=[]
            for sy in np.where(occupied.any(1))[0]:
                if not runs or sy!=runs[-1][-1]+1:runs.append([int(sy)])
                else:runs[-1].append(int(sy))
            ink=[bbox(occupied[r[0]:r[-1]+1],8,60+r[0]) for r in runs]
            item=dict(frame=BASE+stem+'.png',indicators=indicators,body_ink_runs=ink,
              t9_rectangle_background_exact=int((off.max(-1)==0).sum()),t9_rectangle_pixels=720,
              panel_model=dict(source='Input1.png',x=0,y=28,width=240,height=266,clip_bottom=290,
                clean_pixels=int(clean.sum()),within9=int((dd.max(-1)<=9).sum()),mae=float(dd.mean()),max_error=int(dd.max())))
            if stem=='sms-off-entry':
                assert [i['id'] for i in indicators]==[60323] and off.max()==0
            elif stem=='sms-off-first-letter':
                assert [i['id'] for i in indicators]==[60318] and off.max()==0
            elif stem=='sms-case-three':
                # The transient Return/paragraph display covers part of the old
                # T9 rectangle atx184+, so only the unoccluded strip is clean.
                assert [i['id'] for i in indicators]==[60323]
                assert np.abs(frame[32:56,169:184]-panel[32:56,169:184]).max()==0
                item['t9_rectangle_occluded_by_upper_right_display']=True
                item['unoccluded_t9_rectangle_background_exact']=360
            result.append(item)
        else:
            # Pixel evidence of language popup is pinned, with semantic text
            # read visually. No physical input duration inferred from pixels.
            result.append(dict(frame=BASE+stem+'.png',observed_title='Writing language',
                observed_rows=['English','Turkish','Russian','Arabic','Ukrainian','Standard abc'],
                limitations='Input duration/action provenance is supplied by parent; image alone proves displayed popup only.'))
    report=dict(status='pass',pins=pins,frames=result,
      observations=['Lowercase a indicator60318 is an original record, not synthetic text.',
        'sms-off-first-letter visibly contains uppercase A while indicator is lowercase a.',
        'sms-case-three visibly contains A on first line and a separate next-line caret with Aa indicator.',
        'Correction: parent sms-two-lines capture after2,#,2 shows A a on one line; first short# is SPACE. Earlier case-three newline followed repeated# separator choices, not a universal hash-newline action.',
        'Parent physical-action record associates held # with Writing language. No timing is inferred from StringInputInfo languageTTL.',
        'No case-toggle rule, universal capitalization rule or predictive engine is inferred from these frames.'],
      unresolved=['Source symbolic names and upper-right Return/paragraph pictogram ID remain unrecovered.',
        'Text baselines/advances, multi-tap timing, newline semantics beyond the observed sequence and font raster remain unproved.'])
    (HERE/'sms-mode-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))
    if '--search-return' in sys.argv:
        rows=[]
        for r in index['records']:
            data=(ASSETS/'bank'/f"{r['id']}.icn").read_bytes()
            assert sha(data)==r['sha256']
            rows.append(dict(r,rgba=decode(data)))
        f=np.asarray(Image.open(ROOT/(BASE+'sms-case-three.png')).convert('RGB')).astype(np.int32)
        found=search(f,[180,28,234,60],rows)
        (OUT/'sms-mode-return-search.json').write_text(json.dumps(dict(frame=BASE+'sms-case-three.png',roi=[180,28,234,60],decoded=1900,
          unsupported=list(range(58689,58715)),best=found,scope='Eligible unscaled AA records; opaque masks with15+pixels; BGR then floorRGB565; three best sampled placements perID.',
          conclusion='No complete Return/paragraph asset identified. Exact62145 matches are only38pixels of a40x4 horizontal-bar asset on uniform display colors; not a match for the visible glyph pair. Other sparse opaque matches are likewise not sufficient.',
          needed_evidence='Firmware input-preview draw-call/resource/glyph arguments or its actual source-format decoder; no synthesized replacement.'),indent=2)+'\n')
        print('Return candidates',json.dumps(found[:5]))

if __name__=='__main__':main()
