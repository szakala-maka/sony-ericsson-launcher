"""Read-only W15 replay against preserved originals and decoded firmware icons."""
from functools import lru_cache
from pathlib import Path
import hashlib
import sys

sys.dont_write_bytecode = True
HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE.parent / "editor-firmware-study"))
from search_bank import ASSETS, ROOT, Image, decode, np, quant

CAP = ROOT / "artifacts"
GENERAL = CAP / "native-offline-settings/third"
BASE = CAP / "native-offline-exhaustive"
SMS = BASE / "settings-finish-ui-reference-05"
EDIT = CAP / "native-offline-editors/first"
PIM = BASE / "pim-deep-01"
TEXT = BASE / "text-input-final-01"
ALARM = BASE / "alarms-deep-retry"
COUNTS = {58912: 256, 58913: 256, 58916: 268, 58914: 128, 60983: 128, 60188: 3462}
sources = set()


def step(folder, n):
    return folder / f"step-{n:03}.png"


@lru_cache(None)
def frame(path):
    sources.add(path)
    with Image.open(path) as im:
        assert im.size == (240, 320)
        return np.asarray(im.convert("RGB"))


def bank(i):
    path = ASSETS / "bank" / f"{i}.icn"
    sources.add(path)
    return path.read_bytes()


def match(path, i, x, y):
    a = decode(bank(i))
    h, w = a.shape[:2]
    assert (w, h) == ((110, 80) if i == 60188 else (25, 25) if i in COUNTS else (30, 24))
    opaque = a[:, :, 3] == 255
    assert opaque.sum() == COUNTS.get(i, 600)
    expected = quant(a[opaque, :3][:, ::-1])
    actual = frame(path)[y:y+h, x:x+w][opaque]
    assert np.array_equal(expected, actual), (path, i, x, y, (actual != expected).any(1).sum())


def rows(path, ids, x=18, top=90):
    for j, i in enumerate(ids):
        match(path, i, x, top + j * 31)


def solid(path, box, rgb):
    x, y, r, b = box
    assert np.all(frame(path)[y:b, x:r] == rgb), (path, box, rgb)


def verify():
    on, off = 58914, 60983
    assert bank(58912) == bank(58913)
    for name in ("076-writing-language-list", "079-writing-all-restored"):
        rows(GENERAL / (name + ".png"), [58916] * 7, 4, 68)
    # 077 is still fading in below English.
    rows(GENERAL / "077-writing-language-saved.png", [58916], 4, 68)
    rows(GENERAL / "078-writing-language-restored.png", [58912, 58913] + [58916] * 5, 4, 68)
    for path in (SMS / "sms-hash-held.png", step(TEXT, 8), step(ALARM, 94)):
        rows(path, [on] + [off] * 5)
    rows(step(TEXT, 9), [off] * 6)
    rows(step(TEXT, 14), [off] * 3 + [on, off])
    rows(step(TEXT, 15), [off] * 5 + [on])
    rows(step(ALARM, 95), [off] * 5)
    for path, top in ((SMS / "sms-hash-held.png", 82), (step(TEXT, 9), 110)):
        solid(path, (219, top + 1, 220, top + 159), (213, 214, 213))
        solid(path, (219, top + 159, 220, top + 160), (148, 149, 148))
    for path in (SMS / "dictionary-options.png", EDIT / "69-dictionary-choices.png",
                 EDIT / "70-dictionary-off-selected.png", step(PIM, 97), step(PIM, 98)):
        rows(path, [on, off])
    for name, mode in (("sms-continue", 60323), ("dictionary-off", 60323),
                       ("sms-off-first-letter", 60318)):
        match(SMS / (name + ".png"), mode, 138, 32)
    match(SMS / "sms-continue.png", 60322, 169, 32)
    for name in ("dictionary-off", "sms-off-first-letter"):
        solid(SMS / (name + ".png"), (169, 32, 199, 56), (213, 214, 222))
    for path in (SMS / "smsc-editor.png", SMS / "phone-number-editor.png", step(ALARM, 97)):
        match(path, 60314, 128, 76)
    for i in (102, 103, 146, 147):
        match(step(PIM, i), 60188, 10, 80)
        match(step(PIM, i), 60324 if i < 146 else 60318, 128, 76)

    # Check panel geometry away from text. The thumb length varies by list.
    for path in (step(PIM, 106), step(PIM, 108), step(PIM, 134), step(TEXT, 17), step(TEXT, 22)):
        match(path, 60318, 128, 76)
        match(path, 60322, 159, 76)
        for rect in ((76, 114, 164, 115), (76, 202, 164, 204),
                     (76, 115, 77, 202), (162, 115, 164, 202)):
            solid(path, rect, (0, 0, 0))
        solid(path, (140, 115, 153, 144), (148, 145, 148))
        solid(path, (140, 144, 153, 202), (213, 210, 213))
    solid(step(PIM, 134), (155, 117, 160, 165), (115, 113, 115))
    solid(step(PIM, 134), (153, 166, 162, 202), (180, 182, 213))
    solid(step(TEXT, 17), (96, 187, 135, 188), (8, 12, 8))
    for y, box in zip((115, 144, 173), ((79, 120, 127, 136), (77, 149, 129, 165),
                                       (77, 178, 128, 194))):
        row = frame(step(PIM, 134))[y:y+29, 77:153]
        yy, xx = np.where(np.any(row != row[0, 0], axis=2))
        assert (77 + xx.min(), y + yy.min(), 78 + xx.max(), y + yy.max()) == box

    # Additional visually reviewed text/state evidence, guarded by source hashes.
    for n in (96, 104, 105, 143, 144, 145, 148, 149):
        frame(step(PIM, n))
    for path in (SMS / "writing-options.png", SMS / "more-selection.png",
                 step(ALARM, 96), step(TEXT, 10), step(TEXT, 16)):
        frame(path)


def fingerprints():
    return "".join(f"{hashlib.sha256(path.read_bytes()).hexdigest()}  "
                   f"{path.relative_to(ROOT).as_posix()}\n"
                   for path in sorted(sources, key=lambda p: p.as_posix().lower()))


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O")
    verify()
    assert fingerprints() == (HERE / "sources.sha256").read_text(), "Original sources changed"
    print(f"PASS {frame.cache_info().currsize} original writing frames, opaque RGB565 icons "
          "and candidate geometry")
