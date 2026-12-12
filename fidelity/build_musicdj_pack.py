"""Package exact original MusicDJ data from the verified factory extraction.

No generated musical patterns or executable firmware. The original source
inventory and existing global resource provenance are never modified.
"""
from pathlib import Path
import argparse,hashlib,json

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('project_root',type=Path)
    args=parser.parse_args();root=args.project_root.resolve(strict=True)
    export=root/'artifacts/android-launcher/fidelity-resources/extracted-v3'
    inventory=json.loads((export/'inventory.json').read_text(encoding='utf-8'))
    approved={r['path']:r for r in inventory['output_files']}
    target=root/'android-launcher/native-shell/src/main/assets/sony'
    paths=['tpa/preset/system/multimedia/midi/'+name+'.mid' for name in ('drums','bass','comp','acc')]
    paths.append('tpa/user/music/MusicDJ demo.mid');records=[]
    for phone in paths:
        source_name='original-fs/'+phone;source=export/source_name;dest=target/'fs'/phone
        assert source.resolve().is_relative_to(export.resolve()) and not source.is_symlink()
        raw=source.read_bytes();sha=hashlib.sha256(raw).hexdigest();record=approved[source_name]
        if record['bytes']!=len(raw) or record['sha256']!=sha:raise ValueError('Original source changed: '+phone)
        if dest.exists() and dest.read_bytes()!=raw:raise FileExistsError('Refusing to overwrite changed resource: '+str(dest))
        dest.parent.mkdir(parents=True,exist_ok=True)
        if not dest.exists():dest.write_bytes(raw)
        records.append(dict(path='fs/'+phone,original_export_path=source_name,bytes=len(raw),sha256=sha))
    provenance=dict(kind='original-factory-MusicDJ-data',source_inventory_sha256=hashlib.sha256((export/'inventory.json').read_bytes()).hexdigest(),resources=records,contains_firmware_executable=False,contains_generated_patterns=False)
    out=target/'musicdj/provenance.json';out.parent.mkdir(exist_ok=True)
    encoded=(json.dumps(provenance,indent=2)+'\n').encode()
    if out.exists() and out.read_bytes()!=encoded:raise FileExistsError('MusicDJ provenance changed; review before repinning')
    if not out.exists():out.write_bytes(encoded)
    print(json.dumps(dict(resources=len(records),bytes=sum(r['bytes'] for r in records),sha256=hashlib.sha256(encoded).hexdigest())))

if __name__=='__main__':main()
