"""Read-only original MAIN desktop investigation; writes only owned artifacts."""
from pathlib import Path
import hashlib, json, struct, sys, re
sys.dont_write_bytecode = True
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
from capstone import Cs,CS_ARCH_ARM,CS_MODE_THUMB
BASE=0x44000000
MAIN_SHA='86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52'
OUT=ROOT/'artifacts/android-launcher/fidelity-desktop'
def load():
    path=ROOT/'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn'
    assert hashlib.sha256(path.read_bytes()).hexdigest()==MAIN_SHA,'original MAIN pin mismatch'
    firmware=load_firmware(path)
    blob=bytearray(0x1e00000)
    for s in firmware.segments: blob[s.address-BASE:s.end_address-BASE]=s.data
    return bytes(blob)
def refs(blob,a):
    needle=struct.pack('<I',a); p=0; found=[]
    while True:
        p=blob.find(needle,p)
        if p<0:return found
        found.append(BASE+p);p+=1
def listing(blob,a,n):
    md=Cs(CS_ARCH_ARM,CS_MODE_THUMB); md.skipdata=True; lines=[]
    for i in md.disasm(blob[a-BASE:a-BASE+n],a):
        extra=''
        if i.mnemonic=='ldr' and '[pc, #' in i.op_str:
            imm=int(i.op_str.split('[pc, #')[1].split(']')[0],0)
            ptr=((i.address+4)&~3)+imm
            if BASE<=ptr<BASE+len(blob)-4:
                value=struct.unpack_from('<I',blob,ptr-BASE)[0]
                extra=f' ; [{ptr:08x}]={value:08x}'
                if BASE<=value<BASE+len(blob):
                    s=blob[value-BASE:value-BASE+120].split(b'\0')[0]
                    if len(s)>2 and all(32<=v<127 for v in s):extra+=' '+s.decode('ascii')
        lines.append(f'{i.address:08x} {i.bytes.hex():10} {i.mnemonic:8} {i.op_str}{extra}')
    return '\n'.join(lines)
def main():
    blob=load();OUT.mkdir(parents=True,exist_ok=True)
    if len(sys.argv)>1:
        data=listing(blob,int(sys.argv[1],0),int(sys.argv[2],0))
        if len(sys.argv)>3:
            path=OUT/sys.argv[3];assert path.parent==OUT
            path.write_text(data+'\n',encoding='utf-8');print(str(path))
        else:print(data)
        return
    strings=[]
    for m in re.finditer(rb'[ -~]{5,}\x00',blob):
        s=m.group()[:-1].decode('ascii')
        if any(t.lower() in s.lower() for t in ['DesktopTop','desktopgfx','desktop','MapToKeypad','MainMenu','IconGrid']):
            a=BASE+m.start();strings.append(dict(address=hex(a),text=s,word_refs=[hex(x) for x in refs(blob,a)]))
    for s in ['DesktopTopMenuGFX2','MapToKeypad','MainMenu','PlayNow','OperatorWebPage','DesktopCallListLink_Hook_Id','replace','next','E_22R']:
        needle=s.encode('utf-16le')+b'\0\0';p=blob.find(needle)
        if p>=0:
            a=BASE+p;strings.append(dict(address=hex(a),text=s,encoding='utf-16le',word_refs=[hex(x) for x in refs(blob,a)]))
    report=dict(source_sha256=hashlib.sha256((ROOT/'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn').read_bytes()).hexdigest(),strings=strings)
    (OUT/'main-strings.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
    print(json.dumps(report,indent=2))
if __name__=='__main__':main()
