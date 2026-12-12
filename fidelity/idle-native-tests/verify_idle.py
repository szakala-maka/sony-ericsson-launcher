"""Run Display host checks. Optional SDK compilation requires the local API 35 platform."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
MAIN = HERE.parents[1] / "native-shell/src/main"
SRC = MAIN / "java/dev/k770/nativeui"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api35", action="store_true")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="idle-check-") as temp:
        javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-d", temp]
        subprocess.run([*javac, SRC / "idle/IdleStandby.java", SRC / "idle/IdleLabel.java", HERE / "IdleTest.java",
                        *[SRC / f"Original{name}.java" for name in ("Language", "Gif", "Icon", "Png")]], check=True)
        subprocess.run(["java", "-cp", temp, "dev.k770.nativeui.idle.IdleTest", MAIN / "assets/sony"], check=True)
        if args.api35:
            sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
            subprocess.run([*javac, "-classpath", sdk / "platforms/android-35/android.jar",
                            "-sourcepath", MAIN / "java", *sorted((SRC / "idle").glob("*.java"))], check=True)
            print("PASS SonyIdleApp and dependencies compiled against Android API 35")


if __name__ == "__main__":
    main()
