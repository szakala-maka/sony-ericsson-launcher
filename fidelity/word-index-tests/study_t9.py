"""Read-only check of the four original Tegic files in the local extraction."""
from hashlib import sha256
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3]
LANG = (ROOT / "artifacts/android-launcher/fidelity-resources/extracted-v3"
        / "original-fs/tpa/preset/system/language")
HASHES = {
    "en": "41c3d94e1e140f9a4afe6035f2c86d352c22c24979f087d56f493ae8a1f95ff7",
    "tr": "bea7f36db9059b341f53ff3d211bdcee651e064cfd54ff74dee7f6266f6e3694",
    "ru": "28a5c0ae0c848bf2b880804d4e6337e7756a93410a05305d4b2f126354ab79d5",
    "ar": "52b080bc9245fd777a6d0fc6906ec75f0b266173055907ada66441db794e4232",
}


def study(tag, digest):
    data = (LANG / (tag + ".t9")).read_bytes()
    if sha256(data).hexdigest() != digest or b"Tegic Comm." not in data[:32]:
        raise ValueError(f"{tag} unexpected source")
    offset = int.from_bytes(data[69:71], "little")
    if offset != 118:
        raise ValueError("unexpected group table")
    pos = offset + 10
    groups = []
    for key, count in zip("1234567890", data[offset:pos]):
        group = data[pos:pos + 2 * count].decode("utf-16le")
        if key not in group:
            raise ValueError(f"{tag} key {key} missing")
        groups.append(group)
        pos += 2 * count
    print(tag, len(data), *groups)


if __name__ == "__main__":
    for language, expected in HASHES.items():
        study(language, expected)
