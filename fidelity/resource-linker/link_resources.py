"""Read-only source-backed menu symbol and language decoder; no guest execution.

Output is restricted to a newly created artifacts/android-launcher/resource-linker
subdirectory. Existing extracted originals are verified against original FS.
"""
from __future__ import annotations
import argparse, collections, hashlib, json, struct, sys
from pathlib import Path
sys.dont_write_bytecode=True
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
from k770.semcfs import load_semcfs
from capstone import Cs, CS_ARCH_ARM, CS_MODE_THUMB
from icon_bank import read_bank,decode_record
EXTRACT=ROOT/'artifacts/android-launcher/fidelity-resources/extracted-v3'
ALLOWED=ROOT/'artifacts/android-launcher/resource-linker'
MAIN='K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn'
FS='downloads/firmware/K770_R8BC004_FS_C_ASIA_RED53.fbn'
MAIN_SHA='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
FS_SHA='24d9c397c37562ef6ab7a6f432aab97f46099ecdaddfc4bf01d40debdac3d989'
def sha(b): return hashlib.sha256(b).hexdigest()
def need(condition,message):
    if not condition: raise ValueError(message)
def u32(b,o):
    need(0<=o<=len(b)-4,'LE32 bounds'); return struct.unpack_from('<I',b,o)[0]
def symbol_hash(s):
    h=0
    for c in s:
        n=36 if c=='_' else ord(c)-55 if 'A'<=c<='Z' else ord(c)-48 if '0'<=c<='9' else ord(c)-60 if 'a'<=c<='z' else 63
        h=(((h<<6)|(n&63))^((h>>18)&63))&0xffffff
    return h
def decode_lng(b):
    need(len(b)>=40,'truncated language header')
    name,symbols,lengths,stream,index,end=struct.unpack_from('<6I',b,9)
    need(33<=name<symbols<=lengths<=stream<=index<=end==len(b),'language section bounds')
    need((stream-lengths)%4==0 and (end-index)%4==0,'unaligned language sections')
    tables=[]
    for o in range(lengths,stream,4):
        off,count=struct.unpack_from('<HH',b,o)
        need(symbols+off+2*(count+1)<=lengths,'symbol table bounds')
        tables.append(struct.unpack_from('<'+'H'*(count+1),b,symbols+off))
    limit=(index-stream)*8; slots=(end-index)//4
    def decode(start,count):
        need(0<=start<=limit and 0<=count<=65535,'string bounds')
        pos=start; units=[]
        for _ in range(count):
            code=0
            for n in range(1,len(tables)):
                need(pos<limit,'compressed bitstream exhausted')
                code=(code<<1)|((b[stream+(pos>>3)]>>(7-(pos&7)))&1); pos+=1
                if code<len(tables[n]) and tables[n][code]:
                    units.append(tables[n][code]); break
            else: raise ValueError('invalid prefix code')
        raw=b''.join(struct.pack('<H',x) for x in units)
        return raw.decode('utf-16le',errors='surrogatepass'),pos
    first_tail=slots
    for j in range(slots):
        v=u32(b,index+j*4)
        if v and not v&255: first_tail=min(first_tail,(v>>8)&65535)
    rows=[]
    for j in range(first_tail):
        packed=u32(b,index+j*4); start=packed>>8; count=packed&255; tail=None
        if packed and count==0:
            tail=(packed>>8)&65535
            need(first_tail<=tail<slots,'long string redirect bounds')
            tv=u32(b,index+tail*4)
            start=tv>>8; count=((packed>>24)<<8)|(tv&255)
        text,stop=decode(start,count)
        rows.append(dict(id=j,index_offset=index+j*4,packed=f'0x{packed:08x}',bit_start=start,bit_end=stop,length=count,tail_slot=tail,text=text))
    # Original index order is compressed-stream order after redirect resolution.
    nonempty=[r for r in rows if r['length']]
    need(all(a['bit_end']==z['bit_start'] for a,z in zip(nonempty,nonempty[1:])),'noncontiguous decoded boundaries')
    need(nonempty[0]['bit_start']==0 and limit-8<nonempty[-1]['bit_end']<=limit,'stream extent mismatch')
    return dict(header_hex=b[:40].hex(),sections=dict(name=name,symbols=symbols,lengths=lengths,stream=stream,index=index,end=end),
                display_name=b[name:symbols].decode('utf-16le').rstrip('\0'),index_slots=slots,resource_slots=first_tail,
                extended_strings=sum(r['tail_slot'] is not None for r in rows),stream_bits_used=nonempty[-1]['bit_end'],
                all_nonempty_boundaries_contiguous=True,rows=rows)
