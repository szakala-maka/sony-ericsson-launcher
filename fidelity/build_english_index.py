"""Index proven original LNG slots without copying replacement display strings."""
import hashlib
import json
from pathlib import Path
import struct

ROOT=Path(__file__).resolve().parents[2]


def main():
    source=json.loads((ROOT/'artifacts/android-launcher/resource-linker/linked-v2/language-en.json').read_text(encoding='utf-8'))
    rows=[]
    for row in source['rows']:
        value=0
        for (unit,) in struct.iter_unpack('<H',row['text'].encode('utf-16-le',errors='surrogatepass')):
            value=(31*value+unit)&0xffffffff
        rows.append((value,row['id']))
    rows.sort();data=b''.join(struct.pack('<II',*row) for row in rows)
    digest=hashlib.sha256(data).hexdigest()
    if len(rows)!=8898 or digest!='65fb24c42adc7d6c106d5605115007c3cb1e003c57f6841ce8bcf2dd3429adf9':
        raise ValueError('Original English slot corpus changed')
    output=ROOT/'android-launcher/native-shell/src/main/assets/sony/english/slots.tbl'
    output.parent.mkdir(parents=True,exist_ok=True)
    if output.exists() and output.read_bytes()!=data:raise FileExistsError(output)
    if not output.exists():output.write_bytes(data)
    print('PASS 8898 original English hash/slot pairs; runtime rechecks exact compressed text')


if __name__=='__main__':main()
