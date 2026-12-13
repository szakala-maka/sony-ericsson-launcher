"""Verify the production loader against both extracted factory templates."""
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
mms = launcher / "native-shell/src/main/java/dev/k770/nativeui/mms"
templates = (launcher.parent / "artifacts/android-launcher/fidelity-resources"
             / "extracted-v3/original-fs/tpa/system/messaging/templates")
with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                    "-d", out, here / "AssetManager.java", mms / "MmsMessage.java", mms / "MmsPdu.java",
                    mms / "StockMms.java", here / "StockMmsTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", out, "dev.k770.nativeui.mms.StockMmsTest",
                    templates], check=True)