def descriptor(f,a):
    table,count,ctable,ccount=struct.unpack('<4I',f.read(a,16))
    need(count<20000 and ccount<1000,'implausible descriptor count')
    pairs=list(struct.iter_unpack('<II',f.read(table,count*8)))
    need(all(x<=y for (x,_),(y,_) in zip(pairs,pairs[1:])) and all(h<=0xffffff for h,_ in pairs),'unsorted hash table')
    collisions=[]
    for i in range(ccount):
        h,p,v=struct.unpack('<3I',f.read(ctable+i*12,12)); raw=bytearray()
        for k in range(256):
            c=f.read(p+k,1)[0]
            if not c: break
            raw.append(c)
        else: raise ValueError('collision name unterminated')
        s=raw.decode('ascii');need(symbol_hash(s)==h,'collision string hash mismatch')
        collisions.append(dict(hash=h,symbol=s,id=v,address=ctable+i*12,name_address=p))
    return dict(descriptor_address=a,table_address=table,count=count,collision_table_address=ctable,collision_count=ccount,pairs=pairs,collisions=collisions)
def resolve(s,t):
    h=symbol_hash(s); matches=[(i,v) for i,(hh,v) in enumerate(t['pairs']) if hh==h]
    exact=[c for c in t['collisions'] if c['hash']==h and c['symbol']==s]
    if exact: return exact[0]['id'],exact[0]['address'],'collision'
    need(len(matches)==1,f'no unambiguous original symbol: {s} ({len(matches)})')
    i,v=matches[0];return v,t['table_address']+i*8,'primary'
