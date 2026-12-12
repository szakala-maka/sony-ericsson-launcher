"""Exercise the actual Java THM parser using factory themes and in-memory archives."""
from io import BytesIO
from pathlib import Path
import gzip
import subprocess
import tarfile
import tempfile
import zlib

ROOT = Path(__file__).resolve().parents[2] / "native-shell/src/main"
ASSETS = ROOT / "assets/sony"
PARSER = ROOT / "java/dev/k770/nativeui/OriginalTheme.java"


def archive(rows, *, pax=False, dialect=tarfile.USTAR_FORMAT):
    out = BytesIO()
    with tarfile.open(fileobj=out, mode="w", format=tarfile.PAX_FORMAT if pax else dialect) as tar:
        for name, data, *kind in rows:
            info = tarfile.TarInfo(name)
            if pax:
                info.mtime = 1730000000.125
            if kind:
                info.type = kind[0]
            elif name.endswith("/"):
                info.type = tarfile.DIRTYPE
            if info.type in (tarfile.SYMTYPE, tarfile.LNKTYPE):
                info.linkname = "Theme.xml"
            info.size = len(data)
            tar.addfile(info, BytesIO(data))
    return out.getvalue()


def wrap_originals(folder):
    originals = [ASSETS / "custom/Theme_Sony Ericsson_6024.1.thm",
                 *(ASSETS / "fs/tpa/user/theme").glob("*.thm")]
    for path in originals:
        with tarfile.open(path) as tar:
            rows = [("./", b""), ("./Café/", b""), ("./Café/Pack/", b"")]
            for entry in tar:
                name = "THEME.XML" if entry.name == "Theme.xml" else entry.name
                rows.append(("./Café/Pack/./" + name, tar.extractfile(entry).read()))
            if path.name == "Aperture.thm":
                changed = bytearray(tar.extractfile("Theme.xml").read())
                changed[35] ^= 1  # Same length and stray CA, different digest.
                (folder / "bad-digest.thm").write_bytes(archive([("Theme.xml", changed)]))
        (folder / path.name).write_bytes(archive(rows, pax=True))


