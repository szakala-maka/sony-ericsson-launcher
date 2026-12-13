"""Exercise the production Message alert chooser against SDK 35 and the packaged Sony assets."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile


here = Path(__file__).resolve().parent
launcher = here.parents[1]
main = launcher / "native-shell/src/main"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
sourcepath = os.pathsep.join(map(str, (main / "java", launcher / "app/src/main/java")))
javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--original", action="store_true", help="check the private Message alert LCD")
args = parser.parse_args()

with tempfile.TemporaryDirectory(dir=here) as work:
    prod, host = Path(work) / "production", Path(work) / "host"
    view = main / "java/dev/k770/nativeui/messages/MessageToneView.java"
    subprocess.run([*javac, "-cp", android, "-sourcepath", sourcepath, "-d", prod, view], check=True)
    print("PASS MessageToneView and SonyUi against API 35, Java 8", flush=True)

    # Reuse the MMS picker recording canvas and Sony asset loaders for the shared row renderer.
    picker = here.parent / "mms-settings-view-tests"
    timers = here.parent / "answer-native-tests/host"
    cp = os.pathsep.join(map(str, (prod, android)))
    subprocess.run([*javac, "-cp", cp, "-d", host, timers / "Handler.java", timers / "Looper.java",
                    picker / "Bitmap.java", picker / "Canvas.java", picker / "Paint.java",
                    picker / "NativeArtwork.java", picker / "NativeChrome.java",
                    here / "MessageToneViewTest.java"], check=True)
    run = ["java", "-ea", "-Djava.awt.headless=true", "-cp", str(host) + os.pathsep + cp,
           "dev.k770.nativeui.messages.MessageToneViewTest", main / "assets/sony"]
    if args.original:
        run.append(launcher.parent / "artifacts/native-offline-apps/cell24-apps/66-text-message-settings.png")
    subprocess.run(run, check=True)
