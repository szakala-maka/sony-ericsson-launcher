"""Check the real Android API, then run with recording host drawing methods."""
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
LAUNCHER = HERE.parents[1]
SRC = LAUNCHER / "native-shell/src/main/java"
UI = SRC / "dev/k770/nativeui"
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
ANDROID = SDK / "platforms/android-35/android.jar"
ORACLE = LAUNCHER.parent / "artifacts/native-offline-exhaustive/pim-followup-01"


def main():
    with tempfile.TemporaryDirectory(dir=HERE) as temp:
        production = Path(temp) / "production"
        host = Path(temp) / "host"
        compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
        files = [UI / "phone" / name for name in ("ContactLabels.java", "ContactFieldView.java")]
        sources = os.pathsep.join(map(str, (SRC, LAUNCHER / "app/src/main/java")))
        subprocess.run([*compiler, "-cp", ANDROID, "-sourcepath", sources,
                        "-d", production, *files], check=True)
        print("PASS ContactLabels and ContactFieldView against API 35", flush=True)
        cp = os.pathsep.join(map(str, (production, ANDROID)))
        subprocess.run([*compiler, "-cp", cp, "-d", host, *files,
                        *sorted(HERE.glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                        "dev.k770.nativeui.phone.ContactFieldTest", SRC.parent / "assets/sony",
                        ORACLE], check=True)


if __name__ == "__main__":
    main()
