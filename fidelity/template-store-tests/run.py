"""Exercise the production TemplateStore with an in-memory preference file."""
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
messages = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/messages"
with tempfile.TemporaryDirectory(dir=here) as out:
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", out,
                    here / "SharedPreferences.java", messages / "TemplateStore.java",
                    here / "TemplateStoreTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", out, "dev.k770.nativeui.messages.TemplateStoreTest"],
                   check=True)
