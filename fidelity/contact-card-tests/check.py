"""Compile the production store against API 35, then run it with a fake resolver."""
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
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
        subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production,
                        phone / "ContactCard.java", phone / "ContactCardStore.java"], check=True)
        print("PASS ContactCard and ContactCardStore against Android API 35", flush=True)
        cp = os.pathsep.join(map(str, (production, android)))
        subprocess.run([*compiler, "-cp", cp, "-d", host, here / "ContactCardTest.java",
                        *sorted((here / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                        "dev.k770.nativeui.phone.ContactCardTest"], check=True)


if __name__ == "__main__":
    main()
