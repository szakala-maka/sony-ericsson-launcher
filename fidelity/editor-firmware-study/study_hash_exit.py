"""Original separator descriptor data, hash counterexample and exit dialog."""
from search_bank import *
import tarfile
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
HERE=Path(__file__).resolve().parent
BASE='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/'

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def main():
    theme=ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm'
    paths=['K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn',str(theme.relative_to(ROOT)),BASE+'sms-two-lines.png',BASE+'sms-exit-choices.png']
    pins={p:sha((ROOT/p).read_bytes()) for p in paths}
    fourth_paths=[BASE+s+'.png' for s in ['hash-fourth-choice','sms-case-one','sms-case-two','sms-case-three']]
    if '--freeze-fourth' in sys.argv:
        with (HERE/'hash-fourth-pins.json').open('x') as out:
            json.dump({p:sha((ROOT/p).read_bytes()) for p in fourth_paths},out,indent=2)
        print('Pinned fourth-choice comparison independently');return
    if '--freeze' in sys.argv:
        with (HERE/'hash-exit-pins.json').open('x') as out:json.dump(pins,out,indent=2)
        print('Pinned separator/exit inputs');return
    assert pins==json.loads((HERE/'hash-exit-pins.json').read_text())
    fourth_pins=json.loads((HERE/'hash-fourth-pins.json').read_text())
    assert set(fourth_pins)==set(fourth_paths)
    for path,expected in fourth_pins.items():assert sha((ROOT/path).read_bytes())==expected
    preview=[np.asarray(Image.open(ROOT/p).convert('RGB'))[32:56,184:230] for p in fourth_paths]
    assert np.array_equal(preview[0],preview[1])
    assert not np.array_equal(preview[0],preview[2]) and not np.array_equal(preview[0],preview[3])
    firmware=load_firmware(ROOT/paths[0]);assert firmware.sha256=='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
    groups=[]
    for address,expected in [(0x45cd57a0,[0x20,0xa,0x2029,0x23,0x2a]),(0x45cd57c0,[0x20,0xa,0x2029])]:
        raw=firmware.read(address,32);words=struct.unpack('<8I',raw)
        enum,chars,count_address,secondary,*rest=words
        counts=list(firmware.read(count_address,12));offset=sum(counts[:10]);group_address=chars+2*offset
        data=firmware.read(group_address,counts[10]*2);units=list(struct.unpack('<'+'H'*counts[10],data))
        assert units==expected
        groups.append(dict(descriptor_address=hex(address),descriptor_sha256=sha(raw),descriptor_words=[hex(v) for v in words],
          descriptor_enum=enum,characters_address=hex(chars),counts_address=hex(count_address),counts=counts,
          counts_sha256=sha(bytes(counts)),group_index=10,prefix_sum_characters=offset,group_address=hex(group_address),
          group_sha256=sha(data),group_hex=data.hex(),code_units=units,codepoints=[f'U+{u:04X}' for u in units],
          language_mapping_verified=False,connected_physical_key_callback_verified=False))
    assert groups[0]['group_address']=='0x45cd60c2' and groups[1]['group_address']=='0x45cd69e0'
    two=np.asarray(Image.open(ROOT/paths[2]).convert('RGB')).astype(np.int32)
    # Exact first A from the older pinned first-letter frame; second a and the
    # intervening clean gap are retained as independent visual observations.
    aa=bbox(two[65:100,8:70].max(-1)<100,8,65)
    exit_frame=np.asarray(Image.open(ROOT/paths[3]).convert('RGB')).astype(np.int32)
    with tarfile.open(theme) as t:
        source=np.asarray(Image.open(BytesIO(t.extractfile('PopUp.png').read())).convert('RGBA'))
        high=np.asarray(Image.open(BytesIO(t.extractfile('PopUp+AF8-HighLight.png').read())).convert('RGBA'))
    h,w=source.shape[:2];yy,xx=np.indices((h,w));gx,gy=xx+13,yy+41
    clean=((gx<=17)|(gx>=219)|(gy>=270))&(gy>=82)&(source[...,3]==255)
    dd=np.abs(quant(source[...,:3])-exit_frame[41:275,13:227])[clean];assert dd.max()==0
    # The upper content band retains body image pixels; a full title-image
    # overlay would replace these source colors.
    titleband=(gy>=45)&(gy<65)&(gx>=20)&(gx<220)&(source[...,3]==255)
    delta=np.abs(quant(source[...,:3])-exit_frame[41:275,13:227])[titleband];assert delta.max()==0
    scaled=high[np.arange(33)*38//33][:,np.arange(176)*203//176]
    hd=np.abs(quant(scaled[:,153:176,:3])-exit_frame[176:209,180:203]);assert hd.max()==0
    titlemask=exit_frame[60:125,20:220].max(-1)<100
    rows=[]
    for y in np.where(titlemask.any(1))[0]:
        if not rows or y!=rows[-1][-1]+1:rows.append([int(y)])
        else:rows[-1].append(int(y))
    titleink=[bbox(titlemask[r[0]:r[-1]+1],20,60+r[0]) for r in rows]
    choices=[]
    for text,roi,selected in [('Save message',[18,178,205,209],True),("Don't save",[18,209,211,240],False),('Continue writing',[18,240,214,270],False)]:
        x0,y0,x1,y1=roi;part=exit_frame[y0:y1,x0:x1]
        # Restrict selected light text to y183..205, inside the dark source
        # highlight except its leftmost visible text bearing.
        if selected:
            part=exit_frame[178:209,18:201]
            expected=quant(source[178-41:209-41,18-13:201-13,:3]).copy()
            expected[:,27-18:]=quant(scaled[2:33,:201-27,:3])
            mask=(part.min(-1)>120)&(np.abs(part-expected).max(-1)>8)
            box=bbox(mask,18,178)
        else:box=bbox(part.max(-1)<100,x0,y0)
        choices.append(dict(text=text,ink_box=box))
    report=dict(status='pass',pins=pins,fourth_choice_pins=fourth_pins,source_separator_groups=groups,
      counterexample=dict(frame=paths[2],body_observed='A a',body_ink_box=aa,
        parent_physical_sequence=['2','#','2'],conclusion='The first short# in this observed sequence is SPACE; the historical filename sms-two-lines does not describe its actual one-line body.'),
      fourth_choice=dict(frame=fourth_paths[0],preview_roi=[184,32,230,56],preview_sha256=sha(preview[0].tobytes()),
        identical_to=fourth_paths[1],exact_pixels=46*24,different_from=fourth_paths[2:],
        parent_physical_sequence=['#','#','#','#'],observed_preview='SPACE selected, Return and paragraph alternatives',
        conclusion='With parent-reported4consecutive short# inputs, exact first/fourth preview equality supports the observed3-choice wrap. It does not map a language enum or prove every input configuration.'),
      exit_dialog=dict(frame=paths[3],source='PopUp.png',source_size=[214,234],origin=[13,41],
        exact_body_probe_pixels=int(clean.sum()),exact_body_titleband_pixels=int(titleband.sum()),
        unconditional_title_image_overlay_supported=False,title_observed='You are about to\nexit',title_ink_runs=titleink,
        choice_labels=choices,highlight=dict(source='PopUp+AF8-HighLight.png',box=[27,176,203,209],
          compatible_transform='nearest floor source sampling to176x33; crop indistinguishable in uniform strip',exact_clean_pixels=23*33),
        observed_choice_pitch=31,softkeys_observed=['Select','']),
      limits=['No enum-to-selected-English mapping or connected physical-key callback has been recovered from the descriptors.',
        'Common first3units are source-backed; group lengths differ3vs5. Observed first/fourth preview equality supports3choices for this captured sequence; language-to-descriptor mapping is still unproved.',
        'No key timing or timeout is inferred from StringInputInfo languageTTL.',
        'Text ink is not a baseline; selected text is measured as deviation from independent body/highlight sources.',
        'No emulator/device input, recipient or send action was performed by this study.'])
    (HERE/'hash-exit-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(report,indent=2))

if __name__=='__main__':main()
