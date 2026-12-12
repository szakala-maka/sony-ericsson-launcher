"""Bounded unscaled-bank discovery for twelve visible palette pictograms."""
from search_bank import *
BASE='artifacts/native-offline-exhaustive/settings-finish-ui-reference-05/'
PUA=[(1,5,0xeea9),(1,6,0xeeb4),(2,0,0xeead),(2,1,0xeeb0),(2,2,0xeeb2),(2,3,0xeeb1),
     (2,4,0xeea5),(2,5,0xeeae),(2,6,0xeea8),(3,0,0xeeaf),(3,1,0xeea7),(3,2,0xeeab)]

def main():
    frame=np.asarray(Image.open(ROOT/(BASE+'sms-symbol-palette.png')).convert('RGB')).astype(np.int32)
    index=json.loads((PACK/'icon-bank.json').read_text());rows=[]
    for r in index['records']:
        raw=(ASSETS/'bank'/f"{r['id']}.icn").read_bytes();assert sha(raw)==r['sha256']
        rows.append(dict(r,rgba=decode(raw)))
    results=[]
    for r,c,cp in PUA:
        x,y=21+c*27,85+r*26
        roi=[x-1,y-1,x+29,y+29]
        best=search(frame,roi,rows)
        results.append(dict(row=r,column=c,codepoint=f'U+{cp:04X}',roi=roi,best=best))
        print(r,c,f'U+{cp:04X}',json.dumps(best[:3]),flush=True)
    report=dict(frame=BASE+'sms-symbol-palette.png',sha256=sha((ROOT/(BASE+'sms-symbol-palette.png')).read_bytes()),
        bank_manifest_sha256=sha((PACK/'icon-bank.json').read_bytes()),decoded=1900,
        unsupported=list(range(58689,58715)),results=results,
        scope='Unscaled AA bank source images fitting30x30 ROIs; BGR then floorRGB565 opaque source pixels; discovery only, no full glyph coverage claim.')
    (OUT/'symbol-palette-bank-search.json').write_text(json.dumps(report,indent=2)+'\n')

if __name__=='__main__':main()
