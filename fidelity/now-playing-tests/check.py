"""Compile the real player view against API 35 and run its JDK 17 LCD tests."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
view = src / "dev/k770/nativeui/media/NowPlayingView.java"
android = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]) / "platforms/android-35/android.jar"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--lcd", action="store_true", help="Require private original firmware captures")
args = parser.parse_args()
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory(dir=here) as work:
    production, host = Path(work) / "production", Path(work) / "host"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production, view], check=True)
    print("PASS NowPlayingView against API 35", flush=True)
    subprocess.run([*compiler, "-cp", production, "-d", host, view, view.with_name("MusicLabels.java"),
                    *sorted((here / "host").glob("*.java"))],
                   check=True)
    refs = launcher.parent / "artifacts/native-offline-exhaustive"
    subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", os.pathsep.join(map(str, (host, production))),
                    "dev.k770.nativeui.media.NowPlayingTest", src.parent / "assets/sony",
                    *([refs] if args.lcd else [])], check=True)
