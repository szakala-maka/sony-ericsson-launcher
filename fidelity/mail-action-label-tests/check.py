"""Compile against production SonyUi and run host checks on the six original packs."""
import os
from pathlib import Path
import subprocess
import tempfile


def main():
    here = Path(__file__).resolve().parent
    launcher = here.parents[1]
    src = launcher / "native-shell/src/main/java"
    ui = src / "dev/k770/nativeui"
    labels = ui / "messages/MailActionLabels.java"
    sdk = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"])
    android = sdk / "platforms/android-35/android.jar"
    sourcepath = os.pathsep.join(map(str, (src, launcher / "app/src/main/java")))
    compiler = ["javac", "--release", "8", "-encoding", "UTF-8"]
    with tempfile.TemporaryDirectory(dir=here) as work:
        host = Path(work) / "host"
        subprocess.run([*compiler, "-cp", android, "-sourcepath", sourcepath, "-d",
                        Path(work) / "production", labels], check=True)
        print("PASS MailActionLabels against Android API 35 with Java 8", flush=True)
        stub = here.parent / "message-tone-label-tests/SonyUi.java"
        subprocess.run([*compiler, "-Xlint:all", "-d", host, labels, ui / "OriginalLanguage.java",
                        stub, here / "MailActionLabelsTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", host, "dev.k770.nativeui.messages.MailActionLabelsTest",
                        src.parent / "assets/sony/fs/tpa/preset/system/language"], check=True)


if __name__ == "__main__":
    main()
