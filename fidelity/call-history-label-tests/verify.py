"""Compile the call history labels with host doubles and check the original assets."""
from pathlib import Path
import subprocess
import tempfile


HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
MAIN = ROOT / "android-launcher/native-shell/src/main"
UI = MAIN / "java/dev/k770/nativeui"
ORACLE = ROOT / "artifacts/native-offline-exhaustive/settings-final-01"


def main():
    with tempfile.TemporaryDirectory(prefix="call-history-labels-") as directory:
        sources = [UI / f"Original{name}.java" for name in ("Language", "Theme", "Icon", "Png")]
        sources.append(UI / "phone/CallHistoryLabels.java")
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", directory,
                        *sources, *sorted(HERE.glob("*.java"))], check=True)
        subprocess.run(["java", "-cp", directory, "dev.k770.nativeui.phone.CallHistoryLabelTest",
                        MAIN / "assets/sony", ORACLE], check=True)


if __name__ == "__main__":
    main()
