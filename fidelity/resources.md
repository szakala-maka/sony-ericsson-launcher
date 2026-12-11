# Original K770 resources for the fidelity port

This work copies and decodes supplied original resources. It creates no replacement
art, Android widgets, firmware patches, or guest state. The original factory FS
reader (`k770/semcfs.py`) and BABE reader (`k770/firmware.py`) are reused unchanged.
The earlier native-widget launcher is not an input or a fidelity reference.

## Reproduce

From the repository root in PowerShell, use Python 3.12+ with Pillow. The existing
project `.venv` and system Python did not have Pillow; the installed image/document
runtime supplied Pillow 13.0.0 without installing or updating dependencies:

```powershell
$fidelityPython = (python 'C:\Users\Admin\.codex-cliproxy\skills\codex-local-runtime\scripts\locate_runtime.py' | ConvertFrom-Json).python
& $fidelityPython -B android-launcher/fidelity/tools/check_resource_parsers.py
& $fidelityPython -B android-launcher/fidelity/tools/extract_resources.py --output artifacts/android-launcher/fidelity-resources/my-new-extraction
& $fidelityPython -B android-launcher/fidelity/tools/verify_resources.py artifacts/android-launcher/fidelity-resources/my-new-extraction --save
```

Extraction requires a **new** child directory of
`artifacts/android-launcher/fidelity-resources/`. It refuses existing roots,
overwrites, parent traversal, Windows device names, symlinks/junctions/reparse
points, unsafe TAR names, and nonregular TAR members. No TAR `extractall` is used.
No input is opened for writing; Python bytecode writes are disabled. The verifier
reads originals and outputs and, only with `--save`, exclusively creates its
`verification.json` inside the extraction directory.

Canonical completed export: `artifacts/android-launcher/fidelity-resources/extracted-v3/`.
Independent reproduction: `artifacts/android-launcher/fidelity-resources/repro-v3/`.
Earlier `extracted-v1`, `extracted-v2`, and `repro-v2` are preserved development
runs; v1 had process-dependent allocator addresses in two rejected-candidate
error messages. The extractor normalizes that diagnostic noise in subsequent
runs. Original resource bytes and decoded counts were unchanged.

```powershell
& $fidelityPython -B android-launcher/fidelity/tools/verify_resources.py artifacts/android-launcher/fidelity-resources/extracted-v3 --compare artifacts/android-launcher/fidelity-resources/repro-v3 --save
```

## Exact source inputs and provenance

| Source | Bytes | SHA-256 |
| --- | ---: | --- |
| `downloads/firmware/K770_R8BC004_FS_C_ASIA_RED53.fbn` | 9,967,164 | `24d9c397c37562ef6ab7a6f432aab97f46099ecdaddfc4bf01d40debdac3d989` |
| `K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn` | 30,160,336 | `86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52` |

`inventory.json` records every file's original absolute phone path, original
bytes/hash, first 32 signature bytes, and source spans. For factory files each
span identifies its file-relative offset, SEMC logical block, mapped physical
address, original FBN **container** byte offset, length, and SHA-256. The mapping
follows FAT cluster chains, mount sectors, SEMC block mappings, and BABE record
payload offsets; no contiguous-file assumption or synthetic zero padding is used.
MAIN images similarly have actual firmware addresses and original MBN container
spans, including images crossing BABE records.

Theme members record exact TAR names, header/data offsets within the original
THM, original bytes and SHA-256. Their parent THM's source spans locate these
bytes in the FBN. Every output is hashed. Sources are rehashed after extraction
and again during verification. The existing evidence/export directories are not
modified. `artifacts/files/ifs` was inspected as prior output; extraction instead
uses the validated FBN so resource provenance does not depend on prior exports.

The verifier reconstructs original FS files and MAIN images directly from the
original container offsets, verifies TAR member bytes, checks all output hashes,
and independently decodes original images to compare RGBA hashes with every PNG
frame. Animation frame durations and disposal values are also checked. These are
resource-integrity checks, not Android execution or original-renderer validation.

## Inventory and immediately reusable originals

