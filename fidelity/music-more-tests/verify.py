"""Host-only checks of the music labels and side panels. Requires JDK 17 and Android API 35."""
from pathlib import Path
import os
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
MAIN = ROOT / "android-launcher/native-shell/src/main"
UI = MAIN / "java/dev/k770/nativeui"
MUSIC = [UI / "media" / name for name in ("MusicLabels.java", "MusicMoreView.java")]
CAPTURES = ROOT / "artifacts/native-offline-exhaustive/files-recovery-a"


def main():
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME")
               or Path.home() / "AppData/Local/Android/Sdk")
    android = sdk / "platforms/android-35/android.jar"
    if not android.is_file():
        raise FileNotFoundError(android)
    with tempfile.TemporaryDirectory(dir=HERE) as tmp:
        api, host = Path(tmp) / "api", Path(tmp) / "host"
        subprocess.run(["javac", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                        "-classpath", android, "-sourcepath", MAIN / "java", "-d", api,
                        *MUSIC], check=True)
        print("PASS API 35 javac with production SonyUi", flush=True)
        originals = [UI / f"Original{name}.java" for name in ("Language", "Theme", "Png", "Icon")]
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                        "-d", host, *originals, *MUSIC, *sorted(HERE.glob("*.java"))], check=True)
        subprocess.run(["java", "-cp", host, "dev.k770.nativeui.media.MusicMoreTest",
                        MAIN / "assets/sony", CAPTURES], check=True)


if __name__ == "__main__":
    main()
