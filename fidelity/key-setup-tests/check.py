"""Exercise the actual setup modal and mapper using the Android 35 key constants."""
import os
from pathlib import Path
import re
import subprocess
import tempfile

here = Path(__file__).resolve().parent
launcher = here.parents[1]
src = launcher / "native-shell/src/main/java"
keypad = src / "dev/k770/nativeui/keypad"
jar = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]) / "platforms/android-35/android.jar"
doubles = here.parent / "hardware-keys-tests"
production = [keypad / "KeySetup.java", keypad / "HardwareKeys.java"]

with tempfile.TemporaryDirectory(dir=here) as folder:
    out = Path(folder)
    javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-cp", jar]
    sources = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    subprocess.run([*javac, "-sourcepath", sources, "-d", out, *production], check=True)
    print("PASS KeySetup API 35 / Java 8", flush=True)

    api = subprocess.check_output(["javap", "-constants", "-classpath", jar,
                                   "android.view.KeyEvent"], text=True)
    constants = re.findall(r"public static final int \w+ = -?\d+;", api)
    template = (doubles / "KeyEvent.java.in").read_text()
    if "KeyEvent(KeyEvent " not in template:
        template = template.replace("// SDK constants", """
            public KeyEvent(KeyEvent e) {
                this(e.down, e.time, e.action, e.code, e.repeat, e.meta,
                     e.device, e.scan, e.flags, e.source);
            }
            // SDK constants""")
    event = out / "KeyEvent.java"
    event.write_text(template.replace("// SDK constants", "\n".join(constants)))
    host = out / "host"
    subprocess.run([*javac, "-d", host, event, here / "SonyUi.java",
                    *production, here / "KeySetupTest.java"], check=True)
    subprocess.run(["java", "-cp", os.pathsep.join(map(str, (host, jar))), "KeySetupTest"], check=True)
