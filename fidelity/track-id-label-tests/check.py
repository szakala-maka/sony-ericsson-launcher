"""Compile TrackIdLabels for API 35 and exercise the bundled K770 packs on the host."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET


here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
labels = ui / "media/TrackIdLabels.java"
sony = src.parent / "assets/sony"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]

menu = ET.parse(sony / "fs/tpa/preset/system/menu/menu.ml")
entry = menu.find(".//element[@id='Entertainment']/menu/element[@id='MusicRecognition']")
links = json.loads((sony / "linked/menu-links.json").read_text(encoding="utf-8"))
labels_by_name = {row["symbol"]: row["id"] for row in links["labels"]}
icons_by_name = {row["symbol"]: row["id"] for row in links["icons"]}
assert entry is not None and entry.find("link[@type='internal']") is not None
assert labels_by_name[entry.find("label[@type='name']").get("textid")] == 3770
assert labels_by_name[entry.find("label[@type='helptext']").get("textid")] == 7229
assert icons_by_name[entry.find("icon[@pos='left']").text] == 62207
print("PASS Entertainment / MusicRecognition menu, title, help and icon", flush=True)

with tempfile.TemporaryDirectory(dir=here) as work:
    host = Path(work) / "host"
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d",
                    Path(work) / "production", labels], check=True)
    print("PASS TrackIdLabels against API 35 with Java 8", flush=True)
    subprocess.run([*compiler, "-Xlint:all", "-d", host, labels, ui / "OriginalLanguage.java",
                    here / "SonyUi.java", here / "TrackIdLabelsTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", host, "dev.k770.nativeui.media.TrackIdLabelsTest",
                    sony / "fs/tpa/preset/system/language"], check=True)
