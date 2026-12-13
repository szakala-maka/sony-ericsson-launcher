"""Check the real PictureCanvas grid on a host recording canvas, optionally against original LCD captures."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
files = ui / "files"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--captures", type=Path, help="Local files-final-b capture directory")
parser.add_argument("--api35", action="store_true", help="Compile against Android 35 and production sources")
args = parser.parse_args()
javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory() as work:
    host = Path(work) / "host"
    models = ("FilesTransfer", "LocalFiles", "StorageLocations", "PictureBrowser", "PictureMotion", "PictureCanvas")
    subprocess.run([*javac, "-Xlint:all", "-d", host, *sorted((here / "host").glob("*.java")),
                    here / "FileGridTest.java", ui / "OriginalPng.java", ui / "OriginalIcon.java",
                    *(files / (name + ".java") for name in models)], check=True)
    test = ["java", "-Djava.awt.headless=true", "-cp", host, "dev.k770.nativeui.files.FileGridTest"]
    if args.captures:
        test.append(args.captures.resolve())
    subprocess.run(test, cwd=launcher, check=True)
    if args.api35:
        sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
        subprocess.run([*javac, "-cp", sdk / "platforms/android-35/android.jar",
                        "-sourcepath", src, "-d", Path(work) / "api35", files / "PictureCanvas.java"], check=True)
        print("PASS PictureCanvas against Android API 35")
