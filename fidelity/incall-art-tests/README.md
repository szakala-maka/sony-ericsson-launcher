# K770 R8BC004 call artwork

Run `python -B android-launcher/fidelity/incall-art-tests/check.py --require-main` from the full repository. Add `--sheet` with Pillow installed to write `artifacts/android-launcher/release-0.24.0/call-art.png`. For an Android-only checkout, run `python -B fidelity/incall-art-tests/check.py`. The latter reports a skip if the private MAIN image is unavailable.

The full check passed for 39 records, including 23 symbol-name matches and 16 numeric hash bindings, and all 22 frame entries in four sequences. It checks the SHA-256 of the packed table and MAIN, the bank provenance digest for each record, both dimension pairs, zero offsets, and the complete zlib RGBA stream. The name lookup follows the uppercase subset of `OriginalSymbolTable.nameHash` used by the call history checks. A 24-bit match alone cannot establish a spelling. The proposed names below also agree with the artwork and adjacent records.

## Ongoing call and status

| Bank | Pixels | Symbol or numeric hash | Observed image |
| --- | --- | --- | --- |
| 62233 | 240×196 | UMTS_CALL_HANDLING_ICN | Person and phone |
| 62234 | 240×266 | UMTS_CALLHANDLING_BG_ICN | Opaque solid #DEDBDE |
| 62235 | 240×196 | 0x57EE78 | Person and headset, same pixels as 58859 |
| 58859 | 240×196 | CALL_BT_HF_CONNECTED_ICN | Person and headset |
| 62245 | 240×194 | 0x8FD610 | Speaker and phone |
| 62246 | 240×194 | 0xC8810A | Speaker and crossed microphone |
| 62247 | 240×194 | UMTS_MIC_MUTED_ICN | Crossed microphone |
| 60881 | 20×20 | OFF_HOOK_ICN | Green receiver |
| 60883 | 20×20 | ON_HOOK_ICN | Blue receiver |
| 60882 | 26×24 | OHF_ICN | Side view of speaker |
| 62250 | 26×24 | UMTS_MUTED_ICN | Crossed microphone |
| 62244 | 25×25 | 0x21618F | Front view of speaker |

MAIN file offset `0xDADAF4` contains five consecutive little-endian 32-bit IDs in the order 62246, 62245, 62247, 62235, 62233. The display 0 layout in `fs/tpa/system/layout/CallStatusInfo.xml` enables the background, foreground and off-hook icon. It places call duration on the left and clock time on the right. The exact runtime selection and coordinates remain unverified. Bank 62412 shows an avatar and envelope despite a candidate mute name hashing to it.

## Frame sequences

All frames are 195×94 pixels. Offsets are file positions in the original R8BC004 MAIN image.

| Direction | File offset | IDs in playback order | Frames |
| --- | --- | --- | --- |
| Incoming | 0x1B9FFC4 | 60308–60312 | 5 |
| Outgoing | 0x1B9FF5C | 60889–60893 | 5 |
| Incoming headset | 0x1BA0234 | 62236–62241 | 6 |
| Outgoing headset | 0x1BA01BC | 62251–62256 | 6 |

The handset symbols are `INCOMING_CALL_ANIM_00_ICN` through `04` and `OUTGOING_CALL_ANIM_00_ICN` through `05`. **60894 exists in the bank but the outgoing descriptor ends at 60893.** The headset sequences use numeric hashes pinned in the check. Both finish with the same bare headset pixels. The separate 195×94 video images are 62248 (MO), 62249 (MT), 62242 (incoming with headset) and 62257 (outgoing with headset).

Each 18-byte frame stores the ID at +0 and 300 at +12, with trailing bytes `00 02 00 00`. The following four-byte-aligned descriptor contains 1, the first ID, the frame count and a pointer back to the array. All four pointers differ from their file offsets by `0x4413CAC0`. Interpreting 300 as milliseconds gives 1.5 s per handset sequence and 1.8 s per headset sequence. The unit and repeat behavior have not been independently measured.
