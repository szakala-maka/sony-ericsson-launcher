"""Compile TrackID against Android 35, then draw it headlessly with the packaged Sony resources."""
import os
from pathlib import Path
import subprocess
import tempfile


here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
view = ui / "media/TrackIdView.java"
graphics = here.parent / "now-playing-tests/host"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory(dir=here) as work:
    production, host = Path(work) / "production", Path(work) / "host"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", sdk / "platforms/android-35/android.jar",
                    "-sourcepath", sourcepath, "-d", production, view], check=True)
    print("PASS TrackIdView with production SonyUi and API 35", flush=True)
    subprocess.run([*compiler, "-Xlint:all", "-d", host, view, view.with_name("TrackIdLabels.java"),
                    ui / "OriginalLanguage.java", ui / "OriginalIcon.java", ui / "OriginalPng.java",
                    *(graphics / f"{name}.java" for name in ("Bitmap", "Canvas", "Paint", "Rect")),
                    here / "SonyUi.java", here / "TrackIdViewTest.java"], check=True)
    subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", host,
                    "dev.k770.nativeui.media.TrackIdViewTest", src.parent / "assets/sony"], check=True)
