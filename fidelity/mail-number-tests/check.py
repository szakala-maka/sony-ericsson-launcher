"""Compile and run the standalone mail number parser on a host JDK."""
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
source = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/messages/MailNumbers.java"
with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-Werror",
                    "-d", out, source, here / "MailNumbersTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", out, "dev.k770.nativeui.messages.MailNumbersTest"],
                   check=True)
