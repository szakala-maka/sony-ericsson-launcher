"""API 35 type check, then host tests with synthetic contacts and recording drawing surfaces."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    ui = src / "dev/k770/nativeui"
    phone = ui / "phone"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    sources = [phone / "VCardFields.java", phone / "ContactCard.java", here / "VCardLabels.java"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        production = Path(work) / "production"
        host = Path(work) / "host"
        sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
        subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d", production,
                        *sources, ui / "OriginalIcon.java"], check=True)
        print("PASS VCardFields against API 35 and production SonyUi (label stub)", flush=True)
        cp = os.pathsep.join(map(str, (production, android)))
        labels = phone / "VCardLabels.java"
        if labels.is_file():
            subprocess.run([*compiler, "-cp", cp, "-d", Path(work) / "labels",
                            phone / "VCardFields.java", labels], check=True)
            print("PASS VCardFields with production VCardLabels", flush=True)
        subprocess.run([*compiler, "-cp", cp, "-d", host, *sources,
                        *sorted((here / "host").glob("*.java"))], check=True)
        subprocess.run(["java", "-ea", "-Djava.awt.headless=true", "-cp",
                        os.pathsep.join(map(str, (host, production))),
                        "dev.k770.nativeui.phone.VCardFieldsTest", src.parent / "assets/sony"], check=True)


if __name__ == "__main__":
    main()
