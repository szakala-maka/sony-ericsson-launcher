"""Archive refusal and real-source checks; no filesystem writes."""
import io
import json
import stat
import struct
import sys
import tarfile
import unittest
import warnings
import zipfile

sys.dont_write_bytecode = True
from extract_customization import (ROOT, SOURCE, ALLOWED, archive_name, zip_members,
                                   tar_members, theme_bindings, xml_root, gif_metadata,
                                   new_output, Image, sha)


def zip_bytes(entries):
    output = io.BytesIO()
    with warnings.catch_warnings():
        warnings.simplefilter("ignore", UserWarning)
        with zipfile.ZipFile(output, "w") as archive:
            for name, body in entries:
                archive.writestr(name, body)
    return output.getvalue()


def tar_bytes(entries, link=False):
    output = io.BytesIO()
    with tarfile.open(fileobj=output, mode="w", format=tarfile.USTAR_FORMAT) as archive:
        for name, body in entries:
            info = tarfile.TarInfo(name)
            info.size = len(body)
            if link:
                info.type = tarfile.SYMTYPE
                info.linkname = "outside"
                info.size = 0
            archive.addfile(info, io.BytesIO(body))
    return output.getvalue()


class Checks(unittest.TestCase):
    def test_names(self):
        for name in ("../escape", "/absolute", "x/../y", "x/./y", "x//y", "C:/drive", "x:y",
                     "foo\\bar", "NUL", "com1.xml", "trailing. ", "x/", "x\x00y"):
            with self.subTest(name=name), self.assertRaises(ValueError):
                archive_name(name)
        self.assertEqual(archive_name("tpa/custom/Theme_Sony Ericsson_6024.1.thm"),
                         "tpa/custom/Theme_Sony Ericsson_6024.1.thm")

    def test_zip_duplicate_and_case_alias(self):
        for names in (("a", "a"), ("A", "a")):
            with self.subTest(names=names), self.assertRaisesRegex(ValueError, "Duplicate"):
                zip_members(zip_bytes([(n, b"x") for n in names]))

    def test_zip_parent_conflicts(self):
        for names in (("x", "x/y"), ("x/y", "x")):
            with self.subTest(names=names), self.assertRaisesRegex(ValueError, "conflict"):
                zip_members(zip_bytes([(n, b"x") for n in names]))

    def test_zip_traversal_and_link(self):
        with self.assertRaises(ValueError):
            zip_members(zip_bytes([("../escape", b"x")]))
        info = zipfile.ZipInfo("symlink")
        info.create_system = 3
        info.external_attr = (stat.S_IFLNK | 0o777) << 16
        with self.assertRaisesRegex(ValueError, "link"):
            zip_members(zip_bytes([(info, b"target")]))

    def test_zip_local_central_disagreement_and_crc(self):
        original = zip_bytes([("a", b"abc")])
        altered = bytearray(original)
        altered[30] = ord("b")
        with self.assertRaisesRegex(ValueError, "metadata"):
            zip_members(bytes(altered))
        altered = bytearray(original)
        altered[31] ^= 1
        with self.assertRaises(zipfile.BadZipFile):
            zip_members(bytes(altered))

    def test_tar_traversal_links_duplicates_and_extensions(self):
        for entries, link in (([("../escape", b"x")], False), ([("a", b"")], True),
                              ([("A", b"a"), ("a", b"b")], False)):
            with self.subTest(entries=entries, link=link), self.assertRaises(ValueError):
                tar_members(tar_bytes(entries, link))
        output = io.BytesIO()
        with tarfile.open(fileobj=output, mode="w", format=tarfile.PAX_FORMAT) as archive:
            entry = tarfile.TarInfo("a")
            entry.pax_headers = {"comment": "indirection"}
            archive.addfile(entry)
        with self.assertRaisesRegex(ValueError, "extensions"):
            tar_members(output.getvalue())

    def test_tar_checksum_ranges_and_tail(self):
        original = tar_bytes([("a", b"abc")])
        altered = bytearray(original)
        altered[0] ^= 1
        with self.assertRaises(tarfile.InvalidHeaderError):
            tar_members(bytes(altered))
        for altered in (original[:700], original[:1024], original[:-1], original[:-1] + b"x"):
            with self.subTest(size=len(altered)), self.assertRaises(ValueError):
                tar_members(altered)

    def test_tar_legal_nonzero_padding_is_preserved(self):
        altered = bytearray(tar_bytes([("a", b"abc")]))
        altered[515] = 123
        records = tar_members(bytes(altered))
        self.assertEqual(records[0][1], b"abc")
        self.assertEqual(records[0][0]["padding_nonzero_bytes"], 1)
        self.assertEqual(records[0][0]["padding_offset"], 515)

    def test_xml_dtd_and_utf16_rejected(self):
        data = b'<!DOCTYPE x [<!ENTITY a "expanded">]><x>&a;</x>'
        for body in (data, data.decode().encode("utf-16")):
            with self.assertRaises((ValueError, UnicodeError)):
                xml_root(body)

    def test_exact_xml_binding_and_missing_source(self):
        data = b'<Sony_Ericsson_theme version="4.5"><Desktop_higlight_image Source="2gif+AF8-36.png"/></Sony_Ericsson_theme>'
        binding = theme_bindings(data, {"2gif+AF8-36.png"})["bindings"][0]
        span = binding["attribute_value_spans"]["Source"]
        self.assertEqual(data[span["offset"]:span["offset"] + span["bytes"]], b"2gif+AF8-36.png")
        with self.assertRaisesRegex(ValueError, "absent"):
            theme_bindings(data, set())

    def test_output_confinement_and_no_overwrite(self):
        with self.assertRaises(ValueError):
            new_output(ROOT / "outside")
        with self.assertRaises(ValueError):
            new_output(ALLOWED / ".." / "escape")
        manifest = ALLOWED / "manifest.json"
        before = manifest.read_bytes()
        with self.assertRaises(FileExistsError):
            new_output(ALLOWED)
        self.assertEqual(manifest.read_bytes(), before)

    def test_actual_original_source(self):
        data = (ROOT / SOURCE).read_bytes()
        self.assertEqual(sha(data), "eb19fe671ccf24d259375ca6a9bf9b77d1e59a90af61db09fd0faeedc3c2a3a4")
        archive = zip_members(data)
        self.assertEqual(len(archive), 21)
        self.assertEqual(sum(not r[0]["directory"] for r in archive), 18)
        theme = next(r for r in archive if r[0]["name"].endswith(".thm"))
        self.assertEqual(sha(theme[1]), "759cf1a913209efead410c931f3f8c4c907926ce392b1b0e2a5186d111c84a2a")
        self.assertEqual(len(theme[2]), 22)
        members = {r["name"]: body for r, body in theme[2]}
        self.assertEqual(len(theme_bindings(members["Theme.xml"], members)["bindings"]), 87)
        gif = gif_metadata(members["standby+AF8-animation.gif"])
        self.assertEqual(len(gif["frames"]), 51)
        self.assertEqual(gif["loop_count"], 0)
        self.assertTrue(all(f["delay_ms"] == 0 and f["disposal"] == 1 for f in gif["frames"]))


if __name__ == "__main__":
    unittest.main(verbosity=2)
