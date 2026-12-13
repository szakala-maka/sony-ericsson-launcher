"""Check preserved offline draft LCDs, key transitions and Messaging menu links in place."""
from hashlib import sha256
import json
from pathlib import Path
import zlib


ROOT = Path(__file__).resolve().parents[3]
PIM = ROOT / "artifacts/native-offline-exhaustive/pim-repeat-02"
LOCAL = ROOT / "research/offline-final-local-native/runs/final-local-02"
DRAFTS = "158096216ba82c0f8a9e3fb19dc6be3de240159a2aea220dfc525c5e5dee1ff5"
MORE = "78e1941b5b5996c93343313aeb7de70981d529bf4ec7cfb353b363185dddb28a"
HEADER = b"P6\n240 320\n255\n"


def frames(run, start, checks):
    report = json.loads((run / "report.json").read_bytes())
    captures = {c["name"]: c for c in report["captures"]}
    result = {}
    previous = captures[f"step-{start}"]["after_actions"]
    for step, keys, digest in checks:
        capture = captures[f"step-{step}"]
        end = capture["after_actions"]
        actions = report["actions"][previous:end]
        assert [a["key"] for a in actions if "key" in a] == keys, step
        previous = end
        ppm = zlib.decompress((run / f"step-{step}.ppm.z").read_bytes())
        assert sha256(ppm).hexdigest() == capture["native_sha256"], step
        assert ppm.startswith(HEADER)
        rgb = ppm[len(HEADER):]
        assert len(rgb) == 240 * 320 * 3
        assert sha256(rgb[30 * 720:]).hexdigest() == digest, step
        result[step] = rgb
    return result


def line(rgb, y):
    return rgb[y * 720 + 3:y * 720 + 221 * 3]


def check_drafts():
    pim = frames(PIM, 604, [
        (606, ["soft-right"], MORE),
        (608, ["down", "soft-left"], "719e0b75e8f7ff8d0992a6467524b2e54127d77ea809816050bc1fd3771da698"),
        (609, ["down"], "9e3250191d59d712f6caf168033a78d8af7af9636a054d8a20227671e5cb5dc2"),
        (612, ["down", "down"], "4b11ff342de18c7e3f9f02772edc9229e6ca40cad0842fff431941f56e4328ea"),
        (614, ["back"], DRAFTS),
        (616, ["soft-right"], MORE),
    ])
    local = frames(LOCAL, 250, [
        (252, ["soft-left"], DRAFTS),
        (254, ["soft-right"], MORE),
        (255, ["down"], "5ce50f1be3022f9c88fc2ba307d898d6fe18a9102c67e9e19e5c075b8ad6cde3"),
        (257, ["soft-left"], "28067602a05cc95839a9286204a8869e981f1d825727102bd6731bbb79dcb238"),
        (265, ["down", "down", "down", "back"], DRAFTS),
        (267, ["soft-right"], MORE),
    ])
    # The uninterrupted numeric draft has underlines. Down selects the digits.
    for y in (120, 144, 168):
        assert line(pim[608], y) == bytes(220 * 3)
        assert line(local[257], y) == b"\xff" * (220 * 3)
    assert line(pim[608], 97) == b"\xff" * (220 * 3)
    assert line(pim[609], 97) == bytes(220 * 3)
    assert pim[608][290*720:] == local[257][290*720:]
    assert pim[609][290*720:] == pim[612][290*720:]
    for y in range(290, 320):
        assert pim[608][y*720+360:(y+1)*720] == pim[609][y*720+360:(y+1)*720]
    assert pim[608][290*720:] != pim[609][290*720:]


def check_folders():
    links = ROOT / "android-launcher/native-shell/src/main/assets/sony/linked/menu-links.json"
    labels = json.loads(links.read_bytes())["labels"]
    by_symbol = {r["symbol"]: (r["id"], r["english"]) for r in labels}
    assert by_symbol["MENU_MSG_INBOX_TXT"] == (3655, "Inbox")
    assert by_symbol["MENU_MSG_DRAFTS_TXT"] == (3645, "Drafts")
    assert by_symbol["MENU_MSG_OUTBOX_TXT"] == (3660, "Outbox")
    assert by_symbol["MENU_MSG_SENT_ITEMS_TXT"] == (3662, "Sent messages")
    assert by_symbol["MENU_MSG_SAVED_ITEMS_TXT"] == (3661, "Saved messages")


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O so the evidence assertions are enabled")
    check_drafts()
    check_folders()
    print("PASS 12 original LCD frames, key transitions, numeric selection and five Messaging links")
