"""Compile production code and run it with synthetic calls and a silent TTS double."""
import argparse
import os
from pathlib import Path
import struct
import subprocess
import tempfile
import zlib

HERE = Path(__file__).resolve().parent
LAUNCHER = HERE.parents[1]
MAIN = LAUNCHER / "native-shell/src/main"
SONY = MAIN / "assets/sony"
UI = MAIN / "java/dev/k770/nativeui"


def original():
    root = LAUNCHER.parent
    firmware = (root / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn").read_bytes()
    for pos in (0x297BDC, 0x1B93608):
        assert struct.unpack_from("<III", firmware, pos) == (39, 3496, 3500)
    lcd = root / "artifacts/native-offline-exhaustive/settings-deep-b"
    for step, checked in ((277, 0), (279, 2), (281, 0), (382, 1)):
        ppm = zlib.decompress((lcd / f"step-{step}.ppm.z").read_bytes())
        assert ppm.startswith(b"P6\n240 320\n255\n")
        rgb = ppm[-240*320*3:]
        for row in range(3):
            icon = 58914 if row == checked else 60983
            record = (SONY / f"bank/{icon}.icn").read_bytes()
            assert struct.unpack_from("<HH", record, 1) == (25, 25)
            pixels = zlib.decompress(record[12:])
            opaque = 0
            for index, (blue, green, red, alpha) in enumerate(struct.iter_unpack("4B", pixels)):
                if alpha != 255:
                    continue
                opaque += 1
                x, y = 4 + index % 25, 68 + row * 31 + index // 25
                offset = 3 * (y * 240 + x)
                expected = bytes((red//8*255//31, green//4*255//63, blue//8*255//31))
                assert rgb[offset:offset+3] == expected, (step, icon, x, y)
            assert opaque == 128
    print("PASS two MAIN choice tables and 12 radio placements on original LCDs", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--original", action="store_true", help="also check private MAIN and LCD captures")
    if parser.parse_args().original:
        original()
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    sources = sorted((UI / "answer").glob("*.java"))
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=HERE) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        path = os.pathsep.join(map(str, (MAIN / "java", LAUNCHER / "app/src/main/java")))
        subprocess.run([*compiler, "-cp", android, "-sourcepath", path, "-d", production,
                        *sources], check=True)
        print("PASS answer package against production UI and Android API 35", flush=True)
        cp = os.pathsep.join(map(str, (production, android)))
        subprocess.run([*compiler, "-cp", cp, "-d", host, *sources, HERE / "AnswerTest.java",
                        *sorted((HERE / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", str(host) + os.pathsep + cp,
                        "dev.k770.nativeui.answer.AnswerTest", SONY], check=True)


if __name__ == "__main__":
    main()
