"""Check the K770 radio links, Java 8 resolver and six local language packs."""
import json
import os
from pathlib import Path
import struct
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zlib


here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
labels = ui / "media/RadioLabels.java"
sony = src.parent / "assets/sony"
system = sony / "fs/tpa/preset/system"
menu = ET.parse(system / "menu/menu.ml")
links = json.loads((sony / "linked/menu-links.json").read_text(encoding="utf-8"))
titles = {row["symbol"]: row["id"] for row in links["labels"]}
icons = {row["symbol"]: row["id"] for row in links["icons"]}


def bitmap(icon, width, height):
    raw = (sony / f"bank/{icon}.icn").read_bytes()
    assert struct.unpack_from("<HH", raw, 1) == (width, height), icon
    pixels = zlib.decompress(raw[12:])
    assert len(pixels) == width * height * 4, icon
    return pixels


for section, entry, title, art in [
    ("Entertainment", "FMRadio", 2037, {"left": 60117, "shortcut": 61033}),
    ("Organizer", "Applications", 1077, {"left": 60885}),
]:
    item = menu.find(f".//element[@id='{section}']/menu/element[@id='{entry}']")
    assert item is not None and item.find("link[@type='internal']") is not None, entry
    assert titles[item.find("label[@type='name']").get("textid")] == title
    for pos, icon in art.items():
        assert icons[item.find(f"icon[@pos='{pos}']").text] == icon
        raw = (sony / f"linked/icons/{icon}.icn").read_bytes()
        assert raw == (sony / f"bank/{icon}.icn").read_bytes()
        bitmap(icon, 25, 25)
    print("PASS", section, entry, title, art, flush=True)

panel = bitmap(60135, 240, 262)
ticks = [x for x in range(240) if panel[4 * (212 * 240 + x) + 1] < 100]
assert ticks == [36, *range(40, 201, 8)]
for first, last, width, height in [
    (60123, 60124, 59, 17), (60125, 60126, 30, 22), (60127, 60132, 61, 40),
    (60133, 60134, 30, 22), (60136, 60136, 73, 53), (60137, 60137, 91, 67),
    (60138, 60138, 15, 26), (60139, 60148, 23, 40), (60149, 60149, 11, 40),
    (60150, 60150, 59, 17), (60151, 60160, 13, 30), (60161, 60162, 59, 17),
    (60163, 60164, 26, 24), (60165, 60167, 59, 17),
]:
    for icon in range(first, last + 1):
        bitmap(icon, width, height)
print("PASS FM panel, scale ticks and artwork 60123 through 60167", flush=True)

sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory(dir=here) as work:
    host = Path(work) / "host"
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d",
                    Path(work) / "production", labels], check=True)
    print("PASS RadioLabels against API 35 with Java 8", flush=True)
    subprocess.run([*compiler, "-Xlint:all", "-d", host, labels, ui / "OriginalLanguage.java",
                    here / "SonyUi.java", here / "RadioLabelsTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", host, "dev.k770.nativeui.media.RadioLabelsTest",
                    system / "language"], check=True)
