"""Compile the K770 voice command display with API 35 and run host rendering checks."""
import argparse
import os
from pathlib import Path
import struct
import subprocess
import tempfile
import xml.etree.ElementTree as ET


def check_main(path):
    # PC-relative Thumb literal loads. Offsets are in the private R8BC004 file.
    with path.open("rb") as firmware:
        for offset, resource in (
            (0x100BD2C, 7967), (0x100BD36, 7960), (0x100BD56, 58733),
            (0x100C7F8, 7961), (0x100CFF8, 60458), (0x100D13A, 60458),
            (0x100D1CC, 7946), (0x100D394, 60458), (0x100D7C0, 7946),
            (0x100D7CC, 7942), (0x100D7D0, 7943), (0x100D7D4, 7944),
            (0x100DF42, 7973), (0x100DFA6, 7918), (0x100E2AC, 58733),
            (0xF5567C, 62174),
        ):
            firmware.seek(offset)
            displacement, opcode = firmware.read(2)
            firmware.seek(((offset + 4) & ~3) + 4 * displacement)
            if opcode & 0xF8 != 0x48 or firmware.read(4) != struct.pack("<I", resource):
                raise ValueError(f"Unexpected MAIN resource at {offset:#x}")
        for offset, flag in ((0x100CFFC, 1), (0x100D13C, 0), (0x100D396, 0)):
            firmware.seek(offset)
            if firmware.read(2) != struct.pack("<H", 0x2100 | flag):
                raise ValueError(f"Unexpected voice indicator flag at {offset:#x}")
    print("PASS R8BC004 command menu, prompt and speech artwork references", flush=True)


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    sony = src.parent / "assets/sony"
    ui = src / "dev/k770/nativeui"
    graphics = here.parent / "now-playing-tests/host"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--main", action="store_true", help="Check the private R8BC004 MBN")
    if parser.parse_args().main:
        check_main(launcher.parent / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn")
    menu = ET.parse(sony / "fs/tpa/preset/system/menu/menu.ml")
    rows = menu.findall(".//menu[@id='Menu_VoiceControl_Id']/element")
    names = [e.find("label[@type='name']").get("textid") for e in rows]
    if names != ["VC_VAD_TXT", "VC_VAA_TXT", "VC_CALLER_ID_PLAYBACK_TXT",
                 "VC_MAGIC_TXT", "VC_ERASE_ALL_TXT"] or any(e.find("icon") is not None for e in rows):
        raise ValueError(f"Unexpected Voice control menu: {names}")
    print("PASS original five Voice control menu entries", flush=True)
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    view = ui / "phone/CommandView.java"
    with tempfile.TemporaryDirectory(dir=here) as work:
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", sdk / "platforms/android-35/android.jar",
                        "-sourcepath", sourcepath, "-d", Path(work) / "production", view], check=True)
        print("PASS CommandView with production SonyUi and API 35", flush=True)
        subprocess.run([*compiler, "-Xlint:all", "-d", host, view, ui / "phone/CommandLabels.java",
                        ui / "OriginalLanguage.java", ui / "OriginalIcon.java", ui / "OriginalPng.java",
                        *(graphics / f"{name}.java" for name in ("Bitmap", "Canvas", "Paint", "Rect")),
                        here / "SonyUi.java", here / "CommandViewTest.java"], check=True)
        subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp", host,
                        "dev.k770.nativeui.phone.CommandViewTest", sony], check=True)


if __name__ == "__main__":
    main()
