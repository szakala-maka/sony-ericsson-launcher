"""Run file panel tests without Gradle, an emulator or build outputs in the checkout."""
from pathlib import Path
import os
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
MAIN = ROOT / "android-launcher/native-shell/src/main"
UI = MAIN / "java/dev/k770/nativeui"
FILES = [UI / "files" / f"FileOptions{name}.java" for name in ("Labels", "View")]
CAPTURES = ROOT / "artifacts/native-offline-exhaustive/files-final-b"


def main():
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
               or Path.home() / "AppData/Local/Android/Sdk")
    android = sdk / "platforms/android-35/android.jar"
    with tempfile.TemporaryDirectory() as tmp:
        host, api = Path(tmp) / "host", Path(tmp) / "api"
        originals = [UI / f"Original{name}.java" for name in ("Language", "Theme", "Png", "Icon")]
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                        "-d", host, *originals, *FILES, HERE.parent / "music-more-tests/Canvas.java",
                        *sorted(HERE.glob("*.java"))], check=True)
        subprocess.run(["java", "-Djava.awt.headless=true", "-cp", host,
                        "dev.k770.nativeui.files.FileOptionsTest", MAIN / "assets/sony", CAPTURES],
                       check=True)
        if not android.is_file():
            raise FileNotFoundError(android)
        subprocess.run(["javac", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                        "-classpath", android, "-sourcepath", MAIN / "java", "-d", api,
                        *FILES], check=True)
        print("PASS API 35 javac with production SonyUi")


if __name__ == "__main__":
    main()
