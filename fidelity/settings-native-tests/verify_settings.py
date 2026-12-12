"""Compile the owned Java/AIDL against installed SDK + existing official Shizuku AARs.
Does not invoke Gradle, install packages, launch apps or perform any device writes.
"""
import os
from pathlib import Path
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET
import zipfile

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[2]
SRC = PROJECT / "android-launcher/native-shell/src/main"
JAVA = SRC / "java"
OWNED = JAVA / "dev/k770/nativeui/settings"


def run(args):
    subprocess.run([str(x) for x in args], check=True)


def main():
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    android = sdk / "platforms/android-35/android.jar"
    aidl = sdk / "build-tools/36.0.0/aidl.exe"
    framework = sdk / "platforms/android-35/framework.aidl"
    cache = Path.home() / ".gradle/caches/modules-2/files-2.1/dev.rikka.shizuku"
    # Ensure supported original identities are source-backed, including case/spelling.
    source = (OWNED / "SonySettingsApp.java").read_text(encoding="utf-8")
    entry_section = source.split("private static final Set<String> ENTRIES", 1)[1].split("private interface Task", 1)[0]
    entries = set(re.findall(r'"([A-Za-z_][A-Za-z_0-9]*)"', entry_section))
    original = ET.parse(SRC / "assets/sony/fs/tpa/preset/system/menu/menu.ml")
    ids = {e.attrib.get("id") for e in original.iter("element")}
    assert entries - {"ShellSetup"} <= ids, "Native settings routes must match menu.ml"
    assert 'new ProcessBuilder(args)' in (OWNED / "SettingsUserService.java").read_text(encoding="utf-8")
    assert not re.search(r'"(?:sh|su)"|Runtime\.getRuntime|ACTION_SETTINGS', "\n".join(p.read_text(encoding="utf-8") for p in OWNED.glob("*.java")))
    print(f"PASS {len(entries) - 1} exact original settings entry IDs + explicit ShellSetup route", flush=True)
    with tempfile.TemporaryDirectory(prefix="sony-settings-validation-") as temporary:
        output = Path(temporary)
        jars = []
        for module in ("api", "aidl", "shared", "provider"):
            archives = sorted((cache / module / "13.1.5").glob("*/*.aar"))
            if not archives:
                raise RuntimeError(f"Missing official cached {module}:13.1.5. Let the root build resolve declared dependencies first.")
            jar = output / f"{module}.jar"
            with zipfile.ZipFile(archives[0]) as archive:
                jar.write_bytes(archive.read("classes.jar"))
            jars.append(jar)
        generated = output / "generated"
        generated.mkdir()
        run([aidl, "-p" + str(framework), "-I" + str(SRC / "aidl"), "-o" + str(generated),
             SRC / "aidl/dev/k770/nativeui/settings/ISettingsService.aidl"])
        classes = output / "classes"
        classes.mkdir()
        # Sourcepath compiles the necessary real Sony UI/resource types too; no API stubs.
        run([jdk / "javac.exe", "-encoding", "UTF-8", "-source", "8", "-target", "8",
             "-classpath", os.pathsep.join(str(p) for p in [android, *jars]),
             "-sourcepath", os.pathsep.join([str(JAVA), str(generated)]), "-d", classes,
             *sorted(OWNED.glob("*.java")), generated / "dev/k770/nativeui/settings/ISettingsService.java",
             HERE / "SettingsPolicyTest.java", HERE / "ClockDraftTest.java"])
        run([jdk / "java.exe", "-cp", classes, "dev.k770.nativeui.settings.ClockDraftTest"])
        run([jdk / "java.exe", "-cp", classes, "dev.k770.nativeui.settings.SettingsPolicyTest"])
    print("PASS Java 8/API 35 + official Shizuku 13.1.5 compilation; temporary outputs removed", flush=True)


if __name__ == "__main__":
    main()
