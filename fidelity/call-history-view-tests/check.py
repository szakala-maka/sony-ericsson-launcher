"""Compile the real renderer first, then exercise it on a recording host canvas."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
view = ui / "phone/CallHistoryView.java"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"

with tempfile.TemporaryDirectory(dir=here) as work:
    production = Path(work) / "production"
    host = Path(work) / "host"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production,
                    view], check=True)
    print("PASS CallHistoryView against Android API 35", flush=True)
    # Recompile the same renderer with drawing and time doubles. Keep the actual
    # PhoneData.Recent, MenuMotion and resource parsers from the first compilation.
    cp = os.pathsep.join(map(str, (production, android)))
    subprocess.run([*compiler, "-cp", cp, "-d", host, view, here / "CallHistoryViewTest.java",
                    *sorted((here / "host").glob("*.java"))], check=True)
    subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                    "dev.k770.nativeui.phone.CallHistoryViewTest", src.parent / "assets/sony"],
                   check=True)
