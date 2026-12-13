# Organizer → Light

`Menu_FlashLight` routes to `SonyLightApp` (ID `light`). Up and Down move the cursor.
Select or the left softkey applies the highlighted mode. Back and the right softkey
exit. Off, expiry, pause and exit release the current session. Only the cursor survives restore.

## Local evidence

- The bundled `sony/fs/tpa/preset/system/menu/menu.ml` (line 552) and
  `sony/linked/menu-links.json` identify `MENU_FLASH_LIGHT_TXT` (3571, Light)
  and the Organizer row's `FLASH_LIGHT_MENU_ICN` (60122).
- The local K770 MAIN NOR image has little-endian words 5462, 2244, 2242,
  6747 at offset `0x3d532c`. The first three English LNG slots read
  **On for 1 minute**, **On**, **Off**. The handler at `0x4541715c` selects
  timed on (literal `0xea60` ms), steady on and off in that order. The list
  setup at `0x454171dc` uses title 3571. The fourth flashing mode is omitted.
- Layout uses the shell's `SonyUi.choiceRows` and 25×25 radio marks
  58914/60983 at x=4, y=68 + 31 × row, as in `../alarm-view-tests/verify.py`.
  This is shared picker evidence. No Light-specific frame was verified.
  Busy, Not available and No access are localized Android status adaptations.

## Verification

Run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Test-Light.ps1`
here with JDK 17 and Android SDK 35 in `ANDROID_HOME`. The host suite uses
a fake clock and backend, checks six original language packs and three icons,
then javac compiles against API 35 and the current shell source.

For Android tests use `new SonyLightApp(ui, fake, 100L)` for a 100 ms timeout
or omit the third argument for 60 seconds. Implement `LightBackend.start(Listener)`
and `stop()`. Deliver `listener.onState(LightBackend.State.ON)` on the main
thread, synchronously or later. IN_USE, UNAVAILABLE and DENIED end the session.
The injected path never queries camera hardware or requests permission.

Only an explicit activation can request CAMERA, if Android rejects the torch API
for lack of access. Select again after granting. CameraManager exposes state
without an atomic ownership token. Light refuses an already-lit torch, abandons
ownership on reported off or unavailable, and never retries a failed release.
An unreported concurrent takeover cannot be distinguished. No physical torch was tested.
