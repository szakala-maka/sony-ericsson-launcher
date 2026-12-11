"""Read-only bounded source explorer. Writes stdout only; no firmware execution."""
import sys, struct, re, json
from pathlib import Path
sys.dont_write_bytecode = True
ROOT=Path(__file__).resolve().parents[3]
sys.path.insert(0,str(ROOT))
from k770.firmware import load_firmware
from capstone import Cs,CS_ARCH_ARM,CS_MODE_THUMB,CS_MODE_ARM
f=load_firmware(ROOT/'K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn')
b=f.to_raw(); base=f.base_address
def hits(x):
    out=[]; i=b.find(x)
    while i>=0:
        out.append(base+i); i=b.find(x,i+1)
    return out
def string(a):
    off=a-base; end=b.find(b'\0',off,off+300)
    return b[off:end if end>=0 else off+100].decode('ascii','backslashreplace')
if len(sys.argv)>1 and sys.argv[1]=='dump':
    a=int(sys.argv[2],0); size=int(sys.argv[3],0)
    for off in range(a,a+size,16):
        d=f.read(off,min(16,a+size-off)); print(f'{off:08x} {d.hex(" ")} {d.decode("ascii","replace")}')
elif len(sys.argv)>1 and sys.argv[1]=='dis':
    a=int(sys.argv[2],0); size=int(sys.argv[3],0)
    md=Cs(CS_ARCH_ARM,CS_MODE_ARM if len(sys.argv)>4 and sys.argv[4]=='arm' else CS_MODE_THUMB)
    for ins in md.disasm(f.read(a,size),a): print(f'{ins.address:08x} {ins.bytes.hex():10} {ins.mnemonic:8} {ins.op_str}')
elif len(sys.argv)>1 and sys.argv[1]=='refs':
    for v in sys.argv[2:]:
        a=int(v,0); print(v, [hex(x) for x in hits(struct.pack('<I',a))]);
elif len(sys.argv)>1 and sys.argv[1]=='search':
    for n in sys.argv[2:]:
        out=hits(n.encode()); print(n,[(hex(x), string(x),[hex(a) for a in hits(struct.pack('<I',x))][:30]) for x in out[:80]])
else:
    inv=json.loads((ROOT/'artifacts/android-launcher/fidelity-resources/extracted-v3/inventory.json').read_text())
    for typ,ns in [('icons',[n['symbol'] for n in inv['menu']['icons']]),('text',[n['textid'] for n in inv['menu']['labels'] if 'textid' in n])]:
        ns=sorted(set(ns)); found={n:[hex(a) for a in hits(n.encode())] for n in ns}
        print(typ,len(ns),json.dumps(found,indent=2))
    for n in ['CEmpFormatsImage_imp.c','CIconImageFactory_imp.c','lng','textid','TextID','resource','Resource','Huffman','huffman','DESKTOP_']:
        out=hits(n.encode());print(n, len(out),[(hex(x),string(x)) for x in out[:40]])
    p=ROOT/'artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs/tpa/preset/system/language/en.lng'; d=p.read_bytes()
    print('en.lng',len(d),d[:96].hex(),struct.unpack_from('<6I',d,9))