| Resource group | Observed result | Export location below the canonical directory |
| --- | --- | --- |
| Entire clean factory FS | 392 original files, copied byte for byte | `original-fs/` preserving original paths |
| Factory images | 41 GIF, 28 PNG, 7 JPEG, 10 WBMP type 0; 86 images, 452 frames | Originals under `original-fs/`; decoded frames under `decoded/fs/` |
| Aperture theme | 102,400-byte TAR; 19 members, 17 PNGs, `Theme.xml`, one FWS SWF | `themes/Aperture.thm/` |
| Clarity theme | 122,880-byte TAR; 28 members, 26 PNGs, `Theme.xml`, one AppleDouble metadata member | `themes/Clarity.thm/` |
| Grid line theme | 215,040-byte TAR; 25 members, 22 PNGs, `Theme.xml`, one FWS SWF, one AppleDouble member | `themes/Grid line.thm/` |
| Theme raster assets | 65 original PNGs; original dimensions/alpha retained | `decoded/themes/` and original members in `themes/` |
| MAIN image candidates | 598 signature hits; 179 complete PNGs validated and decoded | `original-main/<address>.png`, `decoded/main/<address>.png/` |
| TrueType fonts | Two original sfnt/TrueType files, 16 bold tables and 15 regular tables validated | `original-fs/tpa/preset/system/fonts/` |
| Menu definition | Original 79,106-byte `menu.ml`; 42 menu nodes, 368 label declarations, 105 icon references / 102 unique icon symbols | `original-fs/tpa/preset/system/menu/menu.ml` |
| Native layout definitions | `layout.xml`, `cale_ui_layout.xml`, `CallInput.xml`, `CallStatusInfo.xml` | `original-fs/tpa/system/layout/` |
| Language data | Six `.lng` files: `ar`, `az`, `en`, `ru`, `tr`, `uk`; four T9 dictionaries: `ar`, `en`, `ru`, `tr` | `original-fs/tpa/preset/system/language/` |

There are 330 decoded raster originals across these three groups and 696 total
frames. Each frame export is an unscaled, composited RGBA PNG. GIF animation loop,
frame duration, and disposal metadata are in the manifest; these separate PNGs
alone do not implement animation timing. WBMP decoding validates type/fixed
header, variable-length dimensions, row stride, size, bit order and polarity.
The original GIF/PNG/JPEG/WBMP files are always retained alongside derivatives.

Original theme TAR filenames such as `Navigation+AF8-02.png` are preserved
literally. No guessed character conversion or asset renaming is applied. THM
format detection uses valid TAR headers/checksums and member bounds, not a
filename extension or a requirement for `ustar` magic.

Selected original hashes:

| Original phone path | SHA-256 |
| --- | --- |
| `/tpa/preset/system/menu/menu.ml` | `9f2e48dba3ae8f08dcf7337bdf2b00444c9a32975c079a32bbe79f3cc8e2f35c` |
| `/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf` | `a30e2289ea0c694121e211eaf95a4a5f97ce4479825b25393db089d2ec7fceaa` |
| `/tpa/preset/system/fonts/Sans-Serif_Europe_Bd.ttf` | `449eecf2e9d21c630f1f75e73e9383aed6cff61ffe2c75141113025196d630f2` |
| `/tpa/system/layout/layout.xml` | `30615b737368b0d606e793f1f2148c017601ef77555a5734c1616d9a5fb6f9fc` |
| `/tpa/user/theme/Aperture.thm` | `5e32818a02f55572119ba14a31021cd5702d6cdf678850d762e117288b578c0c` |
| `/tpa/user/theme/Clarity.thm` | `575e13548d8282779078270dc20bbc286a9f080d58f5523822b9a7490c6c3d93` |
| `/tpa/user/theme/Grid line.thm` | `e1c073e4f7269fc8cf4fce8a7018664fe4ce6b743ad9983bec4a9c55392e3b64` |

`fonts.xml` assigns normal/italic to the regular font and bold/bold-italic to the
bold font. Its two cache declarations are 131072 and 262144 bytes. These are
standard TrueType originals (`00 01 00 00`), not unidentified Sony bitmap fonts.
Their font table directories, bounds, declared checksums, and actual table hashes
are inventoried. Table checksum arithmetic and glyph outline semantics are not
validated here. Reusing the TTF does not prove Android/FreeType matches the
original font engine's hinting, metrics, antialiasing, or line wrapping.
The 43 `.zapf` files are under `/ifs/settings/acoustic/` and begin `789c`;
they are not classified as fonts from their extension or name.

The exact menu bytes match the existing
`research/offline-feature-inventory/menu-00.xml`. Menu icon names such as
`DESKTOP_WAP_ICN` and text IDs are symbolic references to original internal
resources; the extractor does not assign arbitrary carved PNGs to these names.
As documented in `docs/k770-offline-feature-inventory.md`, dynamic app menus also
live in MAIN/JAR code; the XML is not a complete runtime command catalog.

