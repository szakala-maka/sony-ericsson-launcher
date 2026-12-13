"""Compile against the real public API, then execute with small host doubles."""
import os
from pathlib import Path
import re
import subprocess
import tempfile

here = Path(__file__).resolve().parent
src = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/keypad/HardwareKeys.java"
sdk = os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]
jar = Path(sdk) / "platforms/android-35/android.jar"

with tempfile.TemporaryDirectory(dir=here) as folder:
    out = Path(folder)
    javac = ["javac", "--release", "8", "-d", out, "-cp", jar]
    subprocess.run([*javac, src], check=True)

    # Reuse the SDK's constant values even for the simulated keyboard.
    api = subprocess.check_output(["javap", "-constants", "-classpath", jar,
                                   "android.view.KeyEvent"], text=True)
    constants = re.findall(r"public static final int \w+ = -?\d+;", api)
    event = out / "KeyEvent.java"
    event.write_text((here / "KeyEvent.java.in").read_text().replace(
        "// SDK constants", "\n".join(constants)))
    cp = os.pathsep.join(map(str, (out, jar)))
    subprocess.run([*javac[:-1], cp, event, here / "Context.java", here / "HardwareKeysTest.java"],
                   check=True)
    subprocess.run(["java", "-cp", cp, "HardwareKeysTest"], check=True)
