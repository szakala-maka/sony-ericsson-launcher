"""Exercise the actual Java THM parser using factory themes and in-memory archives."""
from io import BytesIO
from pathlib import Path
import subprocess
import tarfile
import tempfile

ROOT = Path(__file__).resolve().parents[2] / "native-shell/src/main"
ASSETS = ROOT / "assets/sony"
PARSER = ROOT / "java/dev/k770/nativeui/OriginalTheme.java"


def archive(rows):
    out = BytesIO()
    with tarfile.open(fileobj=out, mode="w", format=tarfile.USTAR_FORMAT) as tar:
        for name, data in rows:
            info = tarfile.TarInfo(name)
            if data is None:
                info.type = tarfile.SYMTYPE
                info.linkname = "Theme.xml"
                tar.addfile(info)
            else:
                info.size = len(data)
                tar.addfile(info, BytesIO(data))
    return out.getvalue()


def run():
    xml = b'<Sony_Ericsson_theme version="4.5"><Text Color="#123456"/></Sony_Ericsson_theme>'
    with tempfile.TemporaryDirectory() as output:
        folder = Path(output)
        check = Path(__file__).with_name("ThemeTest.java")
        subprocess.run(["javac", "--release", "8", "-d", output, PARSER, check], check=True)
        valid = archive([("./theme.xml", xml)])
        bad = [
            valid[:300], b"X" + valid[1:], valid + b"x",
            archive([("Theme.xml", xml), ("Theme.xml", xml)]),
            archive([("Theme.xml", xml), ("../escape.png", b"no")]),
            archive([("Theme.xml", xml), ("/absolute.png", b"no")]),
            archive([("Theme.xml", xml), ("link", None)]),
            archive([("Theme.xml", b"<!DOCTYPE x>" + xml)]),
            archive([("Theme.xml", b"<Other/>")]),
            archive([("Theme.xml", b"\xca" + xml)]),
            archive([("Theme.xml", b" " * (257 * 1024) + xml)]),
        ]
        for n, data in enumerate([valid] + bad):
            (folder / f"{n}.thm").write_bytes(data)
        subprocess.run(["java", "-cp", output, "ThemeTest", ASSETS, output, str(len(bad))], check=True)


if __name__ == "__main__":
    run()
