"""Run SongPrint's Java 8 host checks. Decode only the bundled alarm, in memory."""
import argparse
from pathlib import Path
import shutil
import subprocess
import tempfile

here = Path(__file__).resolve().parent
main = here.parents[1] / "native-shell/src/main"
source = main / "java/dev/k770/nativeui/media/SongPrint.java"
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("--synthetic-only", action="store_true", help="Run without FFmpeg")
args = parser.parse_args()
audio = b""
if not args.synthetic_only:
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        parser.error("FFmpeg required for the Wonderful alarm test. Use --synthetic-only to skip it.")
    audio = subprocess.check_output([
        ffmpeg, "-nostdin", "-v", "error", "-i", main / "res/raw/alarm_wonderful.m4a",
        "-ac", "1", "-ar", "8000", "-f", "s16le", "pipe:1",
    ])
    if len(audio) < 12 * 8000 * 2:
        parser.error("Unexpectedly short Wonderful alarm")

with tempfile.TemporaryDirectory(dir=here) as work:
    subprocess.run(["javac", "--release", "8", "-Xlint:all", "-Werror", "-d", work,
                    source, here / "SongPrintTest.java"], check=True)
    subprocess.run(["java", "-ea", "-Xmx64m", "-cp", work,
                    "dev.k770.nativeui.media.SongPrintTest"], input=audio, check=True)
