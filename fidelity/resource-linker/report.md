# Proven menu resource links and packed language/image decoding

Completed 2026-12-11. Authoritative output is
`artifacts/android-launcher/resource-linker/linked-v2/`. `linked-v1/` is the
earlier label/symbol export before image-bank recovery.

All 102 unique menu icon symbols and all 300 unique menu label symbols resolve
through original MAIN tables. All 102 corresponding icon records decode;
97 use the original zlib pixel format, five contain PNGs. The full image bank
has 1,926 IDs pointing to 1,752 distinct records; 1,900 IDs decode into PNG
exports. English has 8,898 actual resource slots, with all compressed text
boundaries accounted for, including 21 extended strings.

These are resource provenance and format results. They do not establish original
UI visibility predicates, menu hooks, navigation state, selection timing,
typography, layout-engine behavior, Android drawing fidelity, or full UI coverage.

## Reproduce

From the repository root, using the existing project environment; no installs:

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/resource-linker/link_resources.py --output artifacts/android-launcher/resource-linker/my-new-export
.venv/Scripts/python.exe -B android-launcher/fidelity/resource-linker/verify_links.py artifacts/android-launcher/resource-linker/my-new-export --save
```

Export requires a new output directory and refuses overwrite. It reads original
MAIN/FS through unchanged `k770.firmware.load_firmware` and
`k770.semcfs.load_semcfs`, verifies source hashes, and verifies each language
against the existing validated extraction. Every export write stays under a
new child of `artifacts/android-launcher/resource-linker/`.

`source_probe.py` is an optional read-only stdout explorer, e.g.:

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/resource-linker/source_probe.py dis 0x454d6c84 0x5c
.venv/Scripts/python.exe -B android-launcher/fidelity/resource-linker/source_probe.py search menuparser.c CIconImageFactory_imp.c
```

The scripts use the existing Capstone/Unicorn dependencies. PNG export uses only
Python's standard library. No emulator code, QEMU, boot ROM, firmware execution
runtime, or global installation is introduced into the native application.

## Inputs and outputs

| Input | SHA256 |
| --- | --- |
| `K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn` | `86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52` |
| `downloads/firmware/K770_R8BC004_FS_C_ASIA_RED53.fbn` | `24d9c397c37562ef6ab7a6f432aab97f46099ecdaddfc4bf01d40debdac3d989` |
| Original `/tpa/preset/system/language/en.lng` | `f6ad4f76546461c451d80c7e34ed957c8b1328ce2e284ffd29b9e8117056108c` |

The output contains:

- `menu-links.json`: exact symbol, 24-bit hash, numeric ID, original table-record
  address; English text or mapped icon record address and PNG path.
- `original-symbol-tables.json`: complete original icon/text hash tables and
  explicit collision records; addresses are original MAIN addresses.
- `language-en.json`: all 8,898 resource slots, text, original packed index,
  offset, exact compressed start/end bits and extended-string redirection.
  Arabic/Russian/Turkish/Ukrainian exports have the same proven boundary checks.
- `icon-bank.json`: source bank/header hashes, index/offset addresses, all record
  addresses, original hashes, preserved wrapper fields and decode results.
- `original-icon-records/{id}.bin`: exact original indexed record bytes. Aliased
  IDs retain identical bytes, with their shared original address recorded.
- `icons/{id}.png`: decoded originals, ready for a native resource loader.
- `source-evidence.json`: original code bytes, SHA256 and Capstone disassembly
  for the connected lookup, bank, record and pixel-format routines.
- `verification.json`: completed replay/refusal checks. No GUI/runtime result is
  implied by a resource check passing.

## Symbol hash and original lookup tables

An initial full MAIN scan found none of the 102 menu icon names and none of the
300 menu text names as ASCII literals. The names are resolved using the actual
original hash function at Thumb `0x454d6c84..0x454d6cdf`:

```text
h = 0
character value: '0'..'9' -> 0..9, 'A'..'Z' -> 10..35,
                 '_' -> 36, 'a'..'z' -> 37..62, other -> 63
h = (((h << 6) | value) XOR ((h >> 18) & 63)) & 0xFFFFFF
```

The original function reads UTF16 code units, stops at NUL or the supplied
length, and returns the low 24 bits. Its uppercase/lowercase mapping is distinct.
The Python implementation is checked against the actual 92-byte original
function in a strictly isolated Unicorn harness for all 402 menu symbols and
alphabet/length controls: 213,465 original hash instructions total. There are
no calls from this leaf routine and no global data references. The only mapped
data are explicit UTF16 input and private stack; all instruction and data
accesses are bounded. This is not a phone guest or a live original runtime.

