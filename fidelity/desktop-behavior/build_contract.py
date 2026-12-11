"""Export bounded source evidence and observed-profile contract, no execution."""
from pathlib import Path
import hashlib,json,struct,sys,xml.etree.ElementTree as ET
sys.dont_write_bytecode=True
from inspect_desktop import ROOT,OUT,BASE,MAIN_SHA,load,listing
from measure_frames import read_ppm
from capstone import Cs,CS_ARCH_ARM,CS_MODE_ARM
REGIONS=[
 ('actual_laf_factory',0x45448e5c,0x45448f1a),
 ('actual_wfx_constructor',0x45450c50,0x45450c88),
 ('actual_wfx_normal_rect',0x45450cc8,0x45450d68),
 ('actual_wfx_selected_rect',0x45450d68,0x45450dc0),
 ('actual_wfx_initialize',0x45450e18,0x45450e68),
 ('actual_wfx_key',0x45450f2c,0x4545101a),
 ('actual_wfx_title_callback',0x45451094,0x454510e8),
 ('actual_wfx_item_paint',0x45451120,0x454511d0),
 ('actual_wfx_constants',0x45451264,0x454512f8),
 ('actual_wfx_up',0x454514ac,0x4545152c),
 ('actual_wfx_down',0x4545152c,0x454515a0),
 ('actual_wfx_title_rect',0x454515a4,0x454515e4),
 ('actual_wfx_title_paint',0x454515e4,0x454516b0),
 ('actual_wfx_icon_center',0x454516b4,0x454517be),
 ('actual_accelerator_predicate',0x454496b4,0x45449704),
 ('actual_accelerator_action',0x45449708,0x454497f6),
 ('original_token_lookup',0x454bcb24,0x454bcb4c),
 ('original_accelerator_parse',0x454bd22e,0x454bd260),
 ('original_layout_parse',0x454bce3a,0x454bce4a),
 ('original_title_font_init',0x45493b14,0x45493bf0),
 ('original_font_select',0x45493668,0x45493690),
 ('actual_wfx_descriptor_data',0x45cd9934,0x45cd99bc),
 ('original_layout_token_data',0x45ced620,0x45ced680),
 ('original_accelerator_token_data',0x45ceda28,0x45ceda50),
 ('original_title_font_descriptor_data',0x45cdbc40,0x45cdbc4c),
 ('desktop_key_callback',0x4544b340,0x4544b44e),
 ('desktop_paint_order',0x4544b570,0x4544b61c),
 ('desktop_item_paint',0x4544b660,0x4544b964),
 ('desktop_mode_constants',0x4544b9a0,0x4544bada),
 ('desktop_fit_detection',0x4544bae0,0x4544bb96),
 ('desktop_fit_adjustment',0x4544bb98,0x4544bc7c),
 ('desktop_up',0x4544bc7c,0x4544bce6),
 ('desktop_down',0x4544bce8,0x4544bd44),
 ('desktop_center_static_icon',0x4544bd48,0x4544be4c),
 ('desktop_highlight',0x4544be58,0x4544bec4),
 ('desktop_item_text',0x4544bec4,0x4544bfea),
 ('desktop_selected_animation',0x4544bfec,0x4544c0ea),
 ('desktop_normal_rect',0x4544c11c,0x4544c1a0),
 ('desktop_selected_rect',0x4544c1a0,0x4544c2c0),
 ('list_focus_get',0x4543deb4,0x4543dec8),
 ('list_count_get',0x4543e064,0x4543e078),
 ('divmod_veneer',0x4555041c,0x4555042c),
 ('divmod_thumb_arm_switch',0x44680584,0x44680588),
 ('divmod_arm',0x44680588,0x44680678),
 ('desktop_descriptor_and_modes',0x45cd967c,0x45cd96e0),
]
def sha(b):return hashlib.sha256(b).hexdigest()
def main():
    b=load();OUT.mkdir(parents=True,exist_ok=True)
    regions=[];excerpts=[]
    for name,start,end in REGIONS:
        raw=b[start-BASE:end-BASE]
        regions.append(dict(name=name,start=hex(start),end_exclusive=hex(end),bytes=len(raw),sha256=sha(raw)))
        excerpts.append('\n=== '+name+' '+hex(start)+'..'+hex(end)+' ===\n')
        if name=='divmod_arm':
            md=Cs(CS_ARCH_ARM,CS_MODE_ARM)
            excerpts.extend(f'{i.address:08x} {i.bytes.hex():10} {i.mnemonic:8} {i.op_str}\n' for i in md.disasm(raw,start))
        elif name=='desktop_descriptor_and_modes' or name.endswith('_data'):
            excerpts.extend(f'{a:08x} {struct.unpack_from("<I",b,a-BASE)[0]:08x}\n' for a in range(start,end,4))
        else:excerpts.append(listing(b,start,end-start)+'\n')
    (OUT/'source-excerpts.txt').write_text(''.join(excerpts),encoding='utf-8')
    modes=list(struct.iter_unpack('<HH',b[0x45cd9688-BASE:0x45cd96a4-BASE]))
    assert modes==[(5,5),(3,4),(3,3),(2,2),(1,1),(3,3),(5,5)]
    # Pin exact mode1 block, including its nonlocal continuation for bottom/top.
    assert b[0x4544ba26-BASE:0x4544ba3e-BASE].hex()=='49216184352121840921a1840822e28402222285628517e0'
    assert b[0x4544ba6e-BASE:0x4544ba74-BASE].hex()=='a185e0853cbd'
    assert struct.unpack_from('<II',b,0x45ced670-BASE)==(13,0x45ced9c0)
    assert struct.unpack_from('<II',b,0x45ceda40-BASE)==(3,0x45ceda0c)
    assert b[0x45cdbc40-BASE:0x45cdbc4c-BASE].decode('utf-16le').rstrip('\0')=='E_22R'
    assert b[0x45448e74-BASE+12]==0x6c
    menu_path=ROOT/'android-launcher/native-shell/src/main/assets/sony/fs/tpa/preset/system/menu/menu.ml'
    layout_path=ROOT/'android-launcher/native-shell/src/main/assets/sony/fs/tpa/system/layout/layout.xml'
    menu=ET.parse(menu_path).getroot().find('./menu/element/menu')
    entries=menu.findall('element');assert len(entries)==14
    links=json.loads((ROOT/'artifacts/android-launcher/resource-linker/linked-v2/menu-links.json').read_text())
    icons={x['symbol']:x for x in links['icons']};labels={x['symbol']:x for x in links['labels']}
    order=['PlayNow','InternetServices','Entertainment','Camera','Messaging','MediaPlayer','FileManager','Phonebook','MenuItem_SetTemporaryAlarm','Calls','Organizer','Settings']
    cells=[]
    for n,id in enumerate(order):
        e=next(x for x in entries if x.attrib['id']==id);label=e.find('label');rr={}
        for i in e.findall('icon'):
            if i.attrib['pos'] in ('selected','unselected'):rr[i.attrib['pos']]=dict(symbol=i.text,**{k:v for k,v in icons[i.text].items() if k!='symbol'})
        c=n%3;r=n//3;left=9+75*c;top=64+55*r
        selected_left=left-9
        selected_top=top-8;selected_bottom=top+53+8
        cells.append(dict(index=n,xml_declaration_index=entries.index(e),id=id,label=labels[label.attrib['textid']],icons=rr,
                          normal_rect_lrtb=[left,left+73,top,top+53],
                          selected_rect_lrtb=[selected_left,selected_left+91,selected_top,selected_bottom],
                          selected_static_image_origin=[selected_left,selected_top+(selected_bottom-selected_top-67)//2],
                          up=(n-3)%12,down=(n+3)%12,left=(n-1)%12,right=(n+1)%12))
    title=[]
    for name in ['menu','settings-selected']:
        _,rgb=read_ppm(ROOT/f'research/home-startup/templates/{name}.ppm')
        pts=[(x,y) for y in range(28,64) for x in range(240) if max(rgb[(y*240+x)*3:(y*240+x)*3+3])<100]
        title.append(dict(frame=name,method='max(R,G,B)<100 within [0,28,240,64)',glyph_mask_bbox_xyxy=[min(x for x,y in pts),min(y for x,y in pts),max(x for x,y in pts)+1,max(y for x,y in pts)+1]))
    sources=[menu_path,layout_path,ROOT/'research/home-startup/templates/menu.ppm',ROOT/'research/home-startup/templates/settings-selected.ppm',ROOT/'artifacts/native-offline-apps/apps-interactive/05-menu-down.ppm',ROOT/'android-launcher/native-shell/src/main/assets/sony/fs/tpa/preset/system/fonts/fonts.xml',ROOT/'android-launcher/native-shell/src/main/assets/sony/fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf',ROOT/'third_party/senew-emu/qemu/hw/arm/w580-lcd.inc']
    sourcepins={x.relative_to(ROOT).as_posix():dict(bytes=x.stat().st_size,sha256=sha(x.read_bytes())) for x in sources}
    out=dict(status='actual TopmenuWFX source translation + observed original profile; not a full firmware menu engine',main_sha256=MAIN_SHA,
             source_pins=sourcepins,source_regions=regions,layout_token_enum=13,accelerator_token_enum=3,laf='ListLaF_TopmenuWFX',laf_descriptor='0x45cd996c',
             geometry=dict(columns=3,rows=4,width=73,height=53,left=9,right=8,hgap=2,vgap=2,bottom=9,top=0,source='0x45451264'),
             title=dict(top=7,bottom=7,nominal_height=22,unresolved_parameter_0x22=10,total_height=36,font_id='0x30',font_descriptor='E_22R',font_descriptor_address='0x45cdbc40',context_mode=3,context_mode_is_font=False),
             original_display_object_rect_lrtb=[0,240,28,290],display_object_rect_status='XML defaults + source title height + matching original pixels; no runtime object capture',
             selected_expansion_enabled_status='state byte +0x3a initialized to 1 at 0x45450e30..32; selected rect expands 9x/8y without edge clamp',
             comparison_generic_desktop=dict(mode_table_cols_rows=modes,note='different LaF; NOT DesktopTopMenuGFX2 dispatch target'),
             initial_focus=4,initial_focus_id='Messaging',cells=cells,title_measurements=title,
             keypad_accelerators=dict(one_to_nine=list(range(9)),star=9,zero=10,hash=11,activation_event='0xfc2',conditions='config3, target valid; optional disabled-item skipping changes mapping; original key lifecycle gating still required'),
             unknowns=['replacement/runtime visibility predicates','actual hook selected for Calls visual slot','parser menu fields to display-object setter full call chain','original event state0/1/2 meanings, repeat timing','exact font rasterizer/baseline/kerning','color-order source versus oracle panel discrepancy','animation timing and state lifecycle'])
    (OUT/'desktop-contract.json').write_text(json.dumps(out,indent=2)+'\n',encoding='utf-8')
    assert all(sha((ROOT/path).read_bytes())==v['sha256'] for path,v in sourcepins.items())
    print(json.dumps(dict(main_sha256=MAIN_SHA,regions=len(regions),source_pins=len(sourcepins),observed_cells=len(cells),initial_focus=order[4],guest_execution=False,source_pins_unchanged=True)))
if __name__=='__main__':main()
