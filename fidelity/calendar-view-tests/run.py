"""Exercise the production renderer against a recording canvas with a JDK only."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

here = Path(__file__).resolve().parent
src = here.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/organizer"
sources = [src / "CalendarView.java", src / "OrganizerData.java", *here.glob("*.java")]
with TemporaryDirectory(dir=here) as output:
    run(["javac", "-encoding", "UTF-8", "--release", "8", "-d", output, *sources], check=True)
    run(["java", "-ea", "-cp", output, "dev.k770.nativeui.organizer.CalendarViewTest"], check=True)
