"""Compile AcceptLabels against API 35 and check the original six LNG packs on the host."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    ui = src / "dev/k770/nativeui"
    labels = ui / "phone/AcceptLabels.java"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d",
                        Path(work) / "production", labels], check=True)
        print("PASS AcceptLabels against Android API 35 with Java 8", flush=True)
        subprocess.run([*compiler, "-Xlint:all", "-d", host, labels, ui / "OriginalLanguage.java",
                        here.parent / "command-label-tests/SonyUi.java", here / "AcceptLabelsTest.java"],
                       check=True)
        subprocess.run(["java", "-ea", "-cp", host, "dev.k770.nativeui.phone.AcceptLabelsTest",
                        src.parent / "assets/sony/fs/tpa/preset/system/language"], check=True)


if __name__ == "__main__":
    main()
