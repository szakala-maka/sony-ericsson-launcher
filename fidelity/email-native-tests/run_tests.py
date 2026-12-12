"""Compile Java 8 core and run loopback fixtures, then API35-focused javac.

Uses the existing JDK/Android SDK. No Gradle, device, credentials, or external server.
"""
from pathlib import Path
import tempfile
import os
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[3]
HERE = Path(__file__).resolve().parent

SOURCE = ROOT / "android-launcher/native-shell/src/main/java/dev/k770/nativeui"


def run(command):
    done = subprocess.run([str(s) for s in command], cwd=ROOT, capture_output=True, text=True)
    print(done.stdout, end="")
    if done.stderr:
        print(done.stderr, end="", file=sys.stderr)
    if done.returncode:
        raise SystemExit(done.returncode)
    return done.stdout.strip()


def main(OUT):
    classes = OUT / "core-classes"
    classes.mkdir(exist_ok=True)
    core = [p for p in (SOURCE / "email").glob("*.java") if p.name not in ("SonyEmailApp.java", "EmailStore.java")]
    run(["javac", "-encoding", "UTF-8", "--release", "8", "-d", classes, *core, HERE / "EmailCoreTest.java"])
    cert = OUT / "loopback-fixture.p12"
    if not cert.exists():
        run(["keytool", "-genkeypair", "-alias", "fixture", "-keyalg", "RSA", "-keysize", "2048", "-storetype", "PKCS12", "-keystore", cert,
             "-storepass", "fixture-only", "-keypass", "fixture-only", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "30", "-noprompt"])
    result = run(["java", "-cp", classes, "dev.k770.nativeui.email.EmailCoreTest", cert])
    host = [SOURCE / name for name in ("SonyApp.java", "OriginalSymbolPalette.java", "SonyEditor.java", "email/SonyEmailApp.java")]
    run(["javac", "-encoding", "UTF-8", "--release", "8", "-classpath", classes, "-d", classes,
         *host, *sorted((HERE / "stubs").rglob("*.java")), HERE / "EmailKeyTest.java"])
    run(["java", "-cp", classes, "dev.k770.nativeui.email.EmailKeyTest"])
    sdk = Path(os.environ.get("ANDROID_HOME", str(Path.home() / "AppData/Local/Android/Sdk")))
    android = sdk / "platforms/android-35/android.jar"
    existing = ROOT / "artifacts/android-launcher/native-shell/intermediates/javac/debug/compileDebugJavaWithJavac/classes"
    if not android.exists() or not existing.exists():
        raise SystemExit("API35 jar and existing shared shell classes are required for focused javac.")
    api_classes = OUT / "api35-classes"
    api_classes.mkdir(exist_ok=True)
    run(["javac", "-encoding", "UTF-8", "-source", "8", "-target", "8", "-classpath", os.pathsep.join(map(str, (android, existing))), "-d", api_classes,
         *sorted((SOURCE / "email").glob("*.java")), SOURCE / "SonyUi.java"])
    print("PASS API 35 focused javac")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory(dir=HERE) as out:
        main(Path(out))
