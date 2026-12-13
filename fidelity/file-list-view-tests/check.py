"""Run FileListView on a recording canvas. All compiler output goes in the system temp directory."""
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
view = files / "FileListView.java"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--captures", type=Path, help="Local files-final-b capture directory")
parser.add_argument("--api35", action="store_true", help="Compile against Android 35 and real application sources")
options = parser.parse_args()
with tempfile.TemporaryDirectory() as work:
    javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
    host = Path(work) / "host"
    subprocess.run([*javac, "-d", host, view, files / "FilesTransfer.java", files / "LocalFiles.java",
                    files / "PictureBrowser.java", files / "StorageLocations.java",
                    ui / "OriginalPng.java", ui / "OriginalIcon.java",
                    *sorted((here / "host").glob("*.java")), here / "FileListViewTest.java"], check=True)
    test = ["java", "-ea", "-Djava.awt.headless=true", "-Duser.timezone=UTC", "-cp", host,
            "dev.k770.nativeui.files.FileListViewTest", src.parent / "assets/sony"]
    if options.captures:
        test.append(options.captures)
    subprocess.run(test, check=True)
    if options.api35:
        sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
        sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
        subprocess.run([*javac, "-cp", sdk / "platforms/android-35/android.jar",
                        "-sourcepath", sourcepath, "-d", Path(work) / "api35", view], check=True)
        print("PASS FileListView against Android API 35")
