"""Compile and run the host-only MMS header vectors with a Java 8 API target."""
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
mms = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/mms"
with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                    "-d", out, mms / "MmsMessage.java", mms / "MmsPdu.java",
                    here / "MmsHeaderTest.java"], check=True)
    subprocess.run(["java", "-cp", out, "dev.k770.nativeui.mms.MmsHeaderTest"], check=True)
