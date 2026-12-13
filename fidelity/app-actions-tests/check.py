"""Run SDK-compiled AppActions bytecode with host LauncherApps fixtures."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    source = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/AppActions.java"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-d", production, source], check=True)
        print("PASS AppActions against Android API 35", flush=True)
        subprocess.run([*compiler, "-cp", production, "-d", host,
                        *sorted((here / "host").glob("*.java")),
                        here / "AppActionsTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", os.pathsep.join(map(str, (host, production))),
                        "dev.k770.nativeui.AppActionsTest"], check=True, timeout=30)


if __name__ == "__main__":
    main()
