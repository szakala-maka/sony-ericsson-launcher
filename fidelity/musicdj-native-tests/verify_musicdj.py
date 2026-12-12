"""Focused Java8 domain checks, controller spies and API35 javac. No Gradle/device/Git."""
from pathlib import Path
import os, shutil, subprocess, tempfile
HERE=Path(__file__).resolve().parent
ROOT=HERE.parents[2]
JAVA=ROOT/'android-launcher/native-shell/src/main/java'
OWN=JAVA/'dev/k770/nativeui/musicdj'
OUT=ROOT/'artifacts/android-launcher/musicdj-study'
ASSETS=ROOT/'android-launcher/native-shell/src/main/assets'

def run(args):subprocess.run(list(map(str,args)),check=True)

def main():
    java=shutil.which('java');javac=shutil.which('javac')
    if not java or not javac:raise RuntimeError('Existing Java17 runtime required')
    OUT.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(prefix='checks-',dir=OUT) as temporary:
        temp=Path(temporary);domain=temp/'domain';domain.mkdir()
        run([javac,'--release','8','-encoding','UTF-8','-Xlint:all','-d',domain,*[p for p in sorted(OWN.glob('*.java')) if p.name!='SonyMusicDjApp.java'],HERE/'MusicDomainTest.java'])
        run([java,'-cp',domain,'dev.k770.nativeui.musicdj.MusicDomainTest',ASSETS,OUT])
        android=Path(os.environ.get('ANDROID_SDK_ROOT') or os.environ.get('ANDROID_HOME') or str(Path.home()/'AppData/Local/Android/Sdk'))/'platforms/android-35/android.jar'
        if not android.is_file():raise RuntimeError('Installed API35 android.jar required')
        api=temp/'api';api.mkdir()
        run([javac,'-encoding','UTF-8','-source','8','-target','8','-Xlint:all','-classpath',android,'-d',api,HERE/'host-stubs/dev/k770/nativeui/SonyUi.java',JAVA/'dev/k770/nativeui/SonyApp.java',JAVA/'dev/k770/nativeui/SonyEditor.java',*sorted(OWN.glob('*.java'))])
        print('PASS all production MusicDJ sources against actual Android API35 and actual SonyApp/SonyEditor; shared SonyUi interface spy',flush=True)
        stubs=sorted((HERE/'host-stubs').rglob('*.java'))
        if (HERE/'MusicControllerTest.java').is_file():
            host=temp/'host';host.mkdir()
            run([javac,'--release','8','-encoding','UTF-8','-Xlint:all','-classpath',domain,'-d',host,*stubs,JAVA/'dev/k770/nativeui/SonyApp.java',JAVA/'dev/k770/nativeui/SonyEditor.java',OWN/'SonyMusicDjApp.java',HERE/'MusicControllerTest.java'])
            run([java,'-cp',os.pathsep.join(map(str,(host,domain))),'dev.k770.nativeui.musicdj.MusicControllerTest',ASSETS,OUT])
    print('PASS focused outputs cleaned; study evidence retained only in assigned artifact path',flush=True)

if __name__=='__main__':main()
