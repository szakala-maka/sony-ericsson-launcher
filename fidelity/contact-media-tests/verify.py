"""Check real API 35 compilation, then exercise the compiled helper with host-only doubles."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import zlib

HERE = Path(__file__).resolve().parent
MAIN = HERE.parents[1] / "native-shell/src/main/java"
NAME = "dev.k770.nativeui.phone.ContactMedia"


def original():
    folder = HERE.parents[2] / "artifacts/native-offline-exhaustive/pim-followup-01"
    for step in (950, 959):
        frame = zlib.decompress((folder / f"step-{step}.ppm.z").read_bytes())
        header = b"P6\n240 320\n255\n"
        assert frame.startswith(header)
        rgb = frame[len(header):]
        assert len(rgb) == 240 * 320 * 3
        # The cyan background reaches all four boundaries of the Picture row image.
        points = []
        for y in range(96, 155):
            for x in range(155, 231):
                start = 3 * (240 * y + x)
                r, g, b = rgb[start:start + 3]
                if b - r > 75 and g - r > 45:
                    points.append((x, y))
        xs, ys = zip(*points)
        bounds = min(xs), min(ys), max(xs) + 1, max(ys) + 1
        assert bounds == (169, 103, 224, 148), (step, bounds)
        print(f"PASS step-{step} exclusive bounds {bounds}", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--original", action="store_true", help="check the two private LCD captures")
    if parser.parse_args().original:
        original()
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=HERE) as directory:
        production = Path(directory) / "production"
        host = Path(directory) / "host"
        source = MAIN / (NAME.replace(".", "/") + ".java")
        subprocess.run([*compiler, "-cp", android, "-sourcepath", MAIN, "-d", production, source], check=True)
        print("PASS ContactMedia and real PhoneData against Android API 35", flush=True)
        subprocess.run([*compiler, "-cp", production, "-d", host, HERE / "ContactMediaTest.java",
                        *sorted((HERE / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp",
                        os.pathsep.join(map(str, (host, production))), NAME + "Test"], check=True)


if __name__ == "__main__":
    main()
