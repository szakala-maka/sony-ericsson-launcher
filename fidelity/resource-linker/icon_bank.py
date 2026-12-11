"""Bounded original ICON_16BIT_V2 index and 0xaa PNG/zlib resource reader.

No Pillow dependency. Zlib pixels use the original shared PNG/Z row interface's
RGBA byte order (source call chain is pinned by link_resources.py).
"""
import struct,zlib,hashlib
BANK=0x458f4fe4
def need(c,m):
    if not c:raise ValueError(m)
def sha(b):return hashlib.sha256(b).hexdigest()
def read_bank(f):
    h=f.read(BANK,72);version,size=struct.unpack_from('<II',h)
    need(version==0x10000 and h[12:26]==b'ICON_16BIT_V2\0','unsupported icon bank')
    table,count,unknown1,unknown2,flags,data=struct.unpack_from('<6I',h,48)
    need(table==72 and count<10000 and data==table+count*5 and data<size<16000000,'icon index bounds')
    blob=f.read(BANK,size)
    ids=struct.unpack_from('<'+'H'*count,blob,table)
    need(all(a<b for a,b in zip(ids,ids[1:])),'icon IDs not strictly sorted')
    offsets=[int.from_bytes(blob[table+count*2+i*3:table+count*2+i*3+3],'little') for i in range(count)]
    need(min(offsets)==0 and max(offsets)<size-data,'icon offsets invalid')
    # IDs are sorted; shared resources and backward references are real. Bounds
    # come from the next distinct data address, never the next sorted ID.
    physical=sorted(set(offsets));ends=dict(zip(physical,physical[1:]+[size-data]))
    rows=[]
    for j,rid in enumerate(ids):
        off=data+offsets[j];end=data+ends[offsets[j]]
        rec=blob[off:end]
        rows.append(dict(id=rid,index=j,id_address=BANK+table+j*2,offset_address=BANK+table+count*2+j*3,
                         address=BANK+off,bytes=len(rec),sha256=sha(rec),header_hex=rec[:12].hex(),record=rec))
    return dict(address=BANK,bytes=size,sha256=sha(blob),header_hex=h.hex(),count=count,id_table_address=BANK+table,
                offset_table_address=BANK+table+count*2,data_address=BANK+data,unique_records=len(physical),unknown_header_words=[unknown1,unknown2,flags]),rows
def chunk(kind,b):return struct.pack('>I',len(b))+kind+b+struct.pack('>I',zlib.crc32(kind+b)&0xffffffff)
def png_from_rgba(w,h,raw):
    need(len(raw)==w*h*4,'RGBA byte count mismatch')
    scan=b''.join(b'\0'+raw[y*w*4:(y+1)*w*4] for y in range(h))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,6,0,0,0))+chunk(b'IDAT',zlib.compress(scan,9))+chunk(b'IEND',b'')
def validate_png(b,w,h):
    need(b[:8]==b'\x89PNG\r\n\x1a\n','PNG signature');off=8;saw_end=False
    while off<len(b):
        need(off+12<=len(b),'PNG chunk truncated');n=struct.unpack_from('>I',b,off)[0]
        need(n<=len(b)-off-12,'PNG chunk out of bounds')
        kind=b[off+4:off+8];payload=b[off+8:off+8+n];crc=struct.unpack_from('>I',b,off+8+n)[0]
        need(zlib.crc32(kind+payload)&0xffffffff==crc,'PNG CRC mismatch')
        if off==8:need(kind==b'IHDR' and len(payload)==13 and struct.unpack_from('>II',payload)==(w,h),'PNG dimensions mismatch')
        off+=12+n
        if kind==b'IEND':need(n==0 and off==len(b),'PNG trailing bytes');saw_end=True;break
    need(saw_end,'PNG missing IEND')
def decode_record(rec):
    need(len(rec)>=12 and rec[0]==0xaa,'unsupported original record type')
    w,h=struct.unpack_from('<HH',rec,1);rw,rh=struct.unpack_from('<HH',rec,7)
    need(0<w<=1024 and 0<h<=1024 and (rw,rh)==(w,h),'unexpected icon dimensions')
    x,y=struct.unpack_from('<bb',rec,5);marker=rec[11];payload=rec[12:]
    if marker==0x89:
        validate_png(payload,w,h);png=payload;raw=None;kind='PNG'
    elif marker==0x5a:
        d=zlib.decompressobj();raw=d.decompress(payload,w*h*4+1)
        need(len(raw)==w*h*4 and d.eof and not d.unused_data and not d.unconsumed_tail,'zlib bounds/extent mismatch')
        png=png_from_rgba(w,h,raw);validate_png(png,w,h);kind='zlib-RGBA'
    else:raise ValueError(f'unsupported original marker {marker:#x}')
    return dict(width=w,height=h,x_offset=x,y_offset=y,format=kind,png=png,raw_rgba=raw)
