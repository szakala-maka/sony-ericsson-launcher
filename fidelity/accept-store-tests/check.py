"""Compile the production store against API 35 and run synthetic Java 8 host checks."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    phone = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/phone"
    atomic_file = here / "host/AtomicFile.java"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", production,
                        phone / "AcceptStore.java"], check=True)
        print("PASS AcceptStore against Android API 35", flush=True)
        cp = os.pathsep.join(map(str, (production, android)))
        subprocess.run([*compiler, "-cp", cp, "-d", host, atomic_file,
                        here / "AcceptStoreTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                        "dev.k770.nativeui.phone.AcceptStoreTest", work], check=True)


if __name__ == "__main__":
    main()
