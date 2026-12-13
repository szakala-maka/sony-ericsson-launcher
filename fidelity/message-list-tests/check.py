"""Run the production Android compile, then host tests with the original assets and motion."""
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
view = src / "dev/k770/nativeui/messages/MessageListView.java"
android = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]) / "platforms/android-35/android.jar"
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory(dir=here) as tmp:
    prod = Path(tmp) / "prod"
    host = Path(tmp) / "host"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", prod, view], check=True)
    print("PASS MessageListView against Android API 35", flush=True)
    cp = os.pathsep.join(map(str, (prod, android)))
    subprocess.run([*compiler, "-cp", cp, "-d", host, view, *sorted(here.glob("*.java"))], check=True)
    subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                    "dev.k770.nativeui.messages.MessageListViewTest", src.parent / "assets/sony",
                    launcher.parent], check=True)
