"""Compile the view against API 35, then record its SonyUi calls on the host."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
view = src / "dev/k770/nativeui/phone/VideoCallView.java"
android = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]) / "platforms/android-35/android.jar"
frames = launcher.parent / "artifacts"

with tempfile.TemporaryDirectory(dir=here) as work:
    production = Path(work) / "production"
    host = Path(work) / "host"
    javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
    sources = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*javac, "-cp", android, "-sourcepath", sources, "-d", production, view],
                   check=True)
    print("PASS VideoCallView against Android API 35 with Java 8", flush=True)
    cp = os.pathsep.join(map(str, (production, android)))
    subprocess.run([*javac, "-cp", cp, "-d", host, view, *sorted(here.glob("*.java"))],
                   check=True)
    subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", str(host) + os.pathsep + cp,
                    "dev.k770.nativeui.phone.VideoCallViewTest", src.parent / "assets/sony", frames],
                   check=True)
