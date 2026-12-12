"""Pinned original visible49-cell palette and12 original private-use images.

Source bytes plus independent frame matches, not a complete palette/input API.
"""
from search_bank import *
import tarfile, xml.etree.ElementTree as ET
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
HERE=Path(__file__).resolve().parent
FRAME='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/sms-symbol-palette.png'
ADDRESS=0x45cd424c
EXPECTED=[0x2e,0x3f,0x21,0x2c,0x3a,0x3b,0x2d,
          0x27,0x22,0x2f,0x28,0x29,0xeea9,0xeeb4,
          0xeead,0xeeb0,0xeeb2,0xeeb1,0xeea5,0xeeae,0xeea8,
          0xeeaf,0xeea7,0xeeab,0x2b,0x2a,0x3d,0x5c,
          0x40,0x26,0x25,0x3c,0x3e,0x23,0xa,
          0x2029,0x5f,0xa3,0x24,0x20ac,0xa2,0xa5,
          0xa7,0x3c2,0xa9,0xae,0xa4,0xbf,0xa1]

def bbox(mask,x=0,y=0):
    yy,xx=np.where(mask)
    return [int(xx.min()+x),int(yy.min()+y),int(xx.max()+x+1),int(yy.max()+y+1)] if len(xx) else None

def main():
    theme=ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm'
    inputs=[FRAME,'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn',str(theme.relative_to(ROOT)),
      str((PACK/'icon-bank.json').relative_to(ROOT)),str((ASSETS/'linked/icons.tbl').relative_to(ROOT)),
      str((ASSETS/'linked/symbol-descriptors.json').relative_to(ROOT))]
    pins={p:sha((ROOT/p).read_bytes()) for p in inputs}
    if '--freeze' in sys.argv:
        with (HERE/'symbol-palette-pins.json').open('x') as out:json.dump(pins,out,indent=2)
        print('Pinned palette inputs');return
    assert pins==json.loads((HERE/'symbol-palette-pins.json').read_text())
    firmware=load_firmware(ROOT/inputs[1]);assert firmware.sha256=='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
    data=firmware.read(ADDRESS,49*2);units=list(struct.unpack('<49H',data));assert units==EXPECTED
    assert firmware.read(0x45cd42ec,11)==b'dsp_symb.c\0'
    assert firmware.read(0x45cd42f8,8)==b'Symbols\0'
    # Adjacent original PUA/ASCII mapping data. Callback direction/use is not inferred.
    mappings={};cursor=0x45cd4300;mapping_start=cursor
    for _ in range(12):
        start=cursor;cp=struct.unpack('<H',firmware.read(cursor,2))[0];cursor+=2;chars=[]
        while True:
            u=struct.unpack('<H',firmware.read(cursor,2))[0];cursor+=2
            if not u:break
            assert 0x20<=u<0x7f;chars.append(chr(u))
        mappings[cp]=dict(address=hex(start),ascii=''.join(chars),bytes_sha256=sha(firmware.read(start,cursor-start)))
    assert set(mappings)=={u for u in units if u>=0xee00}
    assert cursor==0x45cd4374
    index=json.loads((PACK/'icon-bank.json').read_text());records={r['id']:r for r in index['records']}
    desc=json.loads((ASSETS/'linked/symbol-descriptors.json').read_text())['icons']
    table=(ASSETS/'linked/icons.tbl').read_bytes();assert table==firmware.read(desc['table_address'],len(table));pairs=list(struct.iter_unpack('<II',table))
    frame=np.asarray(Image.open(ROOT/FRAME).convert('RGB')).astype(np.int32)
    with tarfile.open(theme) as t:
        props={e.tag:e.attrib for e in ET.fromstring(t.extractfile('Theme.xml').read())}
    body=quant(np.array([107,85,119]));assert body.tolist()==[106,85,115]
    assert props['Popup']['Color']=='0x6b5577' and props['Input_popup']['Color']=='0xd1d1d1'
    assert np.all(frame[82:269,14:20]==body)
    assert np.all(frame[82:269,212:217]==body)
    assert not frame[44,13:228].any() and not frame[270:272,13:228].any()
    assert not frame[44:272,13].any() and not frame[44:272,226:228].any()
    selected=np.array([131,129,131]);border=np.array([213,210,213])
    assert props['Popup_highlight']['Color']=='0x808080'
    assert np.all(frame[85,21:49]==border) and np.all(frame[112,21:49]==border)
    assert np.all(frame[85:113,21]==border) and np.all(frame[85:113,48]==border)
    interior=frame[86:112,22:48]
    # Selected dot is antialiased; qualify the solid fill independently.
    assert int(np.all(interior==selected,-1).sum())>=660
    cells=[];matched=0
    for n,cp in enumerate(units):
        row,col=divmod(n,7);cx,cy=21+27*col,85+26*row
        cell=dict(index=n,row=row,column=col,source_address=hex(ADDRESS+2*n),source_code_unit=cp,
          codepoint=f'U+{cp:04X}',source_character=chr(cp),nominal_cell_origin=[cx,cy],
          selected_border_translation_hypothesis=[cx,cy,cx+28,cy+28])
        if cp>=0xee00:
            # The source code unit itself is the original numeric icon ID.
            rec=records[cp];raw=(ASSETS/'bank'/f'{cp}.icn').read_bytes()
            assert sha(raw)==rec['sha256'] and firmware.read(rec['address'],len(raw))==raw
            assert struct.unpack('<H',firmware.read(rec['id_address'],2))[0]==cp
            assert index['data_address']+int.from_bytes(firmware.read(rec['offset_address'],3),'little')==rec['address']
            rgba=decode(raw);assert rgba.shape==(25,25,4)
            x,y=23+27*col,86+26*row;actual=frame[y:y+25,x:x+25];opaque=rgba[...,3]==255
            dd=np.abs(quant(rgba[...,:3][...,::-1])[opaque]-actual[opaque]);assert dd.max()==0
            alpha=rgba[...,3:4].astype(np.int32);background=np.array([107,85,119])
            composed=(rgba[...,:3][...,::-1].astype(np.int32)*alpha+background*(255-alpha))//255
            delta=np.abs(quant(composed)-actual);visible=rgba[...,3]>0
            assert delta[visible].max()<=9
            cell.update(kind='original-private-use-pictogram',original_icon_id=cp,icon_origin=[x,y],icon_size=[25,25],
              wrapper_offsets=list(struct.unpack_from('<bb',raw,5)),opaque_exact=int(opaque.sum()),
              positive_alpha_bbox=bbox(visible,x,y),record_sha256=sha(raw),raw_rgba_sha256=sha(rgba.tobytes()),
              record_address=hex(rec['address']),bank_id_address=hex(rec['id_address']),bank_offset_address=hex(rec['offset_address']),
              symbol_table_rows=[dict(hash=hex(h),id=rr,address=hex(desc['table_address']+8*j)) for j,(h,rr) in enumerate(pairs) if rr==cp],
              conventional_alpha_model=dict(pixels=int(visible.sum()),mae=float(delta[visible].mean()),max_error=int(delta[visible].max())),
              adjacent_ascii_mapping=mappings[cp],insert_result_verified=False)
            matched+=int(opaque.sum())
        else:
            cell.update(kind='source-control-code' if cp in (0xa,0x2029) else 'source-text-codepoint',insert_result_verified=False)
        cells.append(cell)
    report=dict(status='pass',pins=pins,qualified_visible_rows=7,qualified_visible_columns=7,qualified_cells=49,
      source_table=dict(address=hex(ADDRESS),bytes=98,sha256=sha(data),hex=data.hex(),
        evidence='Exact UTF16LE49-unit sequence agrees with the visible grid, including12 code units equal to pixel-matched original icon IDs.',
        filename_literal=dict(address='0x45cd42ec',text='dsp_symb.c'),section_literal=dict(address='0x45cd42f8',text='Symbols'),
        call_reference_recovered=False),
      adjacent_mapping_data=dict(address=hex(mapping_start),bytes=cursor-mapping_start,sha256=sha(firmware.read(mapping_start,cursor-mapping_start)),
        role='Original adjacent PUA-to-ASCII associations; actual insert conversion callback remains untraced.'),
      grid=dict(column_pitch=27,row_pitch=26,nominal_cell_origin=[21,85],observed_selected_cell=[21,85,49,113],
        selected_fill_color=selected.tolist(),selected_border_color=border.tolist(),
        icon_origin_formula='x=23+27*column,y=86+26*row',icon_size=[25,25],
        boundary_limit='Only first selected border is observed. Other selected borders are translations, not independently captured selection states.'),
      panel=dict(visible_outer_box=[13,44,228,272],body_color=body.tolist(),
        exact_body_probe_boxes=[[14,82,20,269],[212,82,217,269]],exact_body_probe_pixels=11*187,
        body_matches='Popup Color0x6b5577',input_popup_color_matches=False,
        frame_color=[0,0,0],title_observed='Add symbol',title_ink_box=bbox(frame[48:80,20:220].max(-1)<100,20,48),
        softkeys_observed=['Insert','']),
      exact_opaque_icon_pixels=matched,cells=cells,
      production_boundaries=['Use these49 visible source units and12 exact original bank images only; unobserved later rows are unqualified.',
        'Numeric PUA values are original icon IDs. Do not substitute Unicode emoji, generic smiley fonts or screenshot crops.',
        'U+2029 and U+03C2 are exact source units, not visually guessed pilcrow/copyright characters.',
        'Original Insert output, mapping conversion, focus/scroll/key semantics and other selections are not tested.',
        'LF/U+2029 rendering markers and original font metrics are not recovered by codepoint identification.',
        'Source proximity and visual agreement are recorded; a connected firmware callback/call reference is not claimed.'])
    (HERE/'symbol-palette-verification.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps(dict(status='pass',pinned_inputs=len(pins),qualified_cells=49,matched_original_icons=12,
      opaque_exact=matched,output=str(HERE/'symbol-palette-verification.json')),indent=2))

if __name__=='__main__':main()
