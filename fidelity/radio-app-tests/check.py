"""Compile the real bridge and radio picker with API 35, then exercise them on the JVM."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    src = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        main_classes = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", main_classes,
                        src / "KeypadLetters.java", src / "AppSearch.java", src / "NativeAndroidBridge.java",
                        src / "RadioApps.java", here / "RecentApps.java"], check=True)
        print("PASS Java 8 / API 35 radio apps compilation", flush=True)
        cp = os.pathsep.join(map(str, (main_classes, android)))
        subprocess.run([*compiler, "-cp", cp, "-d", host, *sorted((here / "host").glob("*.java")),
                        here / "RadioAppsTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                        "dev.k770.nativeui.RadioAppsTest"], check=True, timeout=30)


if __name__ == "__main__":
    main()
