"""Offline LCD comparison for FileManager. Requires research captures and native-scale device exports."""
import json
import sys
from pathlib import Path

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/"editor-firmware-study"))
from search_bank import ASSETS, Image, decode, np, quant


def compare(originals, exports):
    def image(p):
        with Image.open(p) as im:
            assert im.size == (240,320)
            return np.asarray(im.convert("RGB"))

    def app(label):
        return image(exports / ("files-" + label + ".png"))

    results={}
    for key,label,source,tab in [("all","root","root",0),("phone","phonefixture","phone",2),
                                 ("empty","cardmissing","card",1)]:
        native=image(originals/(source+".png"))
        android=quant(app(label))
        bounds=[]
        for i in range(3):
            current=i==tab
            bounds.append((59963+2*i+int(not current), max(0,48*i-11)+2 if current else 48*i+2,30))
        if tab==1:
            bounds.append((60939,22,116))
        else:
            bounds.extend((icon,4,100+31*i) for i,icon in enumerate([58928,58940,59954,58935,60018,59906]))
        rows=[]
        for icon,x,y in bounds:
            a=decode((ASSETS/"bank"/f"{icon}.icn").read_bytes())
            h,w=a.shape[:2]
            mask=a[:,:,3]==255
            expected=quant(a[mask,:3][:,::-1])
            android_diff=(android[y:y+h,x:x+w][mask]!=expected).any(1)
            native_diff=(native[y:y+h,x:x+w][mask]!=expected).any(1)
            assert np.array_equal(android_diff,native_diff), (label,icon)
            rows.append([icon,int(mask.sum()),int(android_diff.sum()),int(native_diff.sum())])
        results[key]=dict(icons=rows,differences=int((native[28:290]!=android[28:290]).any(2).sum()),pixels=62880)
    for name,n in [("reveal",12),("pop",7),("tab",8),("load",10),("animate",15)]:
        frames=[app(name+str(i)) for i in range(n)]
        distinct=len({frame.tobytes() for frame in frames})
        assert distinct>=min(n,5),name
        results[name]=[distinct,n]
    return results


if __name__=="__main__":
    print(json.dumps(compare(Path(sys.argv[1]),Path(sys.argv[2]))))
