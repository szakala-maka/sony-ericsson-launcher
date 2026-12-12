"""Compile and run the real stopwatch renderer and asset decoders with a JDK."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

here = Path(__file__).resolve().parent
main = here.parents[1] / "native-shell/src/main"
src = main / "java/dev/k770/nativeui"
frames = here.parents[2] / "artifacts/native-offline-exhaustive/utilities-live"
sources = [src / name for name in (
    "organizer/StopwatchView.java", "organizer/OrganizerData.java",
    "OriginalIcon.java", "OriginalPng.java", "OriginalLanguage.java",
)]
with TemporaryDirectory(dir=here) as output:
    run(["javac", "-encoding", "UTF-8", "--release", "8", "-d", output,
         *sources, *here.glob("*.java")], check=True)
    run(["java", "-ea", "-cp", output, "StopwatchViewTest",
         main / "assets/sony", frames], check=True)
