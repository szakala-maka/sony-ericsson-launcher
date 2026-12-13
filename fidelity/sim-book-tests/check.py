"""Compile the reader against API 35 and run that bytecode on synthetic SIM data."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    source = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/phone/SimBook.java"
    android = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]) / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", production, source], check=True)
        print("PASS SimBook against Android API 35", flush=True)
        subprocess.run([*compiler, "-cp", production, "-d", host, here / "SimBookTest.java",
                        *sorted((here / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-cp", os.pathsep.join(map(str, (host, production))),
                        "dev.k770.nativeui.phone.SimBookTest"], check=True, timeout=40)


if __name__ == "__main__":
    main()
