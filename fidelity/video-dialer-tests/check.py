"""Compile the production class once against API 35, then run that bytecode on host doubles."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
source = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/phone/VideoDialer.java"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
jar = sdk / "platforms/android-35/android.jar"
if not jar.is_file():
    raise SystemExit(f"Android SDK platform 35 required at {jar}")

with tempfile.TemporaryDirectory(dir=here) as out:
    javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-Werror", "-d", out]
    subprocess.run([*javac, "-cp", jar, source], check=True)
    print("PASS VideoDialer API 35 compile (Java 8)", flush=True)
    subprocess.run([*javac, "-cp", os.pathsep.join((out, str(jar))),
                    *sorted((here / "host").glob("*.java")), here / "VideoDialerTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", out, "dev.k770.nativeui.phone.VideoDialerTest"], check=True)
