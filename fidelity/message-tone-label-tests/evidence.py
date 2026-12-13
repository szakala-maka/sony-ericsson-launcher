"""Read the preserved K770 events, raw LCD pixels and packaged assets in place."""
from hashlib import sha256
import json
from pathlib import Path
import zlib


ROOT = Path(__file__).resolve().parents[3]
MAIN = ROOT / "android-launcher/native-shell/src/main"
SONY = MAIN / "assets/sony"
SETTINGS = ROOT / "artifacts/native-offline-exhaustive/settings-deep-b"
MESSAGES = ROOT / "artifacts/native-offline-apps/cell24-apps"
BODY_1 = "2ad478b7b777817d64229d615af266b3b2836a36b8c4b3c55e597566b670f008"
BODY_2 = "1f9e446d69c9258a669b0214cd4c2bfe140030327813515d9c341bfe4854b725"


def check_frame(ppm, digest):
    header = b"P6\n240 320\n255\n"
    assert ppm.startswith(header)
    rgb = ppm[len(header):]
    assert len(rgb) == 240 * 320 * 3
    assert sha256(rgb[30 * 240 * 3:]).hexdigest() == digest
    for row in range(7):
        icon = 58914 if row == 1 else 60983
        data = (SONY / "bank" / f"{icon}.icn").read_bytes()
        assert data[:5] == b"\xaa\x19\0\x19\0" and data[11] == 0x5a
        pixels = zlib.decompress(data[12:])
        assert len(pixels) == 25 * 25 * 4
        opaque = 0
        for n in range(25 * 25):
            b, g, r, a = pixels[4*n:4*n+4]
            if a != 255:
                continue
            opaque += 1
            x = 4 + n % 25
            y = 68 + 31 * row + n // 25
            i = (240 * y + x) * 3
            expected = bytes((r // 8 * 255 // 31, g // 4 * 255 // 63, b // 8 * 255 // 31))
            assert rgb[i:i+3] == expected, (icon, x, y)
        assert opaque == 128


def check_events():
    actions = json.loads((MESSAGES / "report.json").read_bytes())["actions"]
    assert actions[406:413] == [
        {"capture": "65-message-settings"}, {"key": "soft-right"}, {"key": "ok"},
        {"wait": 2.0}, {"capture": "66-text-message-settings"}, {"key": "soft-right"},
        {"key": "back"},
    ]
    check_frame((MESSAGES / "66-text-message-settings.ppm").read_bytes(), BODY_1)
    commands = []
    transitions = []
    for line in (SETTINGS / "events.jsonl").read_bytes().splitlines():
        event = json.loads(line)
        if "command" in event:
            commands.append(event["command"])
        if "capture" not in event:
            continue
        name = event["capture"]["name"]
        if "step-333" <= name <= "step-338":
            transitions.append((name, commands))
        commands = []
    assert transitions == [
        ("step-333", ["keys soft-left"]), ("step-334", ["keys down soft-left"]),
        ("step-335", ["keys soft-left"]), ("step-336", ["keys up soft-left"]),
        ("step-337", ["keys soft-left"]), ("step-338", ["keys back"]),
    ]
    for step, digest in [(333, BODY_1), (335, BODY_2), (337, BODY_1)]:
        check_frame(zlib.decompress((SETTINGS / f"step-{step}.ppm.z").read_bytes()), digest)


def check_assets():
    links = json.loads((SONY / "linked/menu-links.json").read_bytes())["labels"]
    ids = {row["symbol"]: row["id"] for row in links}
    assert ids["MENU_MESSAGE_ALERT_TXT"] == 3636
    assert ids["MENU_MSG_MESSAGE_ALERT_TXT"] == 3656
    assert ids["MSG_UI_MESSAGE_ALERT_HLP"] == 4600
    sounds = json.loads((SONY / "sounds/provenance.json").read_bytes())["resources"]
    by_path = {row["path"]: row for row in sounds}
    for name in ["messageclick.3gp"] + [f"messagealert{i}.3gp" for i in range(1, 7)]:
        row = by_path["sounds/" + name]
        assert row["original_export_path"] == "original-fs/tpa/preset/system/sound/" + name
        assert sha256((SONY / row["path"]).read_bytes()).hexdigest() == row["sha256"]
    drops = MAIN / "res/raw/alarm_drops_message.m4a"
    assert sha256(drops.read_bytes()).hexdigest() == (
        "c83f5cea35934bd1b14cad85157fa3920a74935dc34bc5156f26e268ca328e15"
    )


if __name__ == "__main__":
    if not __debug__:
        raise SystemExit("Run without -O so the evidence assertions are enabled")
    check_events()
    check_assets()
    print("PASS four chooser frames, 28 radio masks, key sequences, menu links and eight audio files")
