"""Run the real controller and status reader with host doubles, optionally compile against Android 35."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

here = Path(__file__).resolve().parent
root = here.parents[2]
main = root / "android-launcher/native-shell/src/main"
ui = main / "java/dev/k770/nativeui"
sources = sorted((ui / "status").glob("*.java"))
artifacts = root / "artifacts/android-launcher"
study = artifacts / "status-study"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--api35", action="store_true", help="Requires the existing native-shell debug class output")
args = parser.parse_args()
study.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(dir=study) as folder:
    output = Path(folder)
    host = output / "host"
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", host,
                    *sorted((here / "host-stubs").rglob("*.java")), *sources,
                    ui / "SonyApp.java", ui / "OriginalLanguage.java", ui / "OriginalSymbolTable.java",
                    ui / "OriginalMenu.java", here / "StatusHostTest.java"], check=True)
    subprocess.run(["java", "-cp", host, "dev.k770.nativeui.status.StatusHostTest",
                    main / "assets/sony"], check=True)
    if args.api35:
        sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
        jar = sdk / "platforms/android-35/android.jar"
        classes = artifacts / "native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
        if not jar.is_file() or not (classes / "dev/k770/nativeui/NativeArtwork.class").is_file():
            raise SystemExit("Install API 35 and build native-shell debug once before --api35")
        subprocess.run(["javac", "-source", "8", "-target", "8", "-encoding", "UTF-8", "-Xlint:all,-options",
                        "-cp", os.pathsep.join(map(str, (jar, classes))), "-d", output / "api35",
                        ui / "SonyApp.java", ui / "SonyUi.java", ui / "MenuMotion.java",
                        ui / "NativeArtwork.java", ui / "PhoneLanguage.java", ui / "SonyLanguagePack.java",
                        ui / "OriginalLanguage.java", ui / "NativeChrome.java", *sources], check=True)
        print("PASS Phone status API 35 compile with SonyUi and cached shell dependencies")
