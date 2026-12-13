"""Compile against the launcher and exercise the real Sony packs without a device."""
import os
from pathlib import Path
import subprocess
import tempfile


here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
labels = ui / "media/TrackSearchLabels.java"
packs = src.parent / "assets/sony/fs/tpa/preset/system/language"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
sources = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
javac = ["javac", "--release", "8", "-encoding", "UTF-8"]

with tempfile.TemporaryDirectory(dir=here) as work:
    host = Path(work) / "host"
    subprocess.run([*javac, "-cp", android, "-sourcepath", sources,
                    "-d", Path(work) / "production", labels], check=True)
    print("PASS TrackSearchLabels with SonyUi and API 35", flush=True)
    subprocess.run([*javac, "-Xlint:all", "-d", host, labels, ui / "OriginalLanguage.java",
                    here / "SonyUi.java", here / "TrackSearchLabelsTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", host,
                    "dev.k770.nativeui.media.TrackSearchLabelsTest", packs], check=True)
