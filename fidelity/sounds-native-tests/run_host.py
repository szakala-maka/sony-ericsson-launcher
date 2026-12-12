"""Compile only the sound module against the local SDK and an existing shell class directory."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
MAIN = ROOT / "android-launcher/native-shell/src/main"
SOURCES = MAIN / "java/dev/k770/nativeui/sounds"
CLASSES = ROOT / "artifacts/android-launcher/native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
SDK = Path(os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
           or Path.home() / "AppData/Local/Android/Sdk")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--classes", type=Path, default=CLASSES)
    parser.add_argument("--android-jar", type=Path, default=SDK / "platforms/android-35/android.jar")
    args = parser.parse_args()
    for path in (args.android_jar, args.classes / "dev/k770/nativeui/SonyUi.class",
                 args.classes / "dev/k770/nativeui/SonyApp.class"):
        if not path.is_file():
            parser.error(f"Missing compile dependency {path}")
    classpath = os.pathsep.join(map(str, (args.android_jar, args.classes)))
    with tempfile.TemporaryDirectory(prefix="sound-check-", dir=HERE) as temp:
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-classpath", classpath,
                        "-d", temp, *map(str, sorted(SOURCES.glob("*.java"))),
                        str(HERE / "SoundsHostTest.java")], check=True)
        subprocess.run(["java", "-classpath", temp + os.pathsep + classpath,
                        "dev.k770.nativeui.sounds.SoundsHostTest", str(MAIN / "assets/sony/sounds")], check=True)


if __name__ == "__main__":
    main()
