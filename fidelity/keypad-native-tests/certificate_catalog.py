"""Reproduce the read-only public certificate metadata. No changes to any trust store."""
from pathlib import Path
import xml.etree.ElementTree as ET
import ssl, hashlib, json, tempfile, argparse, datetime, re
root=Path(__file__).resolve().parents[3]
src=root/'artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs/tpa/preset/default'
out=root/'android-launcher/native-shell/src/main/assets/sony/factory-ca.json'
names={'commonName':'CN','organizationalUnitName':'OU','organizationName':'O','countryName':'C','emailAddress':'E','localityName':'L','stateOrProvinceName':'ST'}
def dn(groups):
    return '\n'.join(names.get(field,field)+'='+value for group in reversed(groups) for field,value in group)
def stamp(value):
    return datetime.datetime.fromtimestamp(ssl.cert_time_to_seconds(value),datetime.timezone.utc).isoformat()
def catalog():
    xml=(src/'default.xml').read_bytes()
    security=re.search(b'<security>.*?</security>',xml,re.S)[0]
    records=[]
    for e in ET.fromstring(security).findall('certificate'):
        f=e.findtext('datafile')
        assert Path(f).name==f and f.endswith(('.cer','.crt'))
        raw=(src/f).read_bytes()
        der=ssl.PEM_cert_to_DER_cert(raw.decode('ascii')) if raw.startswith(b'-----BEGIN CERTIFICATE-----') else raw
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'public.pem'
            p.write_text(ssl.DER_cert_to_PEM_cert(der),encoding='ascii')
            x=ssl._ssl._test_decode_cert(str(p))
        records.append(dict(name=e.findtext('name'),storage=e.findtext('storage'),file=f,
            subject=dn(x['subject']),issuer=dn(x['issuer']),start=stamp(x['notBefore']),end=stamp(x['notAfter']),
            version=x['version'],serial=x['serialNumber'],sha1=hashlib.sha1(der).hexdigest().upper(),
            sha256=hashlib.sha256(der).hexdigest().upper(),source=hashlib.sha256(raw).hexdigest()))
    assert len(records)==12 and sum(x['storage']=='trusted' for x in records)==8
    assert records[0]['sha1'].startswith('8C3B707245F3EAF2885D94C65ECB6B67')
    return json.dumps(records,indent=2).encode()+b'\n'
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('--write',action='store_true')
    data=catalog()
    if parser.parse_args().write:out.write_bytes(data)
    assert out.read_bytes()==data
    print('PASS 8 trusted and 4 Java public certificate records')
