"""Compile against SDK 35, then run CameraView on a headless, recording canvas."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
view = src / "dev/k770/nativeui/imaging/CameraView.java"
graphics = here.parent / "now-playing-tests/host"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--sheet", type=Path, help="Optional private PNG contact sheet")
args = parser.parse_args()
bank = src.parent / "assets/sony/bank"
manifest = json.loads((bank / "provenance.json").read_text(encoding="utf-8"))
records = {row["id"]: row for row in manifest["records"]}
ids = (58884, 58885, 58895, 60336, 60339, 60341, 60347, 60349, 60355, 60364, 60372,
       60407, 60412, 60416, 60418, 60420, 60425, 60428, 60429, 60430, 60431, 60432, 60435)
for icon in ids:
    data = (bank / f"{icon}.icn").read_bytes()
    if hashlib.sha256(data).hexdigest() != records[icon]["sha256"]:
        raise ValueError(f"Original icon {icon} differs from packaged provenance")
print(f"PASS {len(ids)} camera icon records", flush=True)
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory(dir=here) as work:
    production, host = Path(work) / "production", Path(work) / "host"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production, view], check=True)
    print("PASS CameraView SDK 35 / Java 8", flush=True)
    subprocess.run([*compiler, "-cp", os.pathsep.join(map(str, (production, android))),
                    "-d", host, view, here / "SonyUi.java", here / "CameraViewTest.java",
                    *(graphics / f"{name}.java" for name in ("Bitmap", "Canvas", "Paint", "Rect"))], check=True)
    subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp",
                    os.pathsep.join(map(str, (host, production, android))),
                    "dev.k770.nativeui.imaging.CameraViewTest", src.parent / "assets/sony",
                    *([args.sheet] if args.sheet else [])], check=True)
