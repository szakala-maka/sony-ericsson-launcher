"""Compile against API 35, then run the vCard suite on the host JDK."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    phone = src / "dev/k770/nativeui/phone"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    with tempfile.TemporaryDirectory(dir=here) as work:
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8",
                        "-cp", android, "-sourcepath", sourcepath, "-d", work,
                        phone / "VCardCodec.java", here / "VCardCodecTest.java"], check=True)
        subprocess.run(["java", "-ea", "-Xmx64m", "-cp", work,
                        "dev.k770.nativeui.phone.VCardCodecTest"], check=True)


if __name__ == "__main__":
    main()
