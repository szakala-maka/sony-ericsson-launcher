"""Independent source replay plus bounded execution of the pure symbol hash only.

No phone boot, global RAM, files, peripherals, or guest state is supplied.
Only original 92-byte hash routine, explicit UTF16 input, private scratch stack,
and a stopping address are mapped. All instructions and data accesses bounded.
"""
import argparse,json,struct,sys,hashlib
from pathlib import Path
sys.dont_write_bytecode=True
from link_resources import ROOT,ALLOWED,EXTRACT,load_firmware,load_semcfs,MAIN,FS,MAIN_SHA,FS_SHA,decode_lng,symbol_hash,descriptor,resolve,need,sha
from icon_bank import read_bank,decode_record,validate_png
from unicorn import Uc,UC_ARCH_ARM,UC_MODE_THUMB,UC_PROT_READ,UC_PROT_WRITE,UC_PROT_EXEC,UC_HOOK_CODE,UC_HOOK_MEM_READ,UC_HOOK_MEM_WRITE
from unicorn.arm_const import UC_ARM_REG_R0,UC_ARM_REG_R1,UC_ARM_REG_SP,UC_ARM_REG_LR,UC_ARM_REG_R2,UC_ARM_REG_R3,UC_ARM_REG_R4,UC_ARM_REG_R5
def original_hash(f):
    lo,hi=0x454d6c84,0x454d6ce0;input_base=0x21000000;stack=0x20000000;stop=0x30000000
    u=Uc(UC_ARCH_ARM,UC_MODE_THUMB);u.mem_map(lo&~4095,4096,UC_PROT_READ|UC_PROT_EXEC);u.mem_write(lo,f.read(lo,hi-lo))
    u.mem_map(input_base,4096,UC_PROT_READ|UC_PROT_WRITE);u.mem_map(stack,4096,UC_PROT_READ|UC_PROT_WRITE)
    u.mem_map(stop,4096,UC_PROT_READ|UC_PROT_EXEC)
    state={'input_end':input_base,'instructions':0}
    def code(uc,a,size,_):
        need(lo<=a and a+size<=hi,'hash escaped original function');state['instructions']+=1
    def memory(uc,access,a,size,value,_):
        need((input_base<=a and a+size<=state['input_end']) or (stack+4000<=a and a+size<=stack+4096),'hash data access escaped bounded input/stack')
        if access==17:need(stack+4000<=a and a+size<=stack+4096,'hash wrote outside scratch stack')
    u.hook_add(UC_HOOK_CODE,code);u.hook_add(UC_HOOK_MEM_READ|UC_HOOK_MEM_WRITE,memory)
    def run(s,count=None):
        encoded=s.encode('utf-16le')+b'\0\0';need(len(encoded)<=4096,'test input too large')
        state['input_end']=input_base+len(encoded);u.mem_write(input_base,encoded)
        for r in [UC_ARM_REG_R2,UC_ARM_REG_R3,UC_ARM_REG_R4,UC_ARM_REG_R5]:u.reg_write(r,0)
        u.reg_write(UC_ARM_REG_SP,stack+4096);u.reg_write(UC_ARM_REG_LR,stop|1)
        u.reg_write(UC_ARM_REG_R0,input_base);u.reg_write(UC_ARM_REG_R1,len(s) if count is None else count)
        u.emu_start(lo|1,stop,count=100000);need(u.reg_read(UC_ARM_REG_SP)==stack+4096,'hash stack not balanced')
        return u.reg_read(UC_ARM_REG_R0)
    return run,state
