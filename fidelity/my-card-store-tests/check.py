"""Compile the real store and codec against API 35, then exercise synthetic files on the JDK."""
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
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production,
                        phone / "MyCardStore.java", phone / "VCardCodec.java"], check=True)
        print("PASS MyCardStore against Android API 35", flush=True)
        subprocess.run([*compiler, "-cp", os.pathsep.join(map(str, (production, android))),
                        "-d", host, here / "host/Context.java",
                        here.parent / "accept-store-tests/host/AtomicFile.java",
                        here / "MyCardStoreTest.java"], check=True)
        subprocess.run(["java", "-ea", "-Xmx64m", "-cp", os.pathsep.join(map(str, (host, production))),
                        "dev.k770.nativeui.phone.MyCardStoreTest", work], check=True)


if __name__ == "__main__":
    main()