def main(output):
    out=(ROOT/output).resolve(); need(out.is_relative_to(ALLOWED.resolve()) and out!=ALLOWED.resolve(),'output must be new child of resource-linker artifacts')
    need(not out.exists(),'refusing existing output')
    f=load_firmware(ROOT/MAIN);fsimage=load_firmware(ROOT/FS)
    need(f.sha256==MAIN_SHA and fsimage.sha256==FS_SHA,'source hash mismatch')
    fs=load_semcfs(fsimage); inv=json.loads((EXTRACT/'inventory.json').read_text())
    icon_table=descriptor(f,0x458bc36c); text_table=descriptor(f,0x458f4f94)
    languages={}; unsupported={}
    for lang in ['en','ar','az','ru','tr','uk']:
        name=f'/tpa/preset/system/language/{lang}.lng'; b=fs.read_file(name)
        need(b==(EXTRACT/('original-fs'+name)).read_bytes(),'FS export mismatch')
        try:
            languages[lang]=decode_lng(b); languages[lang]['sha256']=sha(b)
        except ValueError as exc:
            if lang=='en': raise
            unsupported[lang]=dict(sha256=sha(b),error=str(exc),status='unsupported; no decoded export')
    textrows=languages['en']['rows']; labels=[]; icons=[]
    for s in sorted({n['textid'] for n in inv['menu']['labels'] if 'textid' in n}):
        i,a,source=resolve(s,text_table);need(i<len(textrows),'text ID out of range')
        labels.append(dict(symbol=s,hash=symbol_hash(s),id=i,table_record_address=a,lookup=source,english=textrows[i]['text']))
    bankinfo,bankrows=read_bank(f);byid={r['id']:r for r in bankrows}
    for s in sorted({n['symbol'] for n in inv['menu']['icons']}):
        i,a,source=resolve(s,icon_table)
        need(i in byid,'menu icon absent from bank')
        icons.append(dict(symbol=s,hash=symbol_hash(s),id=i,table_record_address=a,lookup=source,image_address=byid[i]['address'],image_path=f'icons/{i}.png'))
    # Prior independent source anchors, inspected directly in MAIN.
    need(struct.unpack('<II',f.read(0x451a82dc,8))==(6654,6653),'SMS ID anchors changed')
    need(u32(f.read(0x451a82b0,4),0)==6655,'SMS title anchor changed')
    need([textrows[i]['text'] for i in [6653,6654,6655]]==['Fit into one msg','Max. available','Max. msg length'],'language anchors mismatch')
    windows=[('symbol_hash',0x454d6c84,0x454d6ce0),('lookup',0x454d6d74,0x454d6dda),('text_descriptor_wrapper',0x44e7e2ac,0x44e7e2d0),('icon_descriptor_wrapper',0x44d746c0,0x44d746d4),('menu_label_resolver',0x454bcdae,0x454bcdca),('menu_internal_icon_resolver',0x454bd192,0x454bd1c4),('menu_hash_thunk',0x454bd580,0x454bd588)]
    windows += [('bank_initialization_binding',0x44b31100,0x44b311a0),('bank_constructor',0x44b6a9d4,0x44b6abb0),('bank_ID_offset_lookup',0x44b6aec4,0x44b6af44),('record_header',0x44b6af9c,0x44b6b0ac),('PNG_Z_dispatch',0x44b6ed80,0x44b6edc4),('PNG_row_init',0x44b6ee64,0x44b6ef98),('PNG_transforms',0x44b6f090,0x44b6f124),('PNG_transform_flags',0x44953200,0x4495323c),('Z_row_init',0x44b6f19c,0x44b6f282)]
    md=Cs(CS_ARCH_ARM,CS_MODE_THUMB); md.skipdata=True
    evidence=[]
    for name,a,z in windows:
        b=f.read(a,z-a);evidence.append(dict(name=name,start=a,end_exclusive=z,raw_hex=b.hex(),sha256=sha(b),instructions=[dict(address=i.address,bytes=i.bytes.hex(),mnemonic=i.mnemonic,operands=i.op_str) for i in md.disasm(b,a)]))
    out.mkdir(parents=True)
    def save(name,v):
        with (out/name).open('x',encoding='utf-8',newline='\n') as h: json.dump(v,h,indent=2,ensure_ascii=True); h.write('\n')
    (out/'icons').mkdir();(out/'original-icon-records').mkdir()
    bankunsupported=[];decoded=0
    for row in bankrows:
        rec=row.pop('record')
        with (out/'original-icon-records'/f'{row["id"]}.bin').open('xb') as h:h.write(rec)
        try:
            image=decode_record(rec);png=image.pop('png');raw=image.pop('raw_rgba')
            with (out/'icons'/f'{row["id"]}.png').open('xb') as h:h.write(png)
            row['image']={**image,'path':f'icons/{row["id"]}.png','sha256':sha(png),'raw_rgba_sha256':sha(raw) if raw is not None else None};decoded+=1
        except ValueError as exc:
            row['image']={'status':'undecoded','reason':str(exc)};bankunsupported.append(row['id'])
    need(all(i['id'] not in bankunsupported for i in icons),'menu icon decode failed')
    save('icon-bank.json',dict(**bankinfo,decoded=decoded,unsupported=bankunsupported,records=bankrows))
    save('menu-links.json',dict(labels=labels,icons=icons))
    save('original-symbol-tables.json',dict(icons=icon_table,text=text_table))
    save('source-evidence.json',dict(main_sha256=f.sha256,fs_sha256=fsimage.sha256,extracted_inventory_sha256=sha((EXTRACT/'inventory.json').read_bytes()),windows=evidence))
    for lang,v in languages.items(): save(f'language-{lang}.json',v)
    summary=dict(menu_icon_symbols=len(icons),menu_text_symbols=len(labels),icon_bank_records=len(bankrows),icons_decoded=decoded,unsupported_icon_ids=bankunsupported,unsupported_languages=unsupported,languages={k:{kk:vv for kk,vv in v.items() if kk!='rows'} for k,v in languages.items()},original_execution=False,guest_sessions=0)
    save('summary.json',summary);print(json.dumps(summary,indent=2))
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--output',required=True);main(p.parse_args().output)
