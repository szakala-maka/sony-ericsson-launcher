"""Run with the project Python and JDK 17. Does not launch a device or Gradle."""
from pathlib import Path
import subprocess

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[2]
SRC = ROOT / "android-launcher/native-shell/src/main/java/dev/k770/nativeui"
OUT = ROOT / "artifacts/android-launcher/setup-art-study/classes"
OUT.mkdir(parents=True, exist_ok=True)
sources = [*HERE.glob("*.java"), SRC / "setup/SetupArtwork.java",
           *(SRC / (name + ".java") for name in
             ("OriginalIcon", "OriginalPng", "OriginalGif", "OriginalTheme"))]
subprocess.run(["javac", "-encoding", "UTF-8", "-d", OUT, *sources], cwd=ROOT, check=True)
subprocess.run(["java", "-Djava.awt.headless=true", "-cp", OUT, "SetupArtworkTest"],
               cwd=ROOT, check=True)
