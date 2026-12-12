"""Replay the keypad test against the local R8BC004 MAIN and decoded English slots."""
import json
from pathlib import Path
import struct
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from k770.firmware import load_firmware

OUT = ROOT / "artifacts/android-launcher/letter-study"
SLOTS = ROOT / "artifacts/android-launcher/resource-linker/linked-v2/language-en.json"
# Writing menu order, language record index, selected descriptor.
MODES = [
    ("English", 9, 21),
    ("Turkish", 36, 38),
    ("Russian", 27, 34),
    ("Arabic", 1, 14),
    ("Ukrainian", 37, 39),
    ("Standard abc", 54, 0),
    ("123", 55, 6),
]


def main():
    firmware = load_firmware(ROOT / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn")
    assert firmware.sha256 == "86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52"
    slots = json.loads(SLOTS.read_text(encoding="utf-8"))["rows"]
    groups = []
    for name, row, expected in MODES:
        record = firmware.read(0x45CD8410 + 16 * row, 16)
        _, layout, alternate, _, label1, label2, _ = struct.unpack("<4B3I", record)
        assert layout == expected and alternate in (layout, 0)
        if name != "123":
            assert slots[label1]["text"] == slots[label2]["text"] == name
        else:
            assert label1 == label2 == 0x6FFFFFFF
        descriptor = firmware.read(0x45CD57A0 + 32 * layout, 32)
        index, address, counts = struct.unpack_from("<3I", descriptor)
        assert index == layout
        lengths = firmware.read(counts, 12)
        for length in lengths[:10]:
            groups.append(firmware.read(address, 2 * length).decode("utf-16le"))
            address += 2 * length
        if name != "123":
            separator = firmware.read(address, 2 * lengths[10]).decode("utf-16le")
            assert separator == " \n\u2029" + ("#*" if layout == 0 else "")
    subprocess.run(
        ["java", "-cp", str(OUT), "dev.k770.nativeui.KeypadLettersTest", "--main"],
        input=("\n".join(groups) + "\n").encode("utf-8"), check=True,
    )


if __name__ == "__main__":
    main()
