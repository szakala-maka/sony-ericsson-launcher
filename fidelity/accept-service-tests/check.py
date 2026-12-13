"""Check the real service and store bytecode against synthetic Telecom calls."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    phone = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/phone"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", production,
                        phone / "AcceptStore.java", phone / "AcceptCallService.java"], check=True)
        print("PASS AcceptCallService and AcceptStore against Android API 35", flush=True)
        subprocess.run([*compiler, "-cp", production, "-d", host,
                        here.parent / "accept-store-tests/host/AtomicFile.java",
                        *sorted((here / "host").glob("*.java")),
                        here / "AcceptCallServiceTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", os.pathsep.join(map(str, (host, production))),
                        "dev.k770.nativeui.phone.AcceptCallServiceTest", work], check=True, timeout=30)


if __name__ == "__main__":
    main()
