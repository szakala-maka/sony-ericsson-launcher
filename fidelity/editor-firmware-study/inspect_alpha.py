"""Exploratory alpha-composition measurements, stdout only."""
from search_bank import *
import tarfile

def blend(a,b):
    alpha=a[...,3:4].astype(np.int32)
    return (a[...,:3].astype(np.int32)*alpha+b.astype(np.int32)*(255-alpha))//255

with tarfile.open(ASSETS/'custom/Theme_Sony Ericsson_6024.1.thm') as t:
    nav=np.asarray(Image.open(BytesIO(t.extractfile('navigation.png').read())).convert('RGBA'))
    inp=np.asarray(Image.open(BytesIO(t.extractfile('Input2.png').read())).convert('RGBA'))
base=nav[...,:3].astype(np.int32)
base[64:290]=blend(inp,base[64:290])
for path,rid,x,y in [
 ('artifacts/native-offline-apps/apps-interactive/66-note-editor.ppm',60206,10,80),
 ('artifacts/native-offline-apps/apps-interactive/07-contact-name-editor.ppm',60214,10,80),
 ('artifacts/native-offline-editors/first/105-alarm-text-baseline.ppm',60180,10,80),
 ('artifacts/native-offline-apps/apps-interactive/66-note-editor.ppm',60323,128,76),
 ('artifacts/native-offline-apps/apps-interactive/66-note-editor.ppm',60322,159,76),
 ('artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm',60504,18,90),
 ('artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm',60776,18,121),
 ('artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm',60748,18,122),
 ('artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm',60847,18,152),
 ('artifacts/android-launcher/fidelity-workflows-04/0012-lsk-write-new.ppm',60749,18,183)]:
    a=decode((ASSETS/'bank'/f'{rid}.icn').read_bytes()).copy()
    a[...,:3]=a[...,:3][...,::-1]
    h,w=a.shape[:2]; frame=np.asarray(Image.open(ROOT/path).convert('RGB')).astype(np.int32)
    b=base[y:y+h,x:x+w] if 'write-new' not in path else np.broadcast_to(frame[y:y+h,16:17],(h,w,3))
    visible=a[...,3]>0
    colors=quant(blend(a,b));delta=np.abs(colors-frame[y:y+h,x:x+w])
    print(rid,(x,y), dict(
      positive=int(visible.sum()),within8=int((delta.max(-1)[visible]<=8).sum()),mae=float(delta[visible].mean()),max_error=int(delta[visible].max()),
      full_box_bad=int((delta.max(-1)>8).sum())),flush=True)
