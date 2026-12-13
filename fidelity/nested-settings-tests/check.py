"""Compile nested Settings against Android 35, then exercise the host LCD."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--original", action="store_true", help="compare private LCD captures")
    args = parser.parse_args()
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    ui = src / "dev/k770/nativeui"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    graphics = here.parent / "now-playing-tests/host"
    view = ui / "NestedSettingsView.java"
    javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        api, host = Path(work) / "api", Path(work) / "host"
        path = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
        subprocess.run([*javac, "-cp", android, "-sourcepath", path, "-d", api,
                        here / "api/NativeLauncherView.java", view], check=True)
        print("PASS Java 8 / Android 35 with production artwork and chrome", flush=True)
        subprocess.run([*javac, "-cp", api, "-d", host, view, graphics / "Bitmap.java",
                        graphics / "Canvas.java", here.parent / "file-grid-tests/host/Rect.java",
                        *sorted((here / "host").glob("*.java"))], check=True)
        captures = [launcher.parent / "artifacts/native-offline-settings/third"] if args.original else []
        subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp",
                        os.pathsep.join(map(str, (host, api))), "dev.k770.nativeui.NestedSettingsTest",
                        src.parent / "assets/sony", *captures], check=True)


if __name__ == "__main__":
    main()