| Table | Descriptor | Sorted primary records | Count | Collision records |
| --- | --- | --- | --- | --- |
| Icons | `0x458bc36c` | `0x458b84c4`, `{LE32 hash, LE32 ID}` | 2,005 | none |
| Text | `0x458f4f94` | `0x458e38f4`, same format | 8,898 | 12 at `0x458f4f04` |

Descriptor format is four LE32 words: primary pointer/count, collision
pointer/count. Collision records are `{hash, ASCII name pointer, ID}`. All
12 collision names hash back to their original stored hash. No menu label needs
the collision path, but it is preserved and supported rather than discarding
duplicate hashes.

Original connected code:

- `menuparser.c` is at `0x45ced38c`; its `TextId` and `IconId` diagnostic names are
  at `0x45ced328` and `0x45ced348`.
- Menu text-ID attribute handling at `0x454bcdae..0x454bcdc9` calls
  `0x453cdb7c`, whose literal thunk reaches `0x44e7e2ac`. That wrapper loads
  the original text-table descriptor.
- Internal icon handling at `0x454bd192..0x454bd1c3` calls `0x454bd580`, which
  reaches `0x44d746c0`; that wrapper loads the original icon-table descriptor.
- Both flow through the common lookup at `0x454d6d74`: hash original UTF16,
  binary search eight-byte records, optionally search twelve-byte collisions,
  then return original ID.
- Image factory module identity `CIconImageFactory_imp.c` is at `0x45bcdbdc`,
  used at `0x44f742d4`. The menu resolution above supplies the missing name/ID
  proof; image-factory filename strings alone were insufficient.

Examples from original tables:

| Menu symbol | Numeric ID | Exact original result |
| --- | --- | --- |
| `MENU_MESSAGES_TXT` | 3638 | `Messaging` |
| `MENU_PHONEBOOK_TXT` | 3694 | `Contacts` |
| `MENU_CALLS_TXT` | 3529 | `Calls` |
| `MENU_ENTERTAINMENT_TXT` | 3569 | `Entertainment` |
| `MENU_ORGANIZER_TXT` | 3685 | `Organizer` |
| `MENU_SETTINGS_TXT` | 3741 | `Settings` |
| `DESKTOP_WAP_ICN` | 60053 | hash `0x52240b`, record `0x45957a47` |
| `DESKTOP_WAP_SELECTED_ICN` | 60054 | record `0x45958733`, embedded PNG `0x4595873f` |
| `DESKTOP_ENTERTAINMENT_ICN` | 60032 | record `0x45942336` |

## English language structure

The prior decoder in `research/offline-sms-counter-source/explore.py` was a
useful starting point and had independent original SMS ID anchors. Its loop
treated every physical index slot as an ordinary length-byte string. That
leaves long entries empty and incorrectly treats their tail records as truncated
additional resource IDs. The new decoder resolves the extended length/index.

English starts:

```text
00 03 13 c2 22 25 00 00 00 28 00 00 00 38 00 00
00 a0 01 00 00 f4 01 00 00 8a d0 01 00 e6 5b 02
00 b5 7b 0d 01 41 57 00
```

Six LE32 offsets begin at the deliberately unaligned file offset **9**:

| Field | File offset value |
| --- | --- |
| Display name | 40 (`English`, UTF16LE terminated) |
| UTF16 symbol tables | 56 |
| Per-bit-length table directory | 416 |
| MSB-first compressed text stream | 500 |
| Packed index table | 118,922 |
| End | 154,598, exactly original file length |

Directory entries are `{LE16 symbol-table byte offset, LE16 last code index}`.
There are 21 entries, including unused zero entries. Each table contains
`last_index+1` UTF16LE units relative to the symbol section. For each decoded
unit, accumulate bits MSB-first, increasing code length until that length's
table has a nonzero unit at the code index. This is a prefix-code table;
zero entries are not emitted as text.

Each packed index is LE32. For ordinary entries:

```text
length = value & 255
bit_start = value >> 8                 # relative to stream
```

For a nonzero value with zero low byte:

```text
tail_slot = (value >> 8) & 65535
tail = index[tail_slot]
length = ((value >> 24) << 8) | (tail & 255)
bit_start = tail >> 8
```

There are 8,919 physical index slots: actual IDs **0..8897**, then 21 tail
records at slots8898..8918. ID0 is empty; ID8897 is the original `Last label.`
sentinel text, not an Android UI label. For example, ID667 points to slot8898
and has length280; ID1841 has length794. All 8,897 nonempty actual IDs form
one contiguous bitstream after resolving redirects: bits0..947369, with six
padding bits at the end of the stream section. No text was supplied from a
translation guess or a menu name.

Independent existing source anchors were replayed: MAIN `0x451a82dc` stores
IDs6654/6653; `0x451a82b0` stores6655, producing `Max. available`,
`Fit into one msg`, and `Max. msg length`. Full decoded text retains original
newlines and Unicode units; symbols originally encoded as U+FFFD remain U+FFFD.

