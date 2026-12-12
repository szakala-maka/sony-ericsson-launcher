"""VideoDJ host domain checks and focused real API35 compilation; no Gradle/device access."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[2]
SRC = PROJECT / "android-launcher/native-shell/src/main"
JAVA = SRC / "java"
OWNED = JAVA / "dev/k770/nativeui/videodj"

def run(args):
    subprocess.run([str(x) for x in args], check=True)

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api35", action="store_true")
    args = parser.parse_args()
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    with tempfile.TemporaryDirectory(prefix="sony-videodj-check-") as temporary:
        output = Path(temporary)
        domain = output / "domain"
        domain.mkdir()
        run([jdk / "javac.exe", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-d", domain,
             *[OWNED / name for name in ("VideoDjTimeline.java", "VideoDjProjectCodec.java", "VideoDjYuv.java")],
             JAVA / "dev/k770/nativeui/OriginalIcon.java", JAVA / "dev/k770/nativeui/OriginalPng.java",
             HERE / "VideoDjDomainTest.java"])
        run([jdk / "java.exe", "-cp", domain, "dev.k770.nativeui.videodj.VideoDjDomainTest", SRC / "assets/sony/bank"])
        if args.api35:
            sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
            android = sdk / "platforms/android-35/android.jar"
            cache = Path.home() / ".gradle/caches/modules-2/files-2.1/dev.rikka.shizuku"
            jars = []
            for module in ("api", "aidl", "shared", "provider"):
                archives = sorted((cache / module / "13.1.5").glob("*/*.aar"))
                if not archives:
                    raise RuntimeError(f"Declared Shizuku {module}:13.1.5 cache unavailable")
                jar = output / f"{module}.jar"
                with zipfile.ZipFile(archives[0]) as archive:
                    jar.write_bytes(archive.read("classes.jar"))
                jars.append(jar)
            generated = output / "generated"
            generated.mkdir()
            aidls = sorted((sdk / "build-tools").glob("*/aidl.exe"))
            run([aidls[-1], "-p" + str(sdk / "platforms/android-35/framework.aidl"),
                 "-I" + str(SRC / "aidl"), "-o" + str(generated),
                 SRC / "aidl/dev/k770/nativeui/settings/ISettingsService.aidl"])
            api = output / "api35"
            api.mkdir()
            run([jdk / "javac.exe", "-encoding", "UTF-8", "-source", "8", "-target", "8", "-Xlint:all",
                 "-classpath", os.pathsep.join(map(str, (android, *jars))),
                 "-sourcepath", os.pathsep.join(map(str, (JAVA, PROJECT / "android-launcher/app/src/main/java", generated))),
                 "-d", api, *sorted(OWNED.glob("*.java")), generated / "dev/k770/nativeui/settings/ISettingsService.java"])
            android_test = sdk / "platforms/android-35/optional/android.test.runner.jar"
            android_base = sdk / "platforms/android-35/optional/android.test.base.jar"
            run([jdk / "javac.exe", "-encoding", "UTF-8", "-source", "8", "-target", "8",
                 "-classpath", os.pathsep.join(map(str, (api, android, android_test, android_base))),
                 "-d", api, HERE / "VideoDjDeviceTest.java"])
            print("PASS complete VideoDJ production sources with actual shared dependencies compile against API35/Java8", flush=True)
    print("PASS temporary host/API compile outputs removed; no build, install or device commands", flush=True)

if __name__ == "__main__":
    main()
