"""Compile and run the offline word matcher on the host JDK."""
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
phone = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/phone"
with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-Werror",
                    "-d", out, phone / "VoicePrint.java", here / "VoicePrintTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", out, "dev.k770.nativeui.phone.VoicePrintTest"], check=True)
