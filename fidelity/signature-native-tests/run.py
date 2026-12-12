"""Compile with Android APIs, then run key/lifecycle tests on the host JVM."""
from pathlib import Path
import os
import subprocess
import tempfile

here = Path(__file__).resolve().parent
src = here.parents[1] / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
stub = here.parent / "email-native-tests/stubs/android"
jar = Path(os.environ["ANDROID_HOME"]) / "platforms/android-35/android.jar"

with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "-encoding", "UTF-8", "-classpath", jar, "-sourcepath", src,
                    "-d", out, *sorted((ui / "signature").glob("*.java"))], check=True)
    host = Path(out) / "host"
    subprocess.run(["javac", "-encoding", "UTF-8", "-d", host,
                    stub / "os/Bundle.java", stub / "os/SystemClock.java",
                    stub / "content/Intent.java", stub / "graphics/Canvas.java",
                    ui / "SonyApp.java", ui / "SonyEditor.java",
                    ui / "signature/SignatureStore.java", ui / "signature/SonySignatureApp.java",
                    *sorted(here.glob("*.java"))], check=True)
    subprocess.run(["java", "-ea", "-cp", host, "dev.k770.nativeui.signature.SignatureTest"], check=True)
