# Original type-0 monochrome records

`OriginalMono` decodes all 26 original ICON_16BIT_V2 type-0 records (IDs
58689..58714) into binary coverage and preserves their exact bytes. It is pure
Java 8 with no Android imports. It does not render a screen or choose a color,
baseline, bearing, advance, or destination position.

## Source-pinned structure

MAIN: `K770_R8BC004_MAIN_GENERIC_VI_RED53.mbn`, SHA256
`86ff41bfca28fdee6ae1289341cdd5681fbfcf6df7844e507cd1617327013f52`.
Bank at `0x458f4fe4`, length `2799561`, SHA256
`da4cd962257b089bce09a283c718ab1623ad5c39a3c02502907f27874b822c82`.

| Record bytes | Proven interpretation | Original decoded structure |
| --- | --- | --- |
| +0 | Marker 0 for these records | byte +0; effective format byte +14 becomes 1 |
| +1 | Unsigned width byte | unsigned halfword +2 |
| +2 | Unsigned height byte | unsigned halfword +4 |
| +3 | Signed byte, semantic role unknown | signed halfword +6 (`metric06`) |
| +4 | Signed byte, semantic role unknown | signed halfword +8 (`metric08`) |
| +5 | Signed byte, semantic role unknown | signed halfword +10 (`metric0A`) |
| +6 | Signed byte, semantic role unknown | signed halfword +12 (`metric0C`) |
| +7 onward | Contiguous packed binary coverage | `ceil(width*height/8)` bytes |

The original header function is `0x44b6af9c..0x44b6b0ab`. Its low-nibble-zero
branch uses unsigned byte loads for dimensions and signed byte loads for the
four metrics. The helpers at `0x44b3de24` and `0x44b3de30` each dispatch a
one-byte stream read. The bank's word at +64 is zero; constructor
`0x44b6aa9e..0x44b6aaaa` converts that word to the mode at object +0x70.
This mode makes the reader consume all six bytes after the marker. It is not
an extra byte in the record. Other mode values and marker flags are unsupported
by the Java decoder, even though the original routine has additional branches.

The separate original loader `0x44b6b224` confirms the payload independently:
at `0x44b6b2dc..0x44b6b2e4` it computes
`((width*height-1) >> 3)+1`; at `0x44b6b3b6..0x44b6b3bc` it copies exactly
that many bytes unchanged through the stream callback. It creates image format
`0x1015`, loaded from its literal at `0x44b6b3d8`.

## Source chain to bit/coverage semantics

The format is proved by code and bindings, not the appearance of the masks:

1. The loader calls `0x44b63810`, which forwards to `0x44b6427c`, whose
   literal target is `0x442bbaa1` (Thumb image creation).
2. The format registry initializer at `0x442bdca0` stores the result of
   `0x442be1a8` at registry +0x54, the entry for `0x1015-0x1000 = 21`.
   This thunk targets `0x44b0f799`.
3. `0x44b0f798` returns descriptor `0x457cc5e8`. That descriptor contains
   ID `0x1015`, the literal name `A1_P` at +0x10, and the original pixel
   getter `0x44b0f999` at +0x44 (Thumb entry).
4. Its constructor `0x44b0f81c` sets the bit stride to width at
   `0x44b0f842..0x44b0f848`; its internal allocation rounds total storage to
   a word, **without rounding each row**. The loader writes only the packed
   payload. Internal allocation padding is not part of the source record.
5. Getter `0x44b0f998..0x44b0f9b7` reads the byte at
   `payload + ((y*stride+x)>>3)`, shifts right by `(y*stride+x)&7`, and
   tests bit 0. It returns `0xff000000` for a set bit and zero otherwise.
   The corresponding setter `0x44b0f968` sets/clears the same bit using the
   input word's high bit. This is binary alpha/coverage, not a stored RGB
   glyph color. Java exports unsigned coverage 0 or 255 only.

Thus the masks are y-major, LSB-first, with row boundaries crossing byte
boundaries when width is not divisible by eight. Unused high bits in the last
byte have no pixel, but remain exactly preserved by `copyOriginalRecord()`
and `copyPackedBits()`.

For example, ID58712's header `00 08 0c 01 0a 0b 00` means dimensions 8x12,
four signed metrics 1,10,11,0, then 12 packed bytes. The values alone do not
prove any baseline/advance interpretation.

## Reproducible verification

From the project root, using the existing environment and JDK:

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/monochrome/verify.py
```

Outputs stay under `artifacts/android-launcher/fidelity-mono/`:

- `source-evidence.json`: original machine bytes, address windows, hashes,
  disassembly and descriptor/header bytes. Some windows include literal pools;
  linear disassembly of those pools is not executable-code evidence.
- `original-cpu-results.json`: all original headers, decoded struct bytes,
  metric values, coverage hashes and bit counts.
- `originals.tsv`: input/reference manifest for the Java host test.
- `controls/`: explicit synthetic test inputs, clearly separate from originals.
- `classes/`: Java 8 target host test classes.
- `verification.json`: result and remaining limits.

The verifier checks the complete bank hash and independently reads its ID and
three-byte offset tables. It verifies all 26 exported records against their
actual original MAIN addresses and pinned record hashes, then executes original
machine code in Unicorn:

- Original seven-byte header reader and byte helpers, supplied a bounded record
  stream via explicit read/seek adapters, a mode-0 object and a private stack.
- Original pure A1_P pixel getter for **every pixel** of all 26 original masks.
  Its only supplied inputs are a private image object, original packed bytes,
  width stride and coordinates. There is no saved guest RAM or global state.

Code execution is restricted to the named routines and two stream-return
adapters, memory accesses to explicit object/input/output/stack ranges, and
each call to 2,000 instructions. Calls must return with a balanced stack.
No allocator, full renderer, phone boot, filesystem driver or Android runtime
is executed. Host adapters do not replace the header parsing or pixel logic.

The Java test compares all dimensions/metrics with those original CPU results
and hashes its full coverage output against the independently executed original
getter. It also checks every coordinate, byte preservation, defensive copies,
every truncated prefix, trailing data, all 255 unsupported nonzero markers,
zero extents, bounds, maximum 255x255 dimensions and unused final bits.
Nineteen original-code controls establish LSB/MSB discrimination, cross-row
packing, set/clear polarity and signed metrics at -128,-1,0,127 independently.

Validated result: **6,663 Java checks passed**, 26 original records, **4,547
original pixels**, 19 synthetic controls; **4,671 original routine calls /
67,503 original instructions**. No full guest/Android execution occurred.

## Explicit limits

Coverage decoding is complete for these 26 records. Glyph placement, metric
semantic names, theme foreground RGB and final composition remain unknown.
No baseline or text/glyph-engine fidelity is claimed, and no fully rendered
original UI is produced. Decode with `OriginalMono.decode(record)` only after
the bank identifies this exact type and mode; the existing AA PNG/zlib decoder
and its raw channel handling are independent and are not changed here.

All original files remain unchanged. No dependencies, memory, Git state,
publication, emulator sessions, global settings or other owners' source files
were changed.
