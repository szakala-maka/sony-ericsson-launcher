# Recovered layout declaration reader

`OriginalLayout.java` is a Java 8, Android-compatible DOM declaration model. It
does not execute firmware or require an emulator, service, network, or external
library. It reads the actual extracted XML without rewriting the inputs.

The tested source directory is
`artifacts/android-launcher/fidelity-resources/extracted-v3/original-fs/tpa/system/layout/`.
The four hash-pinned originals are `layout.xml`, `CallInput.xml`,
`CallStatusInfo.xml`, and `cale_ui_layout.xml`. Together they declare 49 objects,
62 settings groups, 43 attribute groups, 315 `sett` entries, and 631 `attr`
entries. All original declared attribute counts match their actual entry counts.

## Declaration API

- `parse(InputStream)` and `parse(byte[])` retain the complete original bytes;
  `originalBytes()` returns a defensive copy. The caller owns the stream.
- `document` and `root` expose immutable XML nodes: elements, attributes,
  namespace URIs, text, comments, CDATA, and processing instructions. Unknown
  XML content remains available. DOM-normalized strings differ from lexical
  XML entity spelling; original bytes preserve that spelling and attribute order.
- `objects` preserves direct object order. `objects(name)` returns every
  occurrence; `requireObject(name)` rejects missing and duplicate names.
- `LayoutObject.groups` preserves settings/attributes interleaving. Each group
  retains ordered entries, all raw XML attributes, and selector dimensions.
  An entry's `position` is its declaration order, never an inferred firmware index.
  Missing `attr.index` remains null. Repeated names/indices remain repeated.
- `declaredGroups(kind, selectors)` queries an exact declared selector set.
  `Group.match(context)` returns `MATCH`, `NO_MATCH`, or `UNRESOLVED` when
  dimensions are missing. Every group attribute except `attributes.count` is
  treated structurally as a selector. No numeric selector meanings are assigned.
- `defaults()` returns the separate objects literally named `default`. It does
  not merge them into other objects or invent cross-file inheritance. The
  defaults object in `layout.xml` declares Width `240`, Height `262`, YPos `28`.

## Conservative settings overlay

`resolveSettings(object, context)` produces a **local declaration overlay**,
not proven firmware layout behavior. Supply the selector values explicitly.
Absent values do not imply zero, portrait orientation, a language, or a display.
Sentinels `32767` and `32766` remain raw strings.

Only matching `settings` groups contribute. A strictly larger selector set may
override its subset for the same setting. Conflicting incomparable sets,
repeated settings at equal selectors, missing applicable dimensions, malformed
entries, unknown settings/object/layout content, and unestablished layout
versions return `UNRESOLVED` with reasons and an empty effective map. No
source-order priority rule is inferred. Incomparable declarations that agree
on a value are compatible. Attribute tables are never merged or interpreted.

For `SoftKeys`, context `{layout: "0", orientation: "0"}` excludes the explicit
`"1"` variants and exposes YPos `290`, Height `30`, FontType `FontE_25R`.
Context `{layout: "1", orientation: "1"}` uses the combined declaration for
XPos `203`, YPos `0`, Width `117`, Height `240`, FontType `FontE_24R`.
These are literal declaration comparisons, not evidence that the numeric
selector labels mean portrait/landscape or any particular language.
`StatusRow` with `{orientation: "0"}` exposes Height `28`.

No fallback defaults are supplied for missing object settings. For example,
the local SoftKeys map has no Width for the first context. A renderer must
establish any inheritance/runtime behavior separately rather than assume it.

## Font scope

Recognized `FontE_<number>R/B` and `FontA_<number>R/B` tokens are split into the
literal family token (`FontE`/`FontA`), style token (`R`/`B`), and declared
integer. Other strings remain raw and return no recognized descriptor.
`rasterMetricsVerified` is always false.

The original `tpa/preset/system/fonts/fonts.xml` separately declares engine
cache sizes, default flags, regular/bold TTF paths, and synthetic italic style
attributes. It does not explicitly connect FontE/FontA descriptor numbers to
those engines, pixel sizes, point sizes, baselines, or glyph advances. This
reader therefore claims none of those mappings and performs no rasterization.

## Security and verification

Input must decode strictly as UTF-8, optionally with its UTF-8 BOM. NUL, DTD,
and entity-declaration tokens are rejected before XML parsing, including inside
comments/CDATA. Both parsers receive character input, preventing an XML encoding
declaration from reinterpreting the bytes after this check. Rejecting entity
resolvers prohibit external resolution. Parsing is nonvalidating; XInclude
expansion is disabled. Optional desktop JAXP/Xerces security features may be
unsupported on Android and are not the sole security boundary.

Limits: 2 MiB input, tree depth 64, 30,000 total DOM nodes, 128 attributes per
element. SAX checks element depth/count/attribute bounds before DOM allocation;
the immutable DOM conversion additionally counts text/comments/document nodes.
The byte limit bounds XML outside these element counts. Streams that temporarily
return zero bytes still make progress, and parse failures do not close them.

Run from the project root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/layout-model/Test-OriginalLayout.ps1
```

Optional `-JavaHome <jdk>` selects the existing JDK. Optional
`-AndroidJar <sdk/platforms/android-34/android.jar>` additionally compiles the
production reader against Android's API surface using Java 8 bytecode. Tests
and class output use a fresh temporary directory; no build dependencies change.

The test harness hashes each original before independently DOM-parsing it and
comparing the complete XML infoset plus every object, group, entry, selector,
and raw attribute. It checks the source geometry/defaults above, sentinels,
implicit and explicit attribute positions, duplicates, unknown content,
selector ambiguity, immutable results, malformed XML/UTF-8, UTF-16 DTD bypass,
external/parameter entity declarations, XInclude retention without expansion,
all bounds, stream ownership, and a factory that rejects optional JAXP features.

Host tests and Android API compilation do not establish Android runtime parser
behavior, selector/runtime inheritance, attribute-table meanings, original font
metrics, frame fidelity, or interaction behavior. No device or guest actions
form part of this test suite.

Verified 2026-12-11 with existing JDK 17.0.21, `--release 8 -Xlint:all`:
**PASS 24,065 checks**. Additional production-reader compilation with
`-source 8 -target 8 -Xlint:all -bootclasspath` against installed Android API 34
`android.jar`: **PASS**, without lambda desugaring or dependencies. Command:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/layout-model/Test-OriginalLayout.ps1 -AndroidJar C:/Users/Admin/AppData/Local/Android/Sdk/platforms/android-34/android.jar
```
