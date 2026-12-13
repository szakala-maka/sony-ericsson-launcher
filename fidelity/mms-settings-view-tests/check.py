"""Run the production MMS picker and shared row renderer on the host."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
main = launcher / "native-shell/src/main"
ui = main / "java/dev/k770/nativeui"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--original", action="store_true", help="compare six private LCD captures")
args = parser.parse_args()

with tempfile.TemporaryDirectory(dir=here) as work:
    prod, host = Path(work) / "production", Path(work) / "host"
    sourcepath = os.pathsep.join(map(str, (main / "java", launcher / "app/src/main/java")))
    subprocess.run([*javac, "-cp", android, "-sourcepath", sourcepath, "-d", prod,
                    ui / "mms/MmsSettingsView.java"], check=True)
    print("PASS production MMS settings view and SonyUi against Android API 35", flush=True)
    cp = os.pathsep.join(map(str, (prod, android)))
    timers = here.parent / "answer-native-tests/host"
    subprocess.run([*javac, "-cp", cp, "-d", host, timers / "Handler.java", timers / "Looper.java",
                    *sorted(here.glob("*.java"))], check=True)
    run = ["java", "-ea", "-Djava.awt.headless=true", "-cp", str(host) + os.pathsep + cp,
           "dev.k770.nativeui.mms.SettingsViewTest", main / "assets/sony"]
    if args.original:
        run.append(launcher.parent / "artifacts/native-offline-exhaustive/pim-followup-01")
    subprocess.run(run, check=True)