def run():
    xml = b'<Sony_Ericsson_theme version="4.5"><Text Color="#123456"/></Sony_Ericsson_theme>'
    with tempfile.TemporaryDirectory(dir=Path(__file__).parent) as output:
        folder = Path(output)
        check = Path(__file__).with_name("ThemeTest.java")
        subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", output, PARSER,
                        check, check.parent.parent / "ThemeFormatTest.java"], check=True)
        subprocess.run(["java", "-cp", output, "dev.k770.nativeui.ThemeFormatTest", ASSETS], check=True)
        wrap_originals(folder)
        valid = archive([("./theme.xml", xml)])
        (folder / "color.thm").write_bytes(valid)
        for encoding, bom in [("utf-16-le", b"\xff\xfe"), ("utf-16-be", b"\xfe\xff")]:
            variant = xml.decode().replace("Sony_Ericsson_theme", "Sony_Ericsson_Theme")
            (folder / f"{encoding}.thm").write_bytes(archive([("Theme.xml", bom + variant.encode(encoding))]))
        source = b'<Standby_image Source="./art/./one.png"/>'
        desktop = b'<Desktop_style Type="File" Source="./Else/Aperture_desktop.swf"/>'
        images = xml.replace(b"</Sony", source + desktop + b"</Sony")
        base = "nested/" + "a" * 94 + "/"
        nested = [("./", b""), ("./" + base, b""), ("./" + base + "./THEME.xml", b"\xef\xbb\xbf" + images),
                  (base + "Art/ONE.png", b"right"), ("art/one.png", b"wrong")]
        (folder / "nested.thm").write_bytes(archive(nested))
        (folder / "missing.thm").write_bytes(archive(nested[:-2] + nested[-1:]))
        (folder / "windows.thm").write_bytes(archive([
            ("Theme.xml", images.replace(b"./art/./", b".\\art\\")), ("art/one.png", b"right")]))
        bindings = [("Theme.xml", images), ("art/one.png", b"right")]
        compressed = gzip.compress(archive(bindings))
        (folder / "gzip.thm").write_bytes(compressed)
        header = compressed[:3] + b"\x1e" + compressed[4:10] + b"\x02\x00hiName.thm\0Comment\0"
        decorated = header + (zlib.crc32(header) & 65535).to_bytes(2, "little") + compressed[10:]
        (folder / "gzip-header.thm").write_bytes(decorated)
        # GNU truncates the placeholder in the middle of the two-byte accented letter.
        long_base = "a" * 99 + "é/" + "b" * 142 + "/"
        gnu = archive([(long_base, b""), *((long_base + name, data) for name, data in bindings)],
                      dialect=tarfile.GNU_FORMAT)
        (folder / "gnu.thm").write_bytes(gnu)
        (folder / "gnu-gzip.thm").write_bytes(gzip.compress(gnu))
        variant = images.replace(b'version=', b'Version=').replace(b'Source=', b'source=').replace(
            b'Color="#123456"', b'COLOR=" 123456 "')
        (folder / "attrs.xml").write_bytes(variant)
        (folder / "attrs.thm").write_bytes(archive([("Theme.xml", variant), bindings[1]]))
        limit = 8 * 1024 * 1024
        (folder / "limit.thm").write_bytes(valid.ljust(limit, b"\0"))
        (folder / "gzip-limit.thm").write_bytes(gzip.compress(valid.ljust(limit, b"\0")))
        full = [("theme.xml", xml.ljust(256 * 1024)), *((str(i), b"") for i in range(511))]
        (folder / "full.thm").write_bytes(archive(full, pax=True))
        member = ("Theme.xml", xml)
        dtd = b'<!DOCTYPE Sony_Ericsson_theme [<!ENTITY x SYSTEM "file:///unused">]>' + xml
        pax = archive([member], pax=True)
        def long_record(data):
            return ("././@LongLink", data, tarfile.GNUTYPE_LONGNAME)

        alias = long_record(b"alias\0")
        bad = [
            compressed[:-1], compressed[:-8] + bytes([compressed[-8] ^ 1]) + compressed[-7:],
            compressed + b"x", compressed + gzip.compress(b""), compressed[:-4] + bytes(4),
            decorated.replace(b"Name.thm", b"Same.thm"), compressed[:3] + b"\xe0" + compressed[4:],
            compressed[:3] + b"\x08" + compressed[4:10] + b"no terminator",
            gzip.compress(valid.ljust(limit + 1, b"\0")), gzip.compress(valid + b"x"),
            gzip.compress(valid.ljust(limit, b"\0"), compresslevel=0),
            archive([member, alias]), archive([member, alias, alias, ("x", b"")]),
            archive([member, alias, ("../placeholder", b"")]),
            archive([member, alias, ("x", b"", tarfile.SYMTYPE)]),
            archive([member, long_record(b"./Theme.xml\0"), ("x", b"")]),
            archive([member, ("link", b"other\0", tarfile.GNUTYPE_LONGLINK), ("x", b"")]),
            archive([member, alias])[:2048] + pax,
            pax[:1024] + archive([alias, member]),
            archive([("Theme.xml", variant.replace(b"source=", b'Source="x" source='))]),
            archive([("Theme.xml", variant.replace(b"COLOR=", b'Color="x" COLOR='))]),
            archive([("Theme.xml", variant.replace(b"Version=", b'version="x" Version='))]),
            archive([("Theme.xml", variant.replace(b"./art/./one.png", b"../bad"))]),
            valid[:300], b"X" + valid[1:], valid + b"x",
            valid.ljust(limit + 1, b"\0"),
            archive(full + [("extra", b"")], pax=True),
            archive([member, member]), archive([member, ("./Theme.xml", xml)]),
            archive([member, ("second/theme.xml", xml)]),
            archive([member, ("link", b"", tarfile.SYMTYPE)]),
            archive([member, ("link", b"", tarfile.LNKTYPE)]),
            archive([member, ("dir/", b"payload")]),
            archive([member, ("../escape/", b"")]),
            archive([("Theme.xml", dtd)]),
            archive([("Theme.xml", dtd.decode().encode("utf-16"))]),
            archive([("Theme.xml", b"<Other/>")]),
            archive([("Theme.xml", b"\xca" + xml)]),
            archive([("Theme.xml", xml.ljust(256 * 1024 + 1))]),
            archive(nested + [(base + "ART/One.png", b"ambiguous")]),
            valid[:1024] + pax[:1024] + bytes(1024), pax[:1024] + pax,
            pax.replace(b"mtime=", b"size=="), pax[:512] + b"99" + pax[514:],
            valid[:1024] + pax.replace(b"mtime=", b"path=/"),
            valid[:1024] + pax.replace(b"mtime=", b"path=\0"),
            archive([member, ("a/../café", b"x")], pax=True),
            archive([member, ("f" * 257, b"x")], pax=True),
            archive([member, ("pax", bytes(4097), tarfile.XHDTYPE), ("f", b"x")]),
            archive([member, ("bad\\path", b"x")]),
            archive([("Theme.xml", images.replace(b"./art/./one.png", b"..\\unsafe.png"))]),
        ]
        for data in (b"", b"\0", b"no terminator", b"a\0b\0", b"\xff\0", b"x" * 257 + b"\0",
                     b"../escape\0", b"dir/../x\0", b"/root\0", b"C:/bad\0", b"x\\y\0", b"a\nb\0"):
            bad.append(archive([member, long_record(data), ("safe", b"")]))
        for unsafe in ("../escape.png", "/absolute.png", "C:/bad", "one//two", "././dir/../x", "x/."):
            bad.append(archive([member, (unsafe, b"no")]))
            bad.append(archive([("Theme.xml", images.replace(b"./art/./one.png", unsafe.encode()))]))
        for n, data in enumerate(bad):
            (folder / f"bad-{n}.thm").write_bytes(data)
        subprocess.run(["java", "-cp", output, "ThemeTest", ASSETS, output], check=True)


if __name__ == "__main__":
    run()
