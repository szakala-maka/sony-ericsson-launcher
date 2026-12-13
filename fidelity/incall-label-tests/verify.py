"""Host-only checks against all six packaged K770 language banks."""
from pathlib import Path
import subprocess
import tempfile


HERE = Path(__file__).resolve().parent
MAIN = HERE.parents[1] / "native-shell/src/main"
UI = MAIN / "java/dev/k770/nativeui"


def main():
    with tempfile.TemporaryDirectory(dir=HERE) as output:
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all",
                        "-d", output, UI / "OriginalLanguage.java", UI / "phone/InCallLabels.java",
                        HERE / "SonyUi.java", HERE / "InCallLabelsTest.java"], check=True)
        subprocess.run(["java", "-cp", output, "dev.k770.nativeui.phone.InCallLabelsTest",
                        MAIN / "assets/sony/fs/tpa/preset/system/language"], check=True)


if __name__ == "__main__":
    main()
