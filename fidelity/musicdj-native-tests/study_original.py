"""Read-only MusicDJ format/resource study. Outputs only the assigned study path.

No emulator, firmware execution, or mutations of original evidence. Standard
library for MIDI study; --icons additionally needs the existing Pillow/numpy
document runtime. Source bank files are checked against the extraction manifest.
"""
from pathlib import Path
import argparse, hashlib, json, struct, sys
sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
OUT = ROOT / 'artifacts/android-launcher/musicdj-study'
EXTRACT = ROOT / 'artifacts/android-launcher/fidelity-resources/extracted-v3'

def sha(b): return hashlib.sha256(b).hexdigest()

def chunks(data):
    pos = 0
    while pos < len(data):
        assert pos + 8 <= len(data)
        kind = data[pos:pos+4]; n = int.from_bytes(data[pos+4:pos+8], 'big')
        assert n <= len(data)-pos-8
        yield kind, data[pos+8:pos+8+n]
        pos += 8+n

def events(data):
    pos = 0; tick = 0; running = 0; result = []
    def vlq():
        nonlocal pos
        v = 0
        for _ in range(4):
            assert pos < len(data)
            b=data[pos];pos+=1;v=(v<<7)|(b&127)
            if b<128:return v
        raise ValueError('VLQ overflow')
    while pos < len(data):
        tick += vlq(); status=data[pos]
        if status >= 128:pos+=1
        else:status=running
        if status==255:
            kind=data[pos];pos+=1;n=vlq();body=data[pos:pos+n];pos+=n
            result.append((tick, status, kind, body.hex()))
            if kind==47:assert pos==len(data)
        elif status in (240,247):
            n=vlq();pos+=n;running=0
        else:
            assert 128<=status<240
            running=status;n=1 if status>>4 in (12,13) else 2
            body=data[pos:pos+n];assert len(body)==n and max(body)<128;pos+=n
            result.append((tick,status,*body))
    assert result[-1][1:3]==(255,47)
    return result

def main():
    args=argparse.ArgumentParser();args.add_argument('--icons',action='store_true');opt=args.parse_args()
    OUT.mkdir(parents=True, exist_ok=True)
    inventory=json.loads((EXTRACT/'inventory.json').read_text())
    originals={r['original_path']:r['original'] for r in inventory['files']}
    report={'banks':[], 'patterns':[], 'executable_firmware':False}
    for instrument,name in enumerate(('drums','bass','comp','acc')):
        path=f'/tpa/preset/system/multimedia/midi/{name}.mid'
        data=(EXTRACT/'original-fs'/path.lstrip('/')).read_bytes()
        assert sha(data)==originals[path]['sha256']
        cs=list(chunks(data));header=struct.unpack('>HHH',cs[0][1]);sem=cs[1][1]
        tracks=[events(b) for k,b in cs if k==b'MTrk']
        assert header==(1,len(tracks),192) and cs[1][0]==b'SEM0' and len(sem)==161 and sem[0]==0
        report['banks'].append(dict(instrument=instrument,path=path,bytes=len(data),sha256=sha(data),tracks=len(tracks)))
        for i in range(32):
            section,count,first,genre=struct.unpack_from('>BBHB',sem,1+5*i)
            assert section==i//8 and genre==i%8//2
            assert first==1+sum(r['subtracks'] for r in report['patterns'] if r['instrument']==instrument)
            part=tracks[first:first+count]
            assert len(part)==count
            report['patterns'].append(dict(instrument=instrument,code=i+1,section=section,genre=genre,subtracks=count,first_track=first,
                end_ticks=[p[-1][0] for p in part],
                channels=sorted(set(e[1]&15 for p in part for e in p if 128<=e[1]<240)),
                event_sha256=sha(json.dumps(part).encode())))
        assert first+count==len(tracks)
    path='/tpa/user/music/MusicDJ demo.mid';data=(EXTRACT/'original-fs'/path.lstrip('/')).read_bytes()
    assert sha(data)==originals[path]['sha256'];cs=list(chunks(data));sem=next(b for k,b in cs if k==b'SEM1')
    parts=sem.split(b'\xff');assert len(parts)==5
    assert all(len(p)==22 for p in parts[:4])
    report['demo']=dict(path=path,bytes=len(data),sha256=sha(data),sem1_hex=sem.hex(),
        rows=[[list(p[i:i+2]) for i in range(0,len(p),2)] for p in parts[:4]],unresolved_trailer=parts[4].hex(),
        tracks=[dict(end_tick=events(b)[-1][0],events=len(events(b))) for k,b in cs if k==b'MTrk'])
    if opt.icons:
        sys.path.insert(0,str(ROOT/'android-launcher/fidelity/editor-firmware-study'))
        from search_bank import decode,search,np,Image,ASSETS
        rows=[]
        for row in json.loads((ASSETS/'bank/provenance.json').read_text())['records']:
            raw=(ASSETS/'bank'/f"{row['id']}.icn").read_bytes();assert sha(raw)==row['sha256']
            rows.append(dict(row,rgba=decode(raw)))
        cases=[('composer','artifacts/native-offline-exhaustive/editors-followup-a/step-447.png',
                [('drums',[0,90,48,135]),('bass',[0,136,48,177]),('chords',[0,180,48,218]),('accents',[0,220,48,264]),('blocks',[48,104,173,125]),('cursor',[46,250,176,265])]),
               ('picker','artifacts/native-offline-exhaustive/editors-followup-a/step-357.png',[('context',[15,45,46,80]),('dot',[18,120,43,146])])]
        report['icons']=[]
        for name,path,regions in cases:
            frame=np.asarray(Image.open(ROOT/path).convert('RGB')).astype(np.int32)
            for kind,roi in regions:
                found=search(frame,roi,rows)
                print(name,kind,found[:2],flush=True)
                report['icons'].append(dict(screen=name,kind=kind,path=path,capture_sha256=sha((ROOT/path).read_bytes()),best=found[:5]))
    (OUT/'study.json').write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps({'banks':report['banks'],'patterns':len(report['patterns']),'demo':report['demo']}))

if __name__=='__main__':main()
