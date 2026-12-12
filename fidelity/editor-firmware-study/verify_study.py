"""Bounded source/frame replay. No firmware execution, QEMU, device or build.

Run with bundled Pillow/NumPy Python. --freeze explicitly creates first pins;
normal replay refuses changed inputs and writes only this study's verification.
"""
from search_bank import *
import importlib.util, tarfile
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware

HERE=Path(__file__).resolve().parent
APP='artifacts/native-offline-apps/apps-interactive/'
ALARM='artifacts/native-offline-editors/first/105-alarm-text-baseline.ppm'
POPUP='artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm'
ASSET='android-launcher/native-shell/src/main/assets/sony/'
SOURCES=[
 'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn',
 'k770/firmware.py',
 'android-launcher/fidelity/resource-linker/icon_bank.py',
 'artifacts/android-launcher/resource-linker/linked-v2/icon-bank.json',
 ASSET+'bank/provenance.json',ASSET+'linked/icons.tbl',ASSET+'linked/symbol-descriptors.json',
 ASSET+'custom/Theme_Sony Ericsson_6024.1.thm',ASSET+'fs/tpa/system/layout/layout.xml',
 APP+'66-note-editor.ppm',APP+'66-note-editor.json',
 APP+'07-contact-name-editor.ppm',APP+'07-contact-name-editor.json',ALARM,POPUP]

