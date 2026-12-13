"""Check the real Android API, then run the same panel with host-only doubles."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
panel = src / "dev/k770/nativeui/phone/UssdPanel.java"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"

with tempfile.TemporaryDirectory(dir=here) as work:
    production = Path(work) / "production"
    host = Path(work) / "host"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production,
                    panel], check=True)
    print("PASS UssdPanel against Android API 35", flush=True)
    cp = os.pathsep.join(map(str, (production, android)))
    subprocess.run([*compiler, "-cp", cp, "-d", host, panel, here / "UssdPanelTest.java",
                    *sorted((here / "host").glob("*.java"))], check=True)
    subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                    "dev.k770.nativeui.phone.UssdPanelTest"], check=True)
