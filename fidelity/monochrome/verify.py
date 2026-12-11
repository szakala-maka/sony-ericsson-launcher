"""Pin all 26 original records, replay original isolated code, then test Java 8.

Run with the repository .venv (Capstone/Unicorn already installed). Writes only
artifacts/android-launcher/fidelity-mono; no original changes or phone runtime.
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path
import struct
import subprocess
import sys

sys.dont_write_bytecode = True
ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT))
from k770.firmware import load_firmware
from source_oracle import MAIN_SHA, BANK_SHA, OriginalRoutines, need, sha, source_evidence


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--project-root", type=Path, default=ROOT)
    args = p.parse_args()
    root = args.project_root.resolve(strict=True)
    need(root == ROOT, "Explicit project root must match this checkout")
    output = root / "artifacts/android-launcher/fidelity-mono"
    originals = root / "artifacts/android-launcher/resource-linker/linked-v2"
    source = root / "K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn"
    f = load_firmware(source)
    need(f.sha256 == MAIN_SHA, "Original MAIN hash changed")
    bank = json.loads((originals / "icon-bank.json").read_text(encoding="utf-8"))
    need(bank["sha256"] == BANK_SHA, "Original bank metadata changed")
    bankbytes = f.read(0x458f4fe4, 2799561)
    need(sha(bankbytes) == BANK_SHA, "Original bank bytes changed")
    need(struct.unpack_from("<I", bankbytes, 64)[0] == 0, "Unsupported bank mode")
    need(struct.unpack_from("<III", bankbytes, 48)[:2] == (72, 1926), "Original bank ID index changed")
    evidence = source_evidence(f)
    oracle = OriginalRoutines(f)
    rows = []
    manifest = []
    output.mkdir(parents=True, exist_ok=True)
    controls = output / "controls"
    controls.mkdir(exist_ok=True)

    def replay(name, path, raw):
        header, metrics = oracle.header(raw)
        coverage = oracle.coverage(raw)
        need(len(raw) == 7+(metrics[0]*metrics[1]+7)//8, "Source extent mismatch")
        row = dict(id=name, source_record=str(path.relative_to(root)).replace("\\", "/"),
                   bytes=len(raw), sha256=sha(raw), raw_header_hex=raw[:7].hex(),
                   original_header_struct_hex=header.hex(), width=metrics[0], height=metrics[1],
                   metrics_by_decoded_struct_offset={f"0x{k:02x}": v for k,v in zip([6,8,10,12], metrics[2:])},
                   coverage_sha256=sha(coverage), pixels=len(coverage),
                   set_pixels=sum(v == 255 for v in coverage))
        rows.append(row)
        manifest.append("\t".join(map(str, [name, path, sha(raw), *metrics, sha(coverage)])))
        return row

    bankrows = {r["id"]: r for r in bank["records"]}
    exact_ids = []
    for index in range(1926):
        ident = struct.unpack_from("<H", bankbytes, 72+index*2)[0]
        offset = int.from_bytes(bankbytes[72+1926*2+index*3:72+1926*2+index*3+3], "little")
        if bankbytes[9702+offset] == 0:
            exact_ids.append(ident)
    need(exact_ids == list(range(58689, 58715)), "Original type-0 population changed")
    for ident in exact_ids:
        row = bankrows[ident]
        path = originals / "original-icon-records" / f"{ident}.bin"
        raw = path.read_bytes()
        need(sha(raw) == row["sha256"], "Export record hash changed")
        index = row["index"]
        need(struct.unpack_from("<H", bankbytes, 72+index*2)[0] == ident, "Source ID table mismatch")
        at = 72+1926*2+index*3
        offset = int.from_bytes(bankbytes[at:at+3], "little")
        address = 0x458f4fe4+9702+offset
        need(address == row["address"] and f.read(address, len(raw)) == raw, "Original record address/bytes mismatch")
        replay(ident, path, raw)

    # Distinguish LSB/MSB, crossing a byte between rows, and alpha polarity.
    synthetic = [("cross_row_3x3", bytes([0,3,3,0,0,0,0,0x96,0x01])),
                 ("all_clear_9x3", bytes([0,9,3,0,0,0,0,0,0,0,0])),
                 ("all_set_9x3", bytes([0,9,3,0,0,0,0,255,255,255,255]))]
    for metric in range(4):
        for value in [-128, -1, 0, 127]:
            raw = bytearray([0,1,1,0,0,0,0,1])
            raw[3+metric] = value & 255
            synthetic.append((f"metric_{6+2*metric:02x}_{value}", bytes(raw)))
    for name, raw in synthetic:
        path = controls / f"{name}.bin"
        path.write_bytes(raw)
        replay(name, path, raw)
    need(rows[26]["coverage_sha256"] == sha(bytes([0,255,255,0,255,0,0,255,255])),
         "Discriminating original bit-order control failed")
    (output / "source-evidence.json").write_text(json.dumps(evidence, indent=2)+"\n", encoding="utf-8")
    (output / "original-cpu-results.json").write_text(json.dumps(rows, indent=2)+"\n", encoding="utf-8")
    manifest_path = output / "originals.tsv"
    manifest_path.write_text("\n".join(manifest)+"\n", encoding="utf-8")
    classes = output / "classes"
    classes.mkdir(exist_ok=True)
    subprocess.run(["javac", "--release", "8", "-encoding", "UTF-8", "-d", str(classes),
                    str(root / "android-launcher/native-shell/src/main/java/dev/k770/nativeui/OriginalMono.java"),
                    str(Path(__file__).with_name("MonoFormatTest.java"))], check=True)
    test = subprocess.run(["java", "-cp", str(classes), "dev.k770.nativeui.MonoFormatTest", str(manifest_path)],
                          check=True, capture_output=True, text=True)
    need(sha(source.read_bytes()) == MAIN_SHA, "MAIN changed during verification")
    receipt = dict(status="pass", original_records=26, original_pixels=sum(r["pixels"] for r in rows[:26]),
                   synthetic_controls=len(synthetic), original_routine_calls=oracle.calls,
                   original_instructions=oracle.instructions, java_result=test.stdout.strip(),
                   main_sha256=MAIN_SHA, bank_sha256=BANK_SHA,
                   source_record_hashes={r["id"]:r["sha256"] for r in rows[:26]},
                   execution="Isolated original header+byte helpers with bounded stream adapters and pure A1_P pixel getter only",
                   full_guest_execution=False, android_execution=False,
                   proven=["unsigned width/height", "four signed metric bytes to original struct offsets",
                           "contiguous y-major LSB-first packed coverage", "bit1 => 255, bit0 => 0 coverage",
                           "source bytes including final padding bits preserved"],
                   unknown=["metric semantic names/baseline/bearings/advance", "caller placement and composition",
                            "caller foreground RGB/theme", "unobserved marker flags/bank modes"],
                   rendered_original_screen=False)
    (output / "verification.json").write_text(json.dumps(receipt, indent=2)+"\n", encoding="utf-8")
    print(json.dumps(receipt, indent=2))


if __name__ == "__main__":
    main()
