"""Pinned original phone/review assets, SMS ink/caret, and actual Morelist.

No device or firmware execution; writes only verification JSON in this study.
"""
from search_bank import *
import tarfile, xml.etree.ElementTree as ET
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
HERE=Path(__file__).resolve().parent
BASE='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/'
STEMS=['phone-number-editor','smsc-editor','recipient-review-settled','after-number-ok',
       'sms-off-entry','sms-off-first-letter','sms-case-three','sms-more-again']

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def dark_runs(frame,roi):
    x0,y0,x1,y1=roi;mask=frame[y0:y1,x0:x1].max(-1)<100
    rows=[]
    for y in np.where(mask.any(1))[0]:
        if not rows or y!=rows[-1][-1]+1:rows.append([int(y)])
        else:rows[-1].append(int(y))
    return [bbox(mask[r[0]:r[-1]+1],x0,y0+r[0]) for r in rows]

def main():
    theme=ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm'
    layout=ASSETS/'fs/tpa/system/layout/layout.xml'
    inputs=[str(theme.relative_to(ROOT)),str(layout.relative_to(ROOT)),
      'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn',str((PACK/'icon-bank.json').relative_to(ROOT)),
      str((ASSETS/'linked/icons.tbl').relative_to(ROOT)),str((ASSETS/'linked/symbol-descriptors.json').relative_to(ROOT))]+[BASE+s+'.png' for s in STEMS]
    pins={p:sha((ROOT/p).read_bytes()) for p in inputs}
    if '--freeze' in sys.argv:
        with (HERE/'phone-more-metrics-pins.json').open('x') as out:json.dump(pins,out,indent=2)
        print('Pinned phone/More/metrics inputs');return
    assert pins==json.loads((HERE/'phone-more-metrics-pins.json').read_text())
    firmware=load_firmware(ROOT/inputs[2])
    assert firmware.sha256=='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
    index=json.loads((PACK/'icon-bank.json').read_text());records={r['id']:r for r in index['records']}
    desc=json.loads((ASSETS/'linked/symbol-descriptors.json').read_text())['icons']
    table=(ASSETS/'linked/icons.tbl').read_bytes();assert table==firmware.read(desc['table_address'],len(table))
    pairs=list(struct.iter_unpack('<II',table))
    frames={s:np.asarray(Image.open(ROOT/(BASE+s+'.png')).convert('RGB')).astype(np.int32) for s in STEMS}
    with tarfile.open(theme) as t:
        xml=t.extractfile('Theme.xml').read();props={e.tag:e.attrib for e in ET.fromstring(xml)}
        images={s:np.asarray(Image.open(BytesIO(t.extractfile(s).read())).convert('RGBA'))
          for s in ['navigation.png','Input2.png','PopUp+AF8-HighLight.png']}
    assert 'Morelist_image' not in props
    assert props['Morelist']['Color']=='0xd3cdd8' and props['Morelist_frame']['Color']=='0x000000'
    assert props['Morelist_highlight_image']['Source']=='PopUp+AF8-HighLight.png'
    manager=ET.parse(layout).find("./object[@name='BackgroundManager']/attributes")
    attrs=[int(a.get('value')) for a in manager.findall('attr')]
    assert attrs[54:58]==[212,193,203,33]
    layout_font=ET.parse(layout).find("./object[@name='StringInput']/settings/sett[@name='FontType']").get('value')
    assert layout_font=='FontE_25R'
    placements=[]
    for stem,rid,x,y in [('phone-number-editor',60185,10,80),('smsc-editor',60185,10,80),
                        ('phone-number-editor',60314,128,76),('smsc-editor',60314,128,76),
                        ('recipient-review-settled',60816,10,80)]:
        rec=records[rid];raw=(ASSETS/'bank'/f'{rid}.icn').read_bytes()
        assert sha(raw)==rec['sha256'] and firmware.read(rec['address'],len(raw))==raw
        assert struct.unpack('<H',firmware.read(rec['id_address'],2))[0]==rid
        assert index['data_address']+int.from_bytes(firmware.read(rec['offset_address'],3),'little')==rec['address']
        a=decode(raw);h,w=a.shape[:2];opaque=a[...,3]==255
        delta=np.abs(quant(a[...,:3][...,::-1])[opaque]-frames[stem][y:y+h,x:x+w][opaque])
        assert delta.max()==0
        placements.append(dict(frame=BASE+stem+'.png',id=rid,x=x,y=y,width=w,height=h,
          wrapper_offsets=list(struct.unpack_from('<bb',raw,5)),opaque_exact=int(opaque.sum()),
          positive_alpha_bbox=bbox(a[...,3]>0,x,y),record_sha256=sha(raw),raw_rgba_sha256=sha(a.tobytes()),
          record_address=hex(rec['address']),bank_id_address=hex(rec['id_address']),bank_offset_address=hex(rec['offset_address']),
          symbol_table_rows=[dict(hash=hex(hh),id=rr,address=hex(desc['table_address']+8*j)) for j,(hh,rr) in enumerate(pairs) if rr==rid]))
    panel=images['navigation.png'][...,:3].astype(np.int32).copy();a=images['Input2.png'];alpha=a[...,3:4].astype(np.int32)
    panel[64:290]=(a[...,:3].astype(np.int32)*alpha+panel[64:290]*(255-alpha))//255
    yy,xx=np.indices((320,240));clean=(yy>=64)&(yy<290)&~((xx<125)&(yy<160))&~((xx>=120)&(xx<195)&(yy<105))&~((xx>=18)&(xx<220)&(yy>=155)&(yy<230))
    editor=[]
    for stem in ['phone-number-editor','smsc-editor','recipient-review-settled']:
        f=frames[stem];dd=np.abs(quant(panel)-f)[clean]
        bad=(np.abs(quant(panel)-f).max(-1)>9)&clean
        # Retain this edge discrepancy rather than declaring exact composition.
        assert dd.max()<=17
        editor.append(dict(frame=BASE+stem+'.png',panel_source='Input2.png',x=0,y=64,width=240,height=226,
          panel_clean_pixels=int(clean.sum()),panel_within9=int((dd.max(-1)<=9).sum()),panel_mae=float(dd.mean()),panel_max_error=int(dd.max()),panel_above9_box=bbox(bad),
          title_ink_box=bbox(f[28:64].max(-1)<100,0,28),body_ink_runs=dark_runs(f,[18,160,220,230])))
    sms=[]
    for stem in ['sms-off-entry','sms-off-first-letter','sms-case-three']:
        sms.append(dict(frame=BASE+stem+'.png',body_ink_runs=dark_runs(frames[stem],[8,60,50,135])))
    assert sms[0]['body_ink_runs']==[[11,68,12,85]]
    assert sms[1]['body_ink_runs']==[[12,75,27,92]]
    assert sms[2]['body_ink_runs']==[[12,75,27,92],[11,100,12,117]]
    assert np.array_equal(frames['sms-off-first-letter'][75:92,12:27],frames['sms-case-three'][75:92,12:27])
    f=frames['sms-more-again'];color=quant(np.array([211,205,216]))
    assert color.tolist()==[213,206,222]
    probe=f[96:288,225:229];assert np.all(probe==color)
    probe2=f[96:288,29:32];assert np.all(probe2==color)
    assert not f[95,28:240].any() and not f[288,28:240].any()
    assert not f[95:289,28].any() and not f[95:289,238:240].any()
    source=images['PopUp+AF8-HighLight.png'];h,w=33,176
    floor=source[np.arange(h)*source.shape[0]//h][:,np.arange(w)*source.shape[1]//w]
    # x180..216 is clear of selected row's text in this capture.
    dd=np.abs(quant(floor[:,139:176,:3])-f[101:134,180:217]);assert dd.max()==0
    more=dict(frame=BASE+'sms-more-again.png',theme_properties={k:v for k,v in props.items() if k.startswith('Morelist')},
      morelist_image_property_present=False,layout_morelist_dimensions=attrs[54:56],layout_highlight_dimensions=attrs[56:58],
      measured_visible_outer_box=[28,95,240,289],frame_color=[0,0,0],body_color=color.tolist(),
      clean_body_probe_boxes=[[225,96,229,288],[29,96,32,288]],exact_body_probe_pixels=int(probe.shape[0]*probe.shape[1]+probe2.shape[0]*probe2.shape[1]),
      highlight=dict(source='PopUp+AF8-HighLight.png',source_size=[203,38],box=[41,101,217,134],
        compatible_transform='nearest floor source sampling to176x33; top-left crop also matches this uniform strip',
        clean_probe=[180,101,217,134],exact_probe_pixels=37*33),
      geometry_limit='Black bottom stroke at288 is included in visible outer height194; declaration193 alone does not establish stroke ownership or client extents.')
    report=dict(status='pass',pins=pins,placements=placements,small_editors=editor,sms_metrics=sms,
      sms_caret_pitch_observed=32,first_A_ink_top_minus_blank_caret_top=7,first_A_raster_unchanged_after_newline=True,
      string_input_font_declaration=layout_font,morelist=more,
      parent_reported_original_send_attempt=dict(frame=BASE+'after-number-ok.png',
        reported_message='Message will be sent when flight mode is off',
        scope='Parent reports queued LSK reached Send in original Flight-only guest/local outbox. This research study performed no input; do not describe the overall parent run as zero Send attempts.'),
      limitations=['Dark ink uses maxRGB<100, boxes exclusive right/bottom, not baselines/em/advances.',
        'Small-panel conventional alpha model has2 clean pixels above9 levels (max16), atLCD(8,282) and(231,282); exact edge composition remains unresolved.',
        'There is no typed second-line glyph in the supplied sms-case-three frame; second-line A placement remains unobserved.',
        '32px is measured caret displacement for this SMS sequence, not a universal editor row pitch.',
        'Morelist background is source theme color with black frame; no background bitmap binding exists. Other Morelist styles/selection/scrollbar rendering remain open.'])
    (HERE/'phone-more-metrics-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))

if __name__=='__main__':main()
