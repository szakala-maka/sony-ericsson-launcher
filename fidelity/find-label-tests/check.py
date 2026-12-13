"""Run the Find label checks with Java 8 compatibility and no Android device."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    ui = src / "dev/k770/nativeui"
    labels = ui / "files/FindLabels.java"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    sources = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-sourcepath", sources,
                        "-d", Path(work) / "production", labels], check=True)
        print("PASS FindLabels against SonyUi and Android API 35", flush=True)
        subprocess.run([*compiler, "-Xlint:all", "-d", host, labels, ui / "OriginalLanguage.java",
                        here / "SonyUi.java", here / "FindLabelsTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", host, "dev.k770.nativeui.files.FindLabelsTest",
                        src.parent / "assets/sony/fs/tpa/preset/system/language"], check=True)


if __name__ == "__main__":
    main()
