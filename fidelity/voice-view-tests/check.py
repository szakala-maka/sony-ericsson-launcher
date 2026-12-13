"""Compile the recorder body against API 35 and exercise it with the packaged Sony resources."""
import argparse
import os
from pathlib import Path
import struct
import subprocess
import tempfile


here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
view = ui / "mms/VoiceView.java"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
graphics = here.parent / "now-playing-tests/host"
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--main", action="store_true", help="Check frame descriptors and resource IDs in private MAIN")
if parser.parse_args().main:
    main = launcher.parent / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn"
    with main.open("rb") as firmware:
        firmware.seek(0x1B9FD64)
        for icon in range(62168, 62174):
            if firmware.read(18) != struct.pack("<I8xHHH", icon, 150, 0x200, 0):
                raise ValueError(f"Unexpected reel frame {icon}")
        if firmware.read(12) != struct.pack("<HHII", 1, 62168, 6, 0x45CDC824):
            raise ValueError("Unexpected reel descriptor")
        # Literal loads in the original recorder. Offsets here are MBN file positions.
        for offset, resource in [(0xF55144, 62168), (0xF554B2, 6979), (0xF554DC, 6983),
                                 (0xF5561E, 60915), (0xF5567C, 62174)]:
            firmware.seek(offset)
            displacement, opcode = firmware.read(2)
            firmware.seek(((offset + 4) & ~3) + 4 * displacement)
            if opcode & 0xF8 != 0x48 or firmware.read(4) != struct.pack("<I", resource):
                raise ValueError(f"Unexpected recorder resource at {offset:#x}")
    print("PASS original MAIN reel sequence, timing fields and five recorder resource references", flush=True)

with tempfile.TemporaryDirectory(dir=here) as work:
    production, host = Path(work) / "production", Path(work) / "host"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", sdk / "platforms/android-35/android.jar",
                    "-sourcepath", sourcepath, "-d", production, view], check=True)
    print("PASS VoiceView with production SonyUi and API 35", flush=True)
    subprocess.run([*compiler, "-Xlint:all", "-d", host, view, ui / "OriginalLanguage.java",
                    ui / "OriginalIcon.java", ui / "OriginalPng.java",
                    *(graphics / f"{name}.java" for name in ("Bitmap", "Canvas", "Paint", "Rect")),
                    here / "SonyUi.java", here / "VoiceViewTest.java"], check=True)
    subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", host,
                    "dev.k770.nativeui.mms.VoiceViewTest", src.parent / "assets/sony"], check=True)
