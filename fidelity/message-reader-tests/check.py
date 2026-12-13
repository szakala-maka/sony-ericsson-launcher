"""Compile and exercise the real renderer on the host. No Android runtime required."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile
import zlib

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
reader = src / "dev/k770/nativeui/messages/MessageReader.java"
font = src.parent / "assets/sony/fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf"


def original_lcds():
    research = launcher.parent / "research"
    for step, top, baseline, thumb in [
        (257, 96, 115, (97, 250)), (259, 96, 107, (122, 275)), (261, 96, 115, (136, 289)),
        (309, 64, 83, (65, 273)), (311, 64, 67, (81, 289)),
        (160, 96, 115, None), (195, 96, 115, None),
    ]:
        run = ("offline-final-local-native/runs/final-local-02" if step > 200
               else "offline-sms-counter-native/runs/sms-counter-near-end-01")
        raw = zlib.decompress((research / run / f"step-{step}.ppm.z").read_bytes())
        assert raw[:15] == b"P6\n240 320\n255\n" and len(raw) == 230415

        def pixel(x, y):
            i = 15 + (240 * y + x) * 3
            return raw[i:i+3]

        assert pixel(0, top) == b"\xff"*3
        ink = [y for y in range(top, 290) if any(max(pixel(x, y)) < 100 for x in range(1, 11))]
        assert [y+1 for y in ink if y < 289 and y+1 not in ink] == list(
            range(baseline, 260 if step == 160 else 290, 24)), step
        # Every complete first row here contains only digits with an 11 px advance.
        y = baseline if baseline - 15 >= top else baseline + 24
        columns = [x for x in range(231) if any(max(pixel(x, i)) < 100 for i in range(y-15, y))]
        assert [x for x in columns if x-1 not in columns] == [
            2 + 11*i for i in range(20 if thumb else 21)], step
        if thumb:
            y1, y2 = thumb
            assert [y for y in range(top, 290) if pixel(235, y).hex() != "c5cee6"] == list(range(y1, y2))
            assert [pixel(x, y1+1).hex() for x in range(231, 240)] == (
                ["c5cee6", "eeeeee"] + ["d5d6d5"]*5 + ["949594", "c5cee6"])
        else:
            assert all(pixel(235, y) == b"\xff"*3 for y in range(top, 290))
    print("PASS original draft and template geometry in seven retained LCDs")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--lcd", action="store_true", help="Check private retained LCDs")
    parser.add_argument("--api35", action="store_true", help="Also compile against production SonyUi and API 35")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(dir=here) as out:
        javac = ["javac", "-encoding", "UTF-8", "-d", out]
        subprocess.run([*javac, "--release", "8", "-Xlint:all", reader, reader.with_name("MailNumbers.java"), here / "MessageReaderTest.java",
                        *sorted((here / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-Djava.awt.headless=true", "-cp", out,
                        "dev.k770.nativeui.messages.MessageReaderTest", font], check=True)
        if args.api35:
            sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
            prod = Path(out) / "production"
            prod.mkdir()
            subprocess.run(["javac", "-encoding", "UTF-8", "-d", prod, "-source", "8", "-target", "8",
                            "-classpath", sdk / "platforms/android-35/android.jar",
                            "-sourcepath", os.pathsep.join(map(str, (src, launcher / "app/src/main/java"))),
                            reader], check=True)
            print("PASS production MessageReader and SonyUi compiled against Android API 35")
    if args.lcd:
        original_lcds()
