"""Check the real Android API, then execute the same bytecode with host-only doubles."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    provider = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/phone/VCardProvider.java"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", production, provider], check=True)
        print("PASS VCardProvider against Android API 35", flush=True)
        cp = os.pathsep.join(map(str, (production, android)))
        subprocess.run([*compiler, "-cp", cp, "-d", host, here / "VCardProviderTest.java",
                        *sorted((here / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                        "dev.k770.nativeui.phone.VCardProviderTest"], check=True, timeout=30)


if __name__ == "__main__":
    main()