## Actual signatures and undecoded formats

MAIN scanning checks PNG `89504e470d0a1a0a`, GIF `GIF87a` / `GIF89a`, JPEG
`ffd8ff`, and BMP `424d`. PNG chunks require IHDR, complete bounds, CRCs, IEND,
and successful full pixel decode. GIF block structure, JPEG marker/entropy
boundaries, and BMP file/DIB ranges are checked before Pillow. The actual MAIN
findings are 190 PNG hits (179 accepted), 4 GIF hits (none accepted), 21 JPEG hits
(none accepted), and 383 BMP hits (none accepted). Rejected signatures remain in
the manifest with addresses, container offsets, and deterministic reasons.
For example `0x4580d888` is a `GIF89a` literal beside `GIF87a` and PNG/MNG strings,
not a GIF file. JPEG hits include encoder templates/tables and false positives.
This is a bounded standard-format census, not proof MAIN contains no other images.

Actual MAIN strings include `CEmpFormatsImage_imp.c`, `CIconImageFactory_imp.c`,
`imagefont2.c`, `font_engine_util.c`, `gvi_FontIfc.c`, `CGIFImage_imp.c`,
`CJPEGImage_imp.c`, and `CSWFImage_imp.c`; addresses are recorded in
`main_format_strings`. These show original implementation/module names, not an
established proprietary image/font header or decoding algorithm. No Sony
raw/RLE/EMP bitmap or internal font format is guessed or marked decoded. The
179 valid MAIN PNGs are preserved by actual address; their internal resource IDs
are explicitly null until the original resource table/code is understood.

The binary `.lng` headers are preserved, for example English begins
`000313c2222500000028000000380000`; Arabic begins
`000311c2222500000028000000380000`. They are not XML or presumed UTF-8 string
lists. The original string table offsets, compression, text-ID mapping, and T9
dictionary semantics remain undecoded. They are separate from bundled Java
application language formats examined by
`research/offline-feature-inventory/static_app_resources.py`.

SWF originals have `FWS`, version 4, with uncompressed-length headers. Theme SWFs
include `Aperture_standby.swf` (6260 bytes) and `GridLine_standby.swf` (35318 bytes).
AppleDouble members begin `00051607`; they are metadata, even when their names
end in `.png` or `.swf`. Neither SWF timelines/ActionScript nor metadata are
rendered by this tool.

## Fidelity blockers and original descriptor details

* Aperture's unmodified `Theme.xml` has byte `ca` at offset 160 without a declared
  compatible encoding; strict XML parsing fails. No repaired XML is silently
  substituted. Its ASCII `Source` attributes are inventoried independently.
* Its `Aperture_desktop.swf` reference is absent from the THM but **present** at
  `/tpa/preset/system/desktop/flash/Aperture_desktop.swf` (83841 bytes, SHA-256
  `c2ef3957630074cfd26170a6b510ed30defe3e9f06d0d310dba03fd371dd1a1e`).
  The manifest records factory basename matches for theme references. Clarity
  and Grid line descriptors parse without alteration.
* Original internal icon/text symbol mapping, any proprietary compressed image
  resources, `.lng` decoding, Flash runtime behavior, renderer metrics, layout
  semantics, and conditional app behavior still need the original runtime or
  independently verified format/code support. Replacing these with invented art
  or native-widget approximations would not close the fidelity gap.
* This task launched no guest, emulator, Android activity, or firmware process.
  It does not qualify Android runtime/NDK integration or full 1:1 UI behavior.

## Validation

The parser checks cover standard image boundaries with trailing bytes,
truncation, PNG CRC corruption, animated GIF blocks, independently expected WBMP
pixels including non-byte-aligned width, and unsafe extraction paths. Five test
methods and their format/path subcases pass.

The completed corpus verifier checks 1339 output files, 18676 source spans,
696 decoded frames, both original source hashes, and archive members. An
independent second extraction produced a byte-identical manifest and the same
listed output hashes: **PASS**. The canonical `verification.json` records that
result and manifest SHA-256
`273b0cf3c9b4dcf79251474f4591caea1f8be36efd7a4ff92e41bdef7df1efb0`.
Existing-output refusal was checked without changing the existing manifest.
The extractor contains no timestamps or absolute
output-root paths, and normalizes Pillow allocator addresses in rejected-image
messages. PNG encoding reproducibility is scoped to the recorded Pillow version.
