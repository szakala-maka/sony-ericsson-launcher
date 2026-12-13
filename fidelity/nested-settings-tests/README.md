# Nested Settings LCD checks

Run `python -B android-launcher/fidelity/nested-settings-tests/check.py --original`
with JDK 17 and Android 35 under `ANDROID_HOME` or `ANDROID_SDK_ROOT`. Omit
`--original` for checkouts without the private LCD captures.

The Java 8 compile uses Android 35, production artwork, chrome, navigation
and menu motion. A view signature stands in for the Activity and service
dependencies. The headless run reads the original menu, text table, language
packs, theme and font. It checks row order, softkeys, enabled state, label
panning, focus travel, dividers and a synthetic eight-row scroll. The host
records chrome calls and uses Java font metrics. Android text shaping, bitmap
alpha during animation and key dispatch require separate device checks.

## Evidence and limits

- `artifacts/native-offline-settings/third/081-voice-control.png` shows five
  rows, a highlight spanning x=15–214 and y=64–95, and a 118-pixel divider
  at (57,235). The first four entries declare help in the original menu.
  The disabled Delete all ink approximates a half-opacity gray, measured
  against the same wallpaper region in `050-security.png`.
- `artifacts/native-offline-exhaustive/settings-deep-b/step-517.png` and
  `step-533.png` show four Manage calls rows with the same 31-pixel pitch
  and divider at y=204. Flight mode dims Call waiting and Restrict calls
  and moves Info left on the disabled first row. Android keeps the carrier
  entries enabled, uses Select on the left and shows Info on the right
  when the selected entry has help. Accept calls has Select alone.
- The original menu also declares iconless Restrict calls, Closed groups,
  Divert calls, voice and video branches. Their geometry follows the two
  measured lists. Their visibility and carrier actions depend on the caller.
  The seven real menus have at most seven rows.
