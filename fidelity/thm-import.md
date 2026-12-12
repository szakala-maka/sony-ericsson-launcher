# Sony Ericsson THM imports

## Evidence from the bundled files

The four original TAR files under `native-shell/src/main/assets/sony` all have a
root-level `Theme.xml` with `Sony_Ericsson_theme version="4.5"`. The counts
include regular metadata files, such as the AppleDouble entries with a leading
`./` in Clarity and Grid line.

| Asset under sony | Members | Descriptor bytes | Standby |
|---|---:|---:|---|
| custom/Theme_Sony Ericsson_6024.1.thm | 22 | 4,088 | GIF |
| fs/tpa/user/theme/Aperture.thm | 19 | 3,960 | SWF |
| fs/tpa/user/theme/Clarity.thm | 28 | 4,983 | PNG |
| fs/tpa/user/theme/Grid line.thm | 25 | 4,160 | SWF |

`OriginalTheme.read` requires the exact root-level descriptor, UTF-8 and the
original root spelling. It preserves literal member paths and XML bindings.
Aperture fails strict UTF-8 decoding. Only `forDisplay` substitutes a space for
the stray byte CA at offset 160 in a temporary copy, after checking the exact
length and SHA-256
`61819be9ff45a58718986eae4222d0518918a7c3a9bbc3e3ef67dec877eac3fb`.
The original XML member remains available byte for byte.

## Display compatibility

The following variants were generated on the host. They demonstrate importer
behavior and do not establish which repackings the handset accepted.

- A single `Theme.xml` can appear in a wrapper directory, with case variations.
  The display reader removes `.` path components, understands USTAR prefixes
  and skips zero-length TAR directory records.
- The reader detects gzip by signature and streams one compressed TAR through
  the same checks as a plain archive. It checks the optional header checksum,
  payload CRC and expanded size. It ignores gzip filenames and comments.
  Concatenated streams and trailing bytes are rejected.
- Local PAX headers up to 4 KiB may carry fractional timestamps and one UTF-8
  path up to 256 bytes. GNU long-name records may carry a UTF-8 path up to
  256 bytes followed by a single NUL. Both the TAR name and the effective
  path are checked. A truncated 100-byte name can end inside a UTF-8 character
  or at a slash if it matches the validated path byte for byte up to that point.
  Unknown PAX fields, size or link overrides, chained or orphan headers, global
  headers and links remain unsupported.
- Display XML accepts UTF-8 and BOM-marked UTF-16 in either byte order, plus
  capitalization variants of the Sony root, its `version` attribute and the
  `Source` and `Color` attributes on properties. Ambiguous case variants on
  one element fail. Property names stay case-sensitive. Display colors also
  accept surrounding whitespace and six hex digits without a prefix.
  These changes only affect parsed bindings. The XML member stays unchanged.
  DTD checks operate on decoded text before XML parsing.
  External entity resolution remains disabled.
- For `*_image` declarations, display mode resolves nonempty `Source` paths
  relative to the descriptor. Windows separators are accepted in these XML
  references only. Exact names win, then a unique case-insensitive match.
  The resolved path goes into the display declaration so `ThemeSkin` can use
  its existing member lookup. A missing file stays missing, even if a different
  directory has the same basename. Ambiguous matches fail.
- `Desktop_style` remains literal. Aperture names the external
  `Aperture_desktop.swf`. A path with the same basename never becomes that
  binding. The importer neither chooses a substitute desktop nor executes SWF.

The limits are 8 MiB each for the compressed file and the expanded TAR
including headers, padding and trailer, 512 regular
members and 256 KiB of descriptor bytes. Parent traversal, absolute paths,
drive prefixes, duplicate normalized members, multiple descriptors and bad
checksums fail. No files are extracted to the device filesystem by this reader.

## Host verification

Run `python fidelity/display-native-tests/verify_themes.py` from the Android
launcher directory with a JDK supporting `javac --release 8`. The harness
compiles the production Java reader and both host tests in a temporary folder.
It repacks each original under a nested UTF-8 path with PAX timestamps,
directory records and a mixed-case descriptor filename.

The host run passed 202 strict format checks, matched all 94 image bindings
across the four repacks, and rejected 77 malformed imports. It exercised
gzip alone and with GNU paths, a 256-byte path with a split UTF-8 character
in the short name, attribute variants and byte preservation. It also checked
the exact size limits, the unchanged desktop reference and a one-byte mutation
of the Aperture descriptor that must fail the digest check. These tests cover
archive and XML handling. Android media decoding, rendering and device behavior
were outside this run.
