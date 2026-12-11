"""Match recovered opaque icon pixels to existing original frames; stdlib only.

No OCR, guest execution, image scaling, or generated substitute assets.
Only opaque source pixels contribute; partial alpha and display blend are excluded.
"""
from pathlib import Path
import json,struct,zlib,hashlib,sys
sys.dont_write_bytecode=True
ROOT=Path(__file__).resolve().parents[3]
OUT=ROOT/'artifacts/android-launcher/fidelity-desktop'
PACK=ROOT/'artifacts/android-launcher/resource-linker/linked-v2'
def sha(b):return hashlib.sha256(b).hexdigest()
def chunk(k,b):return struct.pack('>I',len(b))+k+b+struct.pack('>I',zlib.crc32(k+b)&0xffffffff)
def png(w,h,rgb):
    raw=b''.join(b'\0'+rgb[y*w*3:(y+1)*w*3] for y in range(h))
    return b'\x89PNG\r\n\x1a\n'+chunk(b'IHDR',struct.pack('>IIBBBBB',w,h,8,2,0,0,0))+chunk(b'IDAT',zlib.compress(raw))+chunk(b'IEND',b'')
def decode_png(b):
    assert b[:8]==b'\x89PNG\r\n\x1a\n';p=8;parts=[]
    while p<len(b):
        n=struct.unpack_from('>I',b,p)[0];k=b[p+4:p+8];d=b[p+8:p+8+n]
        assert zlib.crc32(k+d)&0xffffffff==struct.unpack_from('>I',b,p+8+n)[0]
        if k==b'IHDR':w,h,depth,typ,comp,filt,inter=struct.unpack('>IIBBBBB',d)
        if k==b'IDAT':parts.append(d)
        p+=12+n
    assert (depth,typ,comp,filt,inter)==(8,6,0,0,0)
    raw=zlib.decompress(b''.join(parts));stride=w*4;prev=bytearray(stride);result=bytearray();p=0
    for _ in range(h):
        f=raw[p];row=bytearray(raw[p+1:p+1+stride]);p+=1+stride
        for i in range(stride):
            a=row[i-4] if i>=4 else 0;bb=prev[i];c=prev[i-4] if i>=4 else 0
            if f==1:v=a
            elif f==2:v=bb
            elif f==3:v=(a+bb)//2
            elif f==4:
                t=a+bb-c;dist=(abs(t-a),abs(t-bb),abs(t-c));v=(a,bb,c)[dist.index(min(dist))]
            else:assert f==0;v=0
            row[i]=(row[i]+v)&255
        result.extend(row);prev=row
    assert p==len(raw)
    return w,h,bytes(result)
def read_ppm(path):
    b=path.read_bytes();magic,dims,maxv,rgb=b.split(b'\n',3);w,h=map(int,dims.split())
    assert magic==b'P6' and maxv==b'255' and len(rgb)==w*h*3 and (w,h)==(240,320)
    return b,rgb