def verify(path):
    need(path.resolve().is_relative_to(ALLOWED.resolve()),'receipt outside owned artifacts')
    summary=json.loads((path/'summary.json').read_text());links=json.loads((path/'menu-links.json').read_text())
    f=load_firmware(ROOT/MAIN);fsimage=load_firmware(ROOT/FS)
    need(f.sha256==MAIN_SHA and fsimage.sha256==FS_SHA,'source changed');fs=load_semcfs(fsimage)
    run,state=original_hash(f);tests=[]
    tables={'icons':descriptor(f,0x458bc36c),'labels':descriptor(f,0x458f4f94)}
    for kind in ['icons','labels']:
        for row in links[kind]:
            s=row['symbol'];need(run(s)==symbol_hash(s)==row['hash'],'original hash mismatch')
            i,a,_=resolve(s,tables[kind]);need((i,a)==(row['id'],row['table_record_address']),'source table mismatch')
        tests.append(dict(name=f'{kind}: original hash and original table replay',count=len(links[kind]),status='pass'))
    samples=['','_','0123456789','ABCDEFGHIJKLMNOPQRSTUVWXYZ','abcdefghijklmnopqrstuvwxyz','aA_Aa','!@#$%^&*()','A'*128]
    for s in samples:
        need(run(s)==symbol_hash(s),'hash alphabet/control mismatch')
        for count in [0,len(s)//2,len(s)]:need(run(s,count)==symbol_hash(s[:count]),'bounded hash length mismatch')
    tests.append(dict(name='original hash alphabet and length controls',count=len(samples)*4,status='pass'))
    for la in summary['languages']:
        b=fs.read_file(f'/tpa/preset/system/language/{la}.lng');decoded=decode_lng(b);exported=json.loads((path/f'language-{la}.json').read_text())
        need(decoded['rows']==exported['rows'] and sha(b)==exported['sha256'],'language replay mismatch')
        tests.append(dict(name=f'{la}: all rows and boundaries from original FS',count=len(decoded['rows']),status='pass'))
    en=json.loads((path/'language-en.json').read_text())['rows']
    for r in links['labels']:need(r['english']==en[r['id']]['text'],'label mismatch')
    bankinfo,rows=read_bank(f);exported=json.loads((path/'icon-bank.json').read_text());byid={r['id']:r for r in rows}
    need(bankinfo['sha256']==exported['sha256'],'icon bank hash mismatch'); decoded_count=0
    for row in exported['records']:
        actual=byid[row['id']];need(actual['sha256']==row['sha256'] and actual['address']==row['address'],'bank record mismatch')
        rec=(path/'original-icon-records'/f'{row["id"]}.bin').read_bytes();need(rec==actual['record'],'original record export mismatch')
        if row['image'].get('status')=='undecoded':continue
        image=decode_record(rec);png=(path/row['image']['path']).read_bytes()
        need(png==image['png'] and sha(png)==row['image']['sha256'],'decoded PNG mismatch');decoded_count+=1
    for r in links['icons']:need(r['image_address']==byid[r['id']]['address'] and (path/r['image_path']).is_file(),'menu bitmap mapping mismatch')
    tests.append(dict(name='original bank records, indexed addresses, and decoded PNG replay',count=len(rows),decoded=decoded_count,status='pass'))
    bads=[];lng=fs.read_file('/tpa/preset/system/language/en.lng')
    for name,b in [('truncated header',lng[:32]),('truncated body',lng[:-1]),('bad section offset',lng[:9]+struct.pack('<I',0xffffffff)+lng[13:])]:
        try:decode_lng(b)
        except ValueError:bads.append(name)
        else:raise ValueError(f'negative control accepted: {name}')
    rec=byid[60053]['record']
    for name,b in [('truncated zlib',rec[:-1]),('trailing zlib',rec+b'\0'),('bad marker',rec[:11]+b'!'+rec[12:]),('bad image dimensions',rec[:1]+b'\xff\xff'+rec[3:])]:
        try:decode_record(b)
        except (ValueError,__import__('zlib').error):bads.append(name)
        else:raise ValueError(f'negative control accepted: {name}')
    tests.append(dict(name='malformed source refusal controls',count=len(bads),controls=bads,status='pass'))
    result=dict(status='pass',tests=tests,hash_instruction_count=state['instructions'],original_execution='isolated pure hash routine only; explicit inputs and scratch stack; no globals or phone runtime',guest_sessions=0,source_files_unchanged=True)
    return result
if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('artifact_directory');p.add_argument('--save',action='store_true');a=p.parse_args();path=(ROOT/a.artifact_directory).resolve();r=verify(path)
    if a.save:
        with (path/'verification.json').open('x',encoding='utf-8') as h:json.dump(r,h,indent=2);h.write('\n')
    print(json.dumps(r,indent=2))