def checked(relative):
    p=(ROOT/relative).resolve(strict=True)
    assert p.is_relative_to(ROOT.resolve()),relative
    return p

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def main():
    if '--freeze' in sys.argv:
        assert not (HERE/'input-pins.json').exists(),'Refuse silent repin'
        with (HERE/'input-pins.json').open('x') as out:
            json.dump({p:sha(checked(p).read_bytes()) for p in SOURCES},out,indent=2)
        print('Created explicit first input pins; run again to verify.')
        return
    pins=json.loads((HERE/'input-pins.json').read_text())
    assert set(pins)==set(SOURCES)
    for path,expected in pins.items(): assert sha(checked(path).read_bytes())==expected,path
    assert pins[SOURCES[0]]=='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
    main=load_firmware(checked(SOURCES[0]))
    spec=importlib.util.spec_from_file_location('original_bank_reader',checked(SOURCES[2]))
    bank_reader=importlib.util.module_from_spec(spec);spec.loader.exec_module(bank_reader)
    header,original=bank_reader.read_bank(main)
    assert header['sha256']=='da4cd962257b089bce09a283c718ab1623ad5c39a3c02502907f27874b822c82'
    original_by_id={r['id']:r for r in original}
    recovered=json.loads(checked(SOURCES[3]).read_text())
    assert len(original)==recovered['count']==1926
    bundled=json.loads(checked(SOURCES[4]).read_text())['records']
    assert [r['id'] for r in original]==[r['id'] for r in bundled]
    for source,manifest,record in zip(original,bundled,recovered['records']):
        for field in ('id','bytes','address','sha256'):
            assert source[field]==manifest[field]==record[field]
        assert checked(ASSET+f"bank/{source['id']}.icn").read_bytes()==source['record']
    table=checked(ASSET+'linked/icons.tbl').read_bytes()
    descriptors=json.loads(checked(ASSET+'linked/symbol-descriptors.json').read_text())['icons']
    assert table==main.read(descriptors['table_address'],descriptors['count']*8)
    pairs=list(struct.iter_unpack('<II',table))
    assert [list(p) for p in pairs]==descriptors['pairs']
    with tarfile.open(checked(ASSET+'custom/Theme_Sony Ericsson_6024.1.thm')) as theme:
        nav=np.asarray(Image.open(BytesIO(theme.extractfile('navigation.png').read())).convert('RGBA'))
        small=np.asarray(Image.open(BytesIO(theme.extractfile('Input2.png').read())).convert('RGBA'))
    base=nav[...,:3].astype(np.int32)
    aa=small[...,3:4].astype(np.int32)
    base[64:290]=(small[...,:3].astype(np.int32)*aa+base[64:290]*(255-aa))//255
    placements=[
      (APP+'66-note-editor.ppm',60206,10,80,'Note context'),
      (APP+'07-contact-name-editor.ppm',60214,10,80,'Contact-name context'),
      (ALARM,60180,10,80,'Alarm context'),
      (APP+'66-note-editor.ppm',60323,128,76,'Aa'),
      (APP+'07-contact-name-editor.ppm',60323,128,76,'Aa'),
      (ALARM,60323,128,76,'Aa'),
      (APP+'66-note-editor.ppm',60322,159,76,'T9-like'),
      (APP+'07-contact-name-editor.ppm',60322,159,76,'T9-like'),
      (POPUP,60504,18,90,'Text-message candidate, exact byte alias60836'),
      (POPUP,60836,18,90,'Text-message candidate, exact byte alias60504'),
      (POPUP,60776,18,121,'Picture candidate A'),
      (POPUP,60748,18,122,'Picture candidate B, shifted equivalent'),
      (POPUP,60847,18,152,'Voice-message'),
      (POPUP,60749,18,183,'Email')]
    results=[]
    for path,rid,x,y,label in placements:
        record=original_by_id[rid];rgba=decode(record['record']).copy()
        h,w=rgba.shape[:2];opaque=rgba[...,3]==255
        image=np.asarray(Image.open(checked(path)).convert('RGB')).astype(np.int32)
        actual=image[y:y+h,x:x+w]
        expected=quant(rgba[...,:3][...,::-1])
        delta=np.abs(expected[opaque]-actual[opaque])
        assert delta.max()==0,(rid,path)
        raw=rgba.tobytes()
        image_info=next(r for r in recovered['records'] if r['id']==rid)['image']
        assert sha(raw)==image_info['raw_rgba_sha256']
        yy,xx=np.where(opaque)
        row=dict(label=label,frame=path,id=rid,x=x,y=y,width=w,height=h,
          wrapper_offsets=list(struct.unpack_from('<bb',record['record'],5)),
          alpha_positive_bbox=bbox(rgba[...,3]>0,x,y),opaque_bbox=bbox(opaque,x,y),
          opaque_pixels=int(opaque.sum()),opaque_exact=int((delta.max(-1)==0).sum()),
          raw_rgba_sha256=sha(raw),record_sha256=record['sha256'],
          record_address=hex(record['address']),id_table_address=hex(record['id_address']),
          offset_table_address=hex(record['offset_address']),
          symbol_table_rows=[dict(hash=hex(hh),id=i,address=hex(descriptors['table_address']+j*8))
            for j,(hh,i) in enumerate(pairs) if i==rid],
          byte_alias_ids=[r['id'] for r in original if r['address']==record['address']],
          opaque_no_swap_max_error=int(np.abs(quant(rgba[...,:3])[opaque]-actual[opaque]).max()))
        if path!=POPUP:
            a=rgba[...,3:4].astype(np.int32)
            blended=(rgba[...,:3][...,::-1].astype(np.int32)*a+base[y:y+h,x:x+w]*(255-a))//255
            dd=np.abs(quant(blended)-actual)
            visible=rgba[...,3]>0
            # Measured compatibility limit, not a recovered alpha renderer.
            assert dd[visible].max()<=9
            row['conventional_alpha_model']=dict(positive_pixels=int(visible.sum()),
              mae=float(dd[visible].mean()),max_error=int(dd[visible].max()),
              within8=int((dd.max(-1)[visible]<=8).sum()))
        results.append(row)
    # These Picture candidates have exactly the same visible RGBA after translation.
    a=decode(original_by_id[60748]['record']).copy();b=decode(original_by_id[60776]['record']).copy()
    a[a[...,3]==0]=0;b[b[...,3]==0]=0
    assert np.array_equal(a[:-1],b[1:]) and not a[-1].any() and not b[0].any()
    assert original_by_id[60504]['record']==original_by_id[60836]['record']
    alarm=np.asarray(Image.open(checked(ALARM)).convert('RGB')).astype(np.int32)
    # Full 30x24 absent-T9 rectangle agrees with independently sourced small background.
    no_t9=np.abs(alarm[76:100,159:189]-quant(base[76:100,159:189]))
    assert no_t9.max()==0
    for stem in ('66-note-editor','07-contact-name-editor'):
        metadata=json.loads(checked(APP+stem+'.json').read_text())
        assert metadata['sha256']==pins[APP+stem+'.ppm']
    report=dict(status='pass',scope='source records and bounded original-frame pixel comparisons',
      pinned_inputs=pins,original_bank=header,bundled_records_verified=len(original),
      decoded_search_scope=1900,unsupported_ids=list(range(58689,58715)),
      placements=results,picture_candidates_visually_identical_after_translation=True,
      text_candidates_identical_record_bytes=True,alarm_t9_absent_exact_background_pixels=720,
      source_symbol_names_recovered=False,
      limits=['No whole-screen fidelity claim, Android renderer check or live guest action.',
        'Opaque comparisons are exact. Conventional 8-bit alpha model differs up to9 levels on context edges.',
        'Original runtime call/ID trace needed to distinguish popup aliases and translated equivalents.',
        'Only observed Note/contact-name/alarm profiles; general visibility predicates remain unknown.',
        'FontE_25R declaration does not prove font pixel metrics.'])
    (HERE/'verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(dict(status='pass',pinned_inputs=len(pins),bundled_records_verified=len(original),
      placements=len(results),opaque_exact=sum(r['opaque_exact'] for r in results),
      output=str(HERE/'verification.json')),indent=2))

if __name__=='__main__': main()