def match(rgba,w,h,rgb,xs,ys):
    # 40 dispersed opaque pixels locate; every opaque pixel validates best position.
    opaque=[(i%w,i//w,rgba[i*4:i*4+3]) for i in range(w*h) if rgba[i*4+3]==255]
    sample=opaque[::max(1,len(opaque)//40)]
    def score(x,y,points):
        return sum(sum(abs(rgb[((y+dy)*240+x+dx)*3+k]-color[k]) for k in range(3)) for dx,dy,color in points if 0<=x+dx<240 and 0<=y+dy<320)
    values=sorted((score(x,y,sample),x,y) for y in ys for x in xs if x>=0 and y>=0 and x+w<=241 and y+h<=320)
    _,x,y=values[0];error=score(x,y,opaque)
    opaque=[p for p in opaque if 0<=x+p[0]<240 and 0<=y+p[1]<320]
    exact=sum(all(rgb[((y+dy)*240+x+dx)*3+k]==color[k] for k in range(3)) for dx,dy,color in opaque)
    # Source normalizes to 8 bits, hardware framebuffer truncates to 565; measure tolerance explicitly.
    within=sum(all(abs(rgb[((y+dy)*240+x+dx)*3+k]-color[k])<=8 for k in range(3)) for dx,dy,color in opaque)
    return dict(x=x,y=y,width=w,height=h,opaque_pixels=len(opaque),exact_opaque_pixels=exact,
                opaque_pixels_within_8=within,mean_absolute_channel_error=error/(len(opaque)*3),
                locator_score=values[0][0],runner_up_score=values[1][0],source_rgba_sha256=sha(rgba))
def main():
    OUT.mkdir(parents=True,exist_ok=True)
    contract=json.loads((OUT/'desktop-contract.json').read_text(encoding='utf-8'))
    assert all(sha((ROOT/path).read_bytes())==v['sha256'] for path,v in contract['source_pins'].items()),'source evidence changed'
    links=json.loads((PACK/'menu-links.json').read_text());icons={x['symbol']:x for x in links['icons']}
    bank={x['id']:x for x in json.loads((PACK/'icon-bank.json').read_text())['records']}
    # Observed order hypotheses are tested individually; XML position is retained separately in report.
    normal=['PREPLAY_DESKTOP_ICN','DESKTOP_WAP_ICN','DESKTOP_ENTERTAINMENT_ICN',
            'DESKTOP_CAMERA_ICN','DESKTOP_MESSAGING_ICN','MEDIAPLAYER_DESKTOP_ICN',
            'DB_DESKTOP_ICN','DESKTOP_PHONEBOOK_ICN','DESKTOP_ALARMS_ICN',
            'DESKTOP_CALLS_ICN','DESKTOP_ORGANIZER_ICN','DESKTOP_SETTINGS_ICN']
    frames=[('research/home-startup/templates/menu.ppm',4,'menu'),
            ('research/home-startup/templates/settings-selected.ppm',11,'settings'),
            ('artifacts/native-offline-apps/apps-interactive/05-menu-down.ppm',7,'contacts')]
    result=[]
    for path,focus,name in frames:
        source,rgb=read_ppm(ROOT/path);(OUT/f'reference-{name}.png').write_bytes(png(240,320,rgb));rows=[]
        for i,sym in enumerate(normal):
            if i==focus:
                sym=sym.replace('_ICN','_SELECTED_ICN')
            item=icons[sym];asset=(PACK/item['image_path']).read_bytes();w,h,raw=decode_png(asset)
            assert sha(asset)==bank[item['id']]['image']['sha256'],'linked image pin mismatch'
            col=i%3;row=i//3
            expected_x=9+75*col-(9 if i==focus else 0)
            # Search y broadly enough to infer client origin rather than presume it.
            swapped=b''.join(bytes((raw[k+2],raw[k+1],raw[k],raw[k+3])) for k in range(0,len(raw),4))
            searches=[]
            for order,pixels in [('RGBA',raw),('BGRA',swapped)]:
                m=match(pixels,w,h,rgb,range(max(0,expected_x-3),min(241-w,expected_x+3)+1),range(45+55*row,76+55*row))
                m['channel_interpretation']=order;searches.append(m)
            m=min(searches,key=lambda x:x['mean_absolute_channel_error'])
            m['channel_comparison']={x['channel_interpretation']:x['mean_absolute_channel_error'] for x in searches}
            m.update(index=i,symbol=sym,id=item['id'],asset_path=str((PACK/item['image_path']).relative_to(ROOT)).replace('\\','/'),asset_sha256=sha(asset))
            rows.append(m)
        result.append(dict(source=path,source_sha256=sha(source),focus=focus,matches=rows))
    (OUT/'frame-measurements.json').write_text(json.dumps(result,indent=2)+'\n',encoding='utf-8')
    for f in result:
        for m in f['matches']:
            selected=m['index']==f['focus'];col=m['index']%3;row=m['index']//3
            assert (m['x'],m['y'])==(9+75*col-(9 if selected else 0),64+55*row-(7 if selected else 0)),'source geometry and measured origin disagree'
    selected=[next(m for m in f['matches'] if m['index']==f['focus']) for f in result]
    assert all(m['opaque_pixels_within_8']==m['opaque_pixels'] for m in selected),'selected icon opaque-pixel color tolerance failed'
    assert all(sha((ROOT/path).read_bytes())==v['sha256'] for path,v in contract['source_pins'].items()),'source evidence changed during measurement'
    summary=dict(status='pass',method='original asset opaque-pixel location versus independently recovered WFX source constants',
                 frames=len(result),placements=sum(len(f['matches']) for f in result),source_geometry_agrees=True,
                 selected_icons_all_opaque_pixels_within_8=True,selected_opaque_pixels=sum(m['opaque_pixels'] for m in selected),
                 channels='red/blue reversed relative to linked PNGs; physical-device interpretation unresolved',
                 source_pins_unchanged=True,guest_execution=False,root_memory_changed=False)
    (OUT/'verification.json').write_text(json.dumps(summary,indent=2)+'\n',encoding='utf-8')
    for f in result:
        print(f['source'])
        for r in f['matches']:print(r['index'],r['symbol'],r['x'],r['y'],round(r['mean_absolute_channel_error'],3),r['opaque_pixels_within_8'],r['opaque_pixels'])
if __name__=='__main__':main()
