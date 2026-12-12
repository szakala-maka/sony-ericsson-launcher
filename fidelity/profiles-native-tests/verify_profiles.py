"""Profiles host checks + optional real API35 compilation, no Gradle or device access."""
from __future__ import annotations

import argparse
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[2]
SRC = PROJECT / "android-launcher/native-shell/src/main"
JAVA = SRC / "java"
OWNED = JAVA / "dev/k770/nativeui/profiles"


def run(args):
    subprocess.run([str(x) for x in args], check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api35", action="store_true")
    args = parser.parse_args()
    javac = shutil.which("javac")
    java = shutil.which("java")
    if not javac or not java:
        raise RuntimeError("Existing declared Java 17 runtime is required")
    with tempfile.TemporaryDirectory(prefix="sony-profiles-check-") as temporary:
        output = Path(temporary)
        domain = output / "domain"
        domain.mkdir()
        run([javac, "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-d", domain,
             *[OWNED / name for name in ("ProfileModel.java", "ProfileStore.java", "ProfileApply.java")],
             JAVA / "dev/k770/nativeui/OriginalLanguage.java", HERE / "ProfileDomainTest.java"])
        run([java, "-cp", domain, "dev.k770.nativeui.profiles.ProfileDomainTest",
             SRC / "assets/sony/fs/tpa/preset/system/language/en.lng"])
        controller = output / "controller"
        controller.mkdir()
        run([javac, "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-classpath", domain,
             "-d", controller, *sorted((HERE / "host-stubs").rglob("*.java")),
             JAVA / "dev/k770/nativeui/SonyApp.java", JAVA / "dev/k770/nativeui/SonyEditor.java",
             OWNED / "SonyProfilesApp.java", HERE / "ProfileControllerTest.java"])
        run([java, "-cp", os.pathsep.join(map(str, (controller, domain))), "dev.k770.nativeui.profiles.ProfileControllerTest"])
        if args.api35:
            sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or
                       str(Path.home() / "AppData/Local/Android/Sdk"))
            android = sdk / "platforms/android-35/android.jar"
            aidls = sorted((sdk / "build-tools").glob("*/aidl.exe"))
            if not android.is_file() or not aidls:
                raise RuntimeError("Installed Android API35 and AIDL build tool required")
            cache = Path.home() / ".gradle/caches/modules-2/files-2.1/dev.rikka.shizuku"
            jars = []
            for module in ("api", "aidl", "shared", "provider"):
                archives = sorted((cache / module / "13.1.5").glob("*/*.aar"))
                if not archives:
                    raise RuntimeError(f"Existing declared official Shizuku {module}:13.1.5 cache unavailable")
                jar = output / f"{module}.jar"
                with zipfile.ZipFile(archives[0]) as archive:
                    jar.write_bytes(archive.read("classes.jar"))
                jars.append(jar)
            generated = output / "generated"
            generated.mkdir()
            run([aidls[-1], "-p" + str(sdk / "platforms/android-35/framework.aidl"),
                 "-I" + str(SRC / "aidl"), "-o" + str(generated),
                 SRC / "aidl/dev/k770/nativeui/settings/ISettingsService.aidl"])
            api = output / "api35"
            api.mkdir()
            run([javac, "-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:all",
                 "-classpath", os.pathsep.join(map(str, (android, *jars))),
                 "-sourcepath", os.pathsep.join(map(str, (JAVA, PROJECT / "android-launcher/app/src/main/java", generated))),
                 "-d", api, *sorted(OWNED.glob("*.java")), generated / "dev/k770/nativeui/settings/ISettingsService.java"])
            print("PASS all production profiles sources + real shared UI/settings dependencies compile against API35, Java8", flush=True)
    print("PASS temporary host/API compilation outputs removed; no Gradle, device or system-setting writes", flush=True)


if __name__ == "__main__":
    main()
