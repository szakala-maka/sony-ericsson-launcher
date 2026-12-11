"""Bounded format/corruption/path checks. No filesystem writes."""
import io
import sys
import unittest

sys.dont_write_bytecode = True
from extract_resources import Image, image_end, decode_wbmp, safe_parts, new_root, ALLOWED, sha


class Checks(unittest.TestCase):
    def test_formats_with_nonimage_suffix(self):
        for kind in ("PNG", "GIF", "JPEG", "BMP"):
            with self.subTest(kind=kind):
                stream = io.BytesIO()
                Image.new("RGB", (7, 5), (12, 34, 56)).save(stream, format=kind)
                data = stream.getvalue()
                self.assertEqual(image_end(b"prefix" + data + b"suffix", 6, kind), 6 + len(data))
                with self.assertRaises((ValueError, IndexError)):
                    image_end(data[:-1], 0, kind)

    def test_png_corruption(self):
        stream = io.BytesIO()
        Image.new("RGB", (3, 3)).save(stream, format="PNG")
        data = bytearray(stream.getvalue())
        data[20] ^= 1
        with self.assertRaisesRegex(ValueError, "CRC"):
            image_end(bytes(data), 0, "PNG")

    def test_animated_gif(self):
        stream = io.BytesIO()
        first = Image.new("RGB", (8, 8), "red")
        second = Image.new("RGB", (8, 8), "blue")
        first.save(stream, format="GIF", save_all=True, append_images=[second], duration=[30, 70], loop=0)
        data = stream.getvalue()
        self.assertEqual(image_end(data + b"tail", 0, "GIF"), len(data))

    def test_wbmp_bit_order_polarity_and_padding(self):
        class Capture:
            def put(self, name, data):
                self.data = data
                return {"path": name}
        capture = Capture()
        result = decode_wbmp(capture, "test", bytes([0, 0, 9, 1, 0x80, 0x80]))
        with Image.open(io.BytesIO(capture.data)) as image:
            rgb = image.convert("RGB")
            pixels = [rgb.getpixel((x, 0)) for x in range(rgb.width)]
        self.assertEqual(pixels, [(0, 0, 0)] + [(255, 255, 255)] * 7 + [(0, 0, 0)])
        self.assertEqual((result["width"], result["height"]), (9, 1))
        with self.assertRaisesRegex(ValueError, "length"):
            decode_wbmp(capture, "test", bytes([0, 0, 9, 1, 0x80]))

    def test_unsafe_names_and_output(self):
        for value in ("../escape", "/absolute", "C:/drive", "foo\\bar", "NUL", "x:y", "trailing. "):
            with self.subTest(value=value), self.assertRaises(ValueError):
                safe_parts(value)
        with self.assertRaises(ValueError):
            new_root(ALLOWED.parent / "outside")
        with self.assertRaises(ValueError):
            new_root(ALLOWED)


if __name__ == "__main__":
    unittest.main()
