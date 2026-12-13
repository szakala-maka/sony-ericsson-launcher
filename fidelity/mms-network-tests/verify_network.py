"""Compile against the real SDK, then exercise that bytecode using local service doubles."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
reader = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/mms/MmsNetwork.java"
sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
jar = sdk / "platforms/android-35/android.jar"
if not jar.is_file():
    raise SystemExit(f"Android SDK platform 35 required at {jar}")

with tempfile.TemporaryDirectory(dir=here) as out:
    javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-Werror", "-d", out]
    subprocess.run([*javac, "-cp", jar, reader], check=True)
    print("PASS MmsNetwork API 35 compile", flush=True)
    cp = os.pathsep.join([out, str(jar)])
    subprocess.run([*javac, "-cp", cp, *sorted((here / "host-stubs").rglob("*.java")),
                    here / "MmsNetworkTest.java"], check=True)
    subprocess.run(["java", "-cp", cp, "dev.k770.nativeui.mms.MmsNetworkTest"], check=True)
