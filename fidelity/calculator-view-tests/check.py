"""Run the production calculator view against a Java2D host canvas and original assets."""
import argparse
import os
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
view = ui / "organizer/CalculatorView.java"
args = argparse.ArgumentParser(description=__doc__)
args.add_argument("--captures", type=Path, help="Local utilities-live directory")
args.add_argument("--api35", action="store_true", help="Also compile against the actual Android SDK")
opts = args.parse_args()

with TemporaryDirectory(dir=here) as output:
    javac = ["javac", "-encoding", "UTF-8"]
    run([*javac, "--release", "8", "-Xlint:all", "-d", output, view,
         ui / "OriginalPng.java", ui / "OriginalIcon.java", ui / "OriginalTheme.java",
         *here.glob("*.java")], check=True)
    test = ["java", "-ea", "-Djava.awt.headless=true", "-cp", output,
            "CalculatorViewTest", src.parent / "assets/sony"]
    if opts.captures:
        test.append(opts.captures)
    run(test, check=True)
    if opts.api35:
        sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
        run([*javac, "-source", "8", "-target", "8", "-d", Path(output) / "android",
             "-cp", sdk / "platforms/android-35/android.jar",
             "-sourcepath", os.pathsep.join(map(str, (src, launcher / "app/src/main/java"))),
             view], check=True)
        print("PASS production CalculatorView compiled against Android API 35")
