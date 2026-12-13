"""Compile the production view against API 35, then run original LCD checks on the host."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
view = src / "dev/k770/nativeui/media/MusicLibraryView.java"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
lcd = launcher.parent / "artifacts/native-offline-exhaustive/files-recovery-a"
compiler = ["javac", "-J-Xmx256m", "--release", "8", "-encoding", "UTF-8"]

with tempfile.TemporaryDirectory() as work:
    production = Path(work) / "production"
    host = Path(work) / "host"
    subprocess.run([*compiler, "-cp", android, "-sourcepath", src, "-d", production, view],
                   check=True)
    print("PASS MusicLibraryView against Android API 35", flush=True)
    # Keep production MediaItem, language, theme, PNG and icon decoders.
    cp = os.pathsep.join(map(str, (production, android)))
    subprocess.run([*compiler, "-cp", cp, "-d", host, view, here / "MusicLibraryTest.java",
                    *sorted((here / "host").glob("*.java"))], check=True)
    subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", str(host) + os.pathsep + cp,
                    "dev.k770.nativeui.media.MusicLibraryTest", src.parent / "assets/sony", lcd],
                   check=True)
