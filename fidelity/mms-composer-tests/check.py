"""Run in the launcher checkout with a JDK. Optional checks read original private resources."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
mms = src / "dev/k770/nativeui/mms"
args = argparse.ArgumentParser(description=__doc__)
args.add_argument("--lcd", action="store_true", help="Compare the original bank and preserved K770 frames")
args.add_argument("--api35", action="store_true", help="Compile against production UI and Android API 35")
opts = args.parse_args()
with tempfile.TemporaryDirectory(dir=here) as out:
    javac = ["javac", "-encoding", "UTF-8", "-d", out]
    subprocess.run([*javac, "--release", "8", "-Xlint:all", mms / "MmsComposerView.java",
                    mms / "MmsMessage.java",
                    *sorted((here / "host").glob("*.java")), here / "ComposerTest.java"], check=True)
    subprocess.run(["java", "-Djava.awt.headless=true", "-cp", out, "dev.k770.nativeui.mms.ComposerTest",
                    *([launcher] if opts.lcd else [])], check=True)
    if opts.api35:
        sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
        target = Path(out) / "production"
        target.mkdir()
        subprocess.run(["javac", "-encoding", "UTF-8", "-d", target, "-source", "8", "-target", "8",
                        "-classpath", sdk / "platforms/android-35/android.jar",
                        "-sourcepath", os.pathsep.join(map(str, (src, launcher / "app/src/main/java"))),
                        mms / "MmsComposerView.java"], check=True)
        print("PASS production MMS composer, SonyUi and API 35")
