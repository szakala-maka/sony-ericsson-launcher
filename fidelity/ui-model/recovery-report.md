# Original menu declaration model

## Source and verified scope

`OriginalMenu.java` reads the real recovered `research/offline-feature-inventory/menu-00.xml`,
the extraction identified as `/tpa/preset/system/menu/menu.ml`. Input identity:

- 79,106 bytes
- SHA-256 `9f2e48dba3ae8f08dcf7337bdf2b00444c9a32975c079a32bbe79f3cc8e2f35c`
- 42 `menu`, 309 `element`, 368 `label`, 105 `icon`, 268 `link` declarations
- 366 text-resource references; two original inline `Debug Menu` literals
- All 268 links have `type="internal"` and empty bodies
- Icon positions: 21 `unselected`, 21 `selected`, 20 `shortcut`, 43 `left`;
  all 105 use `source="internal"`
- 14 `lock="icons"` declarations and two `replace="next"` declarations

This is native Java 8 source usable by Android, with JDK/Android DOM APIs and no
external dependencies. It executes no firmware and contains no emulator,
replacement artwork, Android widgets, or guessed application labels.

The immutable XML tree retains element names, namespace URIs, all attributes,
ordered children, whitespace text, comments, CDATA, processing instructions,
and unknown subtrees. Typed views expose original menu/element IDs, layout
names, label types/text IDs, every icon position/source/reference, links,
accelerators, highlights, replacement and lock attributes. Unknown icon states,
layout names and link types remain exact strings rather than being coerced into
an invented fixed vocabulary. Foreign-namespace elements remain opaque XML.

`originalBytes()` and `writeOriginal(OutputStream)` preserve the exact original
bytes, including encoding declaration, BOM if present, attribute order, entity
spellings and original line endings. `XmlNode.xml()` is a semantic XML fragment
serializer, not a byte-preserving serializer; a fragment using inherited
namespace prefixes requires its ancestor namespace context. Serializing the
whole root preserves that context. The model's attribute map contains XML
parser-normalized values; original lexical forms remain in the original bytes.

## API for the native renderer

```java
OriginalMenu source = OriginalMenu.parse(inputStream); // caller closes stream
OriginalMenu.Menu desktop = source.uniqueMenu("MainMenu");
String layoutName = desktop.layout();                 // DesktopTopMenuGFX2
String accelerator = desktop.accelerators().get(0).text(); // MapToKeypad
String highlight = desktop.highlights().get(0).text(); // exactly "4"
for (OriginalMenu.Entry declaration : desktop.entries()) {
    // Source declarations ONLY. Recover runtime projection before rendering.
    OriginalMenu.Visibility visibility = declaration.visibility(); // UNRESOLVED
    String originalId = declaration.id();
    Map<String, String> allAttributes = declaration.xml.attributes;
}
```

`menus()` and `entries()` are document-order declaration indexes, not flattened
navigation screens. `Menu.entries()` and `Entry.menus()` return direct children
only. IDs are not globally unique: `Menu_DataComSettings` occurs twice, and 12
element IDs repeat. `menusById` / `elementsById` return every occurrence in source
order; `uniqueMenu` refuses zero or multiple matches. `xml.path` identifies each
structural occurrence without altering its original firmware ID. Attribute
absence (`null`) remains distinct from an explicitly empty attribute (`""`).

The exact MainMenu declaration order is:

1. `PlayNow` (`replace="next"`)
2. `OperatorWebPage`
3. `InternetServices`
4. `Entertainment`
5. `Camera`
6. `Messaging`
7. `MediaPlayer`
8. `FileManager`
9. `Phonebook`
10. `MenuItem_SetTemporaryAlarm`
11. `DesktopCallListLink_Hook_Id` (`replace="next"`)
12. `Calls`
13. `Organizer`
14. `Settings`

This list does **not** establish 14 visible desktop positions, or prove how
the replacement declarations select those positions. No item is dropped,
reordered, treated as a fallback, or assigned a guessed keypad number.

## Resource resolution

`Label.requireText(OriginalResources)` resolves an actual `textid` through a
provider or returns an unambiguous original inline `<text>` literal. It throws
`MissingResourceException` for absent providers, missing/undecoded text, and
unrecovered mixed/unknown label forms. It never turns an ID into a friendly name.

`Icon.requireResource(OriginalResources)` forwards the exact source, identifier
and position to the provider and requires a returned resource. It never
substitutes another icon state or generates artwork. `ResourceData` requires
nonempty original encoded bytes and original-resource provenance; bytes are
defensively copied. A text resource also supplies text decoded by the real
format decoder. The provider owns format decoding and must supply genuine
recovered data: this model cannot authenticate arbitrary caller-supplied bytes
or independently prove that decoded text matches them. Tests use explicitly
marked synthetic sentinels only to verify provider plumbing, never as assets.

