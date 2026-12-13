"""Check production signatures against API 35, then drive the actual controller on a host JVM."""
from pathlib import Path
import os
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
ui = src / "dev/k770/nativeui"
sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
android = sdk / "platforms/android-35/android.jar"
sources = [ui / "phone" / name for name in ("GroupStore.java", "ContactGroups.java")]
compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
with tempfile.TemporaryDirectory(dir=here) as work:
    prod = Path(work) / "production"
    host = Path(work) / "host"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", prod,
                    *sources, ui / "OriginalLanguage.java"], check=True)
    print("PASS ContactGroups and GroupStore against API 35", flush=True)
    cp = os.pathsep.join(map(str, (prod, android)))
    subprocess.run([*compiler, "-cp", cp, "-d", host, *sources, here / "ContactGroupsTest.java",
                    *sorted((here / "host").glob("*.java"))], check=True)
    subprocess.run(["java", "-ea", "-cp", str(host) + os.pathsep + cp,
                    "dev.k770.nativeui.phone.ContactGroupsTest",
                    src.parent / "assets/sony/fs/tpa/preset/system/language/en.lng"], check=True)
