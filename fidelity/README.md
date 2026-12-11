# Authentic K770 Android port

The requested result is a **native Android launcher**, with the original Sony
Ericsson experience and physical-key HOME behavior. It must reuse actual
resources, file formats and recovered UI behavior from this emulator. The
emulator is a development reference, not an Android runtime to ship. The prior
native Android widget and
replacement-art prototype is explicitly rejected; its APK and tests are not
fidelity evidence.

## Acceptance contract

- Original wallpaper/theme containers, icons and selected variants, fonts and
  text resources, menu XML, layout geometry, highlighting, softkey bars,
  animations and interaction timing. Preserve provenance and decoded bytes.
- Original menu ordering and state transitions, editors, options, Back/clear,
  held keys and multi-tap behavior; derive behavior from original execution or
  recovered code rather than inventing analogous Android screens.
- Preserve the original 240×320 LCD coordinate system. Android presentation may
  scale that image while preserving aspect ratio, but must not reflow it into
  Android widgets. Compare native LCD buffers before Android scaling.
- Real D-pad, centre, softkeys, Back, clear and numeric input; no software phone
  keypad or cosmetic handset body.
- Real Android app launching and calls/SMS/files/media integrations through
  identified original menu/provider boundaries. Redirect to Android where needed
  while retaining the original preceding experience and return behavior.
- Native Android implementation of the UI renderer and state machines. Do not
  bundle QEMU, execute the original firmware, or port the emulator to Android.
  The installed launcher must not depend on a PC, desktop process, browser page
  or network connection for its Sony interface.
- Local SDK/NDK build, private source repository and GitHub Release APKs. No
  GitHub Actions. No new release called faithful until original-screen and
  original-interaction comparisons pass.

## Work graph and ownership

| ID | Depends on | Output/owner | Verification |
| --- | --- | --- | --- |
| F1 | original sources | resource worker: tools/, resources.md | exact source hashes, paths, format decoding and original asset inventory |
| F2 | original source/evidence | behavior/layout recovery | original geometry, text metrics, menu actions, editors and key state machines |
| F3 | user native-only clarification | root: reject emulator-runtime path | QEMU/NDK cross-build task canceled; no emulation shipped |
| F4 | F1/F2 | root: native Android UI renderer/controller | decoded original resources and recovered layout/behavior, no replacement widgets/art |
| F5 | F2/F4 | root: Android bridges | original-style menu actions reach Android services/apps and return coherently |
| F6 | F1/F2/F4/F5 | root: fidelity evidence/release | frame comparisons and interaction traces against original emulator; private local-build Release |

## Current evidence anchors

- `research/offline-feature-inventory/menu-00.xml` defines original
  `DesktopTopMenuGFX2`, `MapToKeypad`, initial highlight 4, ordered menu elements,
  text IDs, internal icon IDs and selected variants.
- `k770/semcfs.py` reads actual factory filesystem formats; `artifacts/files/`
  contains earlier original extractions. Inspect exact input identities before
  reuse, and do not write into them.
- `third_party/senew-emu/qemu/hw/arm/` and the maintained native build contain
  the reference DB2020 ARM execution/LCD/keypad model. The desktop offline workflow
  uses a compatibility startup image; it is not proof of authentic security
  boot, Normal-mode radio or complete hardware functionality.

These source-workspace references identify existing evidence. They are not
bundled Android assets, and their presence does not prove an Android port.

`runtime-map.md` preserves source facts from an earlier investigation. Its
recommendation to host firmware execution was explicitly rejected by the user's
native-only clarification and is not the adopted architecture. Source-level
observations may inform the native implementation and reference comparisons.
