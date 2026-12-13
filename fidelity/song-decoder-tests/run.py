"""Compile against SDK 35 and run the production PCM path on the host JVM."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
source = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/media/SongDecoder.java"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"

with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                    "-cp", android, "-d", out, source, here / "SongDecoderTest.java"], check=True)
    subprocess.run(["java", "-ea", "-Xmx32m", "-cp", os.pathsep.join([out, str(android)]),
                    "dev.k770.nativeui.media.SongDecoderTest"], check=True)