No text pack, icon decoder, font, layout geometry or Android resource bridge is
implemented here. Those belong to the separate original-resource and renderer
workstreams. Display strings and images are unavailable until they provide
actual resources.

## Explicitly unresolved original runtime conditions

- Every element has `visibility() == UNRESOLVED`; the menu engine's visibility
  predicates, availability/enabled state, SIM/operator/accessory/feature hooks,
  personalization and runtime menu insertion are not recovered by this XML.
  The source does not name these predicates; this model does not invent them.
- All internal links remain `UNRESOLVED_INTERNAL_HOOK`. Their empty XML bodies
  provide no callable address or Android action. Element IDs are retained for
  later recovered binding; no hook is automatically mapped to an Android app.
- `replace="next"` is recorded as `REPLACEMENT_SELECTION`, without assuming
  precedence, chain length, skip rules, destination, or fallback eligibility.
- `lock="icons"` is recorded as `LOCK_POLICY`, without assuming its scope or
  inheritance rules. Descendants are never promoted to visible because they
  lack their own `replace` or `lock` attribute.
- Named layouts require `LAYOUT_GEOMETRY` recovery; no Android arrangement is
  inferred. An absent layout is kept absent, without guessed inheritance.
- `MapToKeypad` requires `ACCELERATOR_MAPPING` recovery. Highlight `4` requires
  `HIGHLIGHT_INTERPRETATION`; no zero/one-based, ordinal, or visibility semantics
  are assumed.
- `unavailable` / `helptext` labels remain labels, not evidence that an item is
  currently available or unavailable. Accessory/debug/hidden container names
  likewise do not determine visibility.
- Unknown attributes and children remain available in the XML tree for future
  behavior recovery. The model does not claim their semantics are implemented.

`isRuntimeComplete()` is always false. A consumer must independently recover
and verify the original runtime projection, key/state behavior and geometry
before it can claim a faithful UI. There is deliberately no `visibleEntries()`
API or executable internal-link fallback.

## XML security and limits

The parser strictly decodes UTF-8 bytes before DOM parsing; a character-stream
input prevents an encoding declaration from reinterpreting unscanned bytes.
An optional UTF-8 BOM is handled while retaining the original bytes. NUL,
`<!DOCTYPE` and `<!ENTITY` tokens are rejected before creating the XML factory.
The token rule is intentionally conservative: it also rejects these sequences
inside comments or CDATA. This is compatible with the real recovered source.

Validation, XInclude and entity expansion are disabled. Available JAXP/Xerces
features additionally disable external general/parameter entities, external
DTD loading, DTD/schema access, and enable secure processing. Android factories
may not implement those optional features/attributes; the unconditional lexical
guard and a resolver that always throws remain the security boundary. No
system ID, URL fetcher, schema resolver or stylesheet processor is used. Inert
XInclude, schema-location attributes and stylesheet PIs are preserved, not run.

Limits: 2 MiB source, 128 nested element levels, 50,000 XML nodes. Byte limits
are enforced during stream reading; tree depth/node limits are checked during
immutable-model construction after DOM parsing. DOM construction itself is
bounded by the source cap and has no entity-expansion amplification. No claim
of a separately bounded DOM heap budget is made.

## Verification

From the project root, using the already installed JDK 17:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/ui-model/Test-OriginalMenu.ps1
```

The helper compiles with `javac --release 8 -Xlint:all`, writes classes to a
unique system-temporary directory, then runs the host suite. It installs
nothing, changes no execution policy persistently, and launches no emulator.

Verified result: **PASS, 34,764 assertions**, compilation exit 0 with no warnings,
test exit 0. This count includes whole-tree comparisons against the original
source and its semantic roundtrip, rather than only counts or selected IDs.

The tests pin the exact source length/SHA-256 and compare every XML node's
kind/name/namespace/value/attributes/nesting/child order against an independent
DOM oracle. They check all declaration counts and original MainMenu ordering,
icon states, duplicate-ID occurrence paths, unresolved links/visibility, exact
byte roundtrip, semantic XML roundtrip, immutable data, unknown attributes/
subtrees/namespaces/CDATA/PIs, missing-resource refusal and provider arguments.
Malformed XML, invalid UTF-8, UTF-16, DTD/internal and external entities,
parameter entities, entity-expansion declarations, XInclude and size/depth/node
limits are exercised. External DTD/entity tests assert rejection happens before
the factory/parser/resolver, including a misleading encoding declaration.

Host parsing and model tests do not establish Android DOM-provider behavior,
Android integration, resource decoding, screen fidelity or runtime menu logic.
No device actions or Android installs were performed in this workstream.
