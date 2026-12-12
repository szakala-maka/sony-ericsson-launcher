"""Run the counters on the host. --api35 also checks the actual Android integration."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
root = here.parents[2]
main = root / "android-launcher/native-shell/src/main"
ui = main / "java/dev/k770/nativeui"
sources = sorted((ui / "counters").glob("*.java"))
sources.append(main.parent / "androidTest/java/dev/k770/nativeui/counters/CounterFixture.java")
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--api35", action="store_true")
args = parser.parse_args()
with tempfile.TemporaryDirectory(dir=here) as folder:
    output = Path(folder)
    if args.api35:
        sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
        jar = sdk / "platforms/android-35/android.jar"
        classes = root / "artifacts/android-launcher/native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
        if not jar.is_file() or not (classes / "dev/k770/nativeui/SonyUi.class").is_file():
            raise SystemExit("API 35 and cached native-shell debug classes required")
        subprocess.run(["javac", "-source", "8", "-target", "8", "-encoding", "UTF-8", "-Xlint:all,-options",
                        "-cp", os.pathsep.join(map(str, (jar, classes))), "-d", output / "api35",
                        ui / "SonyApp.java", ui / "SonyUi.java", ui / "MenuMotion.java", ui / "NativeArtwork.java",
                        ui / "PhoneLanguage.java", ui / "SonyLanguagePack.java", ui / "OriginalLanguage.java",
                        ui / "NativeChrome.java", *sources], check=True)
        print("PASS counters Java 8 / API 35", flush=True)

    stubs = here.parent / "status-native-tests/host-stubs/android"
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", output / "host",
                    stubs / "graphics/Paint.java", stubs / "graphics/Color.java", stubs / "content/Intent.java",
                    *sorted((here / "host-stubs").rglob("*.java")), *sources, ui / "SonyApp.java",
                    ui / "OriginalLanguage.java", ui / "OriginalSymbolTable.java", ui / "OriginalIcon.java",
                    ui / "OriginalPng.java", here / "CounterHostTest.java"], check=True)
    subprocess.run(["java", "-ea", "-cp", output / "host", "dev.k770.nativeui.counters.CounterHostTest",
                    main / "assets/sony", root / "artifacts/native-offline-exhaustive/settings-deep-b/step-266.png"],
                   check=True, timeout=30)
