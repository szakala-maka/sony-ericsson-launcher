"""Package exact, independently verified original icon records; no executable firmware."""
import hashlib
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def main():
    source = ROOT / 'artifacts/android-launcher/resource-linker/linked-v2'
    bank = json.loads((source / 'icon-bank.json').read_text(encoding='utf-8'))
    target = ROOT / 'android-launcher/native-shell/src/main/assets/sony/bank'
    target.mkdir(parents=True, exist_ok=True)
    records = []
    for row in bank['records']:
        data = (source / 'original-icon-records' / f"{row['id']}.bin").read_bytes()
        if len(data) != row['bytes'] or hashlib.sha256(data).hexdigest() != row['sha256']:
            raise ValueError(f"Source record changed: {row['id']}")
        output = target / f"{row['id']}.icn"
        if output.exists() and output.read_bytes() != data:
            raise FileExistsError(output)
        if not output.exists():
            output.write_bytes(data)
        records.append({k: row[k] for k in ('id', 'bytes', 'sha256', 'address')})
    manifest = {'kind': 'exact-original-icon-records', 'bank_sha256': bank['sha256'],
                'executable_firmware': False, 'records': records}
    encoded = (json.dumps(manifest, indent=2) + '\n').encode()
    output = target / 'provenance.json'
    if output.exists() and output.read_bytes() != encoded:
        raise FileExistsError(output)
    if not output.exists():
        output.write_bytes(encoded)
    print(f"PASS {len(records)} exact original icon records")


if __name__ == '__main__':
    main()