The initial header words and bytes33..39 are preserved without assigning
unproved field meanings. The value9506 at offset4 is not used as a string count.

## Original image bank

The original bank is at `0x458f4fe4`. Original initialization follows the bank
pointer at `0x45cdcecc`, loaded at `0x44b3119c`, through
`0x44b31100..0x44b3119f`. The parser at `0x44b6a9d4` reads the original header.

| Offset from bank | Original field/value |
| --- | --- |
| +0 | LE32 version `0x00010000` |
| +4 | LE32 bank length `0x002ab7c9` |
| +12 | ASCII `ICON_16BIT_V2`, terminated and padded |
| +48 | LE32 ID-table offset72 |
| +52 | LE32 ID count1926 |
| +56,+60,+64 | words14,6,0 preserved; semantics not claimed |
| +68 | LE32 data-base offset9702 (`0x25e6`) |

The sorted ID table is 1,926 LE16 IDs at `0x458f502c`. Its parallel offset
table is **three-byte little endian**, at `0x458f5f38`. Original lookup at
`0x44b6aec4` reads the matching ID, computes the three-byte position and reads
three bytes. Record address is `0x458f75ca + indexed_offset`.

IDs are sorted; offsets are deliberately not monotonic. Aliases and backward
references account for 1,926 IDs sharing 1,752 physical records. Record bounds
use the next distinct sorted physical address or the bank end, never the next
ID's offset. This matters for correct preservation and bounded decoding.

1,900 IDs have a `0xaa` wrapper. Supported wrapper fields:

```text
+0       0xaa
+1,+3    LE16 width,height
+5,+6    signed byte fields, preserved as x_offset,y_offset
+7,+9    LE16 secondary extent fields (equal width,height in this bank)
+11      0x5a or 0x89
+12      payload
```

The original header consumer is pinned at `0x44b6af9c`; complete runtime
hotspot/extent/flip behavior is not inferred from equal dimensions. Menu
records have zero signed offsets and preserve both normal and selected sizes.

Original dispatcher `0x44b6ed80` explicitly branches on `0x5a` to the zlib
decoder constructor `0x44b6f124`, and `0x89` to PNG constructor `0x44b6edc4`.
The former decompresses into width*height*4 bytes; the PNG reader creates the
same four-byte rows. Their shared row getters are `0x44b6f2cc` and
`0x44b6ef98`. PNG initialization/transforms at `0x44b6f090` preserve standard
RGBA channel order, add an opaque filler when needed, and expand source formats;
there is no BGR or alpha swap on that path. The zlib payload is exported in
that same straight RGBA byte order. No recoloring or alpha synthesis is applied
to the source RGBA pixels.

The export validates zlib checksum/end-of-stream, rejects trailing or oversized
output, requires exactly width*height*4 bytes, and writes standard RGBA PNGs.
PNG payloads are copied exactly, with every chunk bound/CRC and IHDR dimension
checked. All 112 PNG-backed IDs (106 distinct PNGs) match the earlier validated
extraction at `record_address+12`, with identical original SHA256.

For example, ID60053 is the 73x53 Internet globe; ID60054 is its 91x67 selected
globe/ring. Their visual inspection confirmed plausible original artwork, but
the assignment is proved by the name/hash/ID/index chain, not visual similarity.

## Validation and remaining limits

`verify_links.py .../linked-v2 --save` completed with status `pass`:

- 102 icon and 300 label original-hash/table replays.
- 32 pure-hash alphabet and explicit-length controls.
- 44,490 actual language rows replayed directly from original FS across five
  languages; every nonempty adjacent boundary matches.
- 1,926 original icon-record exports and indexed addresses verified;
  1,900 decoded images reproduced exactly.
- Seven negative controls rejected: truncated language header/body, invalid
  section offset, truncated/trailing zlib, wrong image marker and oversized
  image dimensions.
- Additional direct cross-check: all 112 PNG-backed IDs match original
  validated MAIN PNG extraction hashes.

Explicitly unresolved:

- Azerbaijani (`az.lng`) fails the current bounded decoder with
  `compressed bitstream exhausted`; no partial Azerbaijani export is emitted.
- IDs58689..58714 have a different original monochrome type0 record. Their
  exact bytes are preserved, decoding remains unsupported, and none is a menu
  icon reference in the supplied XML.
- The symbolic icon table has 2,005 entries; this bank has 1,926 IDs. This work
  proves all supplied menu icon IDs are present, not that every possible
  symbolic icon maps into this one bank.
- Layout and runtime conditions are independent. The XML is not a complete
  original behavior specification, and asset extraction does not establish a
  fully faithful native launcher.

No source/original modifications, guest sessions, emulator changes, global
installs, memory edits, Git edits, publication, or subdelegation were performed.
