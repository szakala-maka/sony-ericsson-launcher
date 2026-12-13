"""Compile the voice clip and MMS dependencies with API 35, then run on the host JVM."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
main = here.parents[1] / "native-shell/src/main"
mms = main / "java/dev/k770/nativeui/mms"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
sources = [mms / f"{name}.java" for name in
           ("VoiceClip", "MmsPicture", "MmsMessage", "MmsPdu", "StockMms")]
javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all"]

with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run([*javac, "-cp", android, "-d", out, *sources], check=True)
    subprocess.run([*javac, "-cp", out, "-d", out,
                    here.parent / "stock-mms-tests/AssetManager.java",
                    here / "VoiceClipTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", out, "dev.k770.nativeui.mms.VoiceClipTest",
                    main / "assets"], check=True)
