"""Host-only Java 8 checks. Use --capture to compare private original pixels."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
source = launcher / "native-shell/src/main/java"
app = launcher / "app/src/main/java"
ui = source / "dev/k770/nativeui"
args = argparse.ArgumentParser(description=__doc__)
args.add_argument("--capture", type=Path, help="pim-deep-01/step-127.png")
args.add_argument("--api35", action="store_true", help="Compile production renderer against Android 35")
options = args.parse_args()

with tempfile.TemporaryDirectory(dir=here) as classes:
    javac = ["javac", "-encoding", "UTF-8", "-d", classes]
    subprocess.run([*javac, "--release", "8", "-Xlint:all",
                    ui / "OriginalLanguage.java", ui / "OriginalPng.java", ui / "OriginalIcon.java",
                    ui / "organizer/NotesViewLayout.java", here / "NotesViewTest.java"], check=True)
    test = ["java", "-cp", classes, "dev.k770.nativeui.organizer.NotesViewTest",
            source.parent / "assets/sony"]
    if options.capture:
        test.append(options.capture)
    subprocess.run(test, check=True)
    if options.api35:
        sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
        subprocess.run([*javac, "-source", "8", "-target", "8",
                        "-cp", sdk / "platforms/android-35/android.jar",
                        "-sourcepath", os.pathsep.join(map(str, (source, app))),
                        ui / "organizer/NotesView.java"], check=True)
        print("PASS production NotesView compiled against Android API 35")
