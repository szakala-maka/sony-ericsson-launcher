# K770 voice command LCD

Run `python -B android-launcher/fidelity/command-view-tests/check.py` from the
checkout with JDK 17 and `ANDROID_HOME` or `ANDROID_SDK_ROOT` pointing to an
SDK with Android 35. Add `--main` to verify resource references against the
private R8BC004 MBN in the full checkout.

The test builds CommandView with production SonyUi using `javac --release 8`.
The host run uses the production icon and LNG decoders, CommandLabels, the
bundled Sony regular font and the headless graphics classes from
`now-playing-tests/host`. It checks the speech artwork, 21-character number
fit, original prompts in six packs, clipped drawing, meter levels, four-second
progress, menu labels, selection, visible icon IDs and failure cleanup.
Title, softkeys, progress and scrolling menu calls are recorded at the SonyUi
boundary. The host uses Java font metrics and does not verify Android shaping,
menu animation or device pixels.

## Evidence

- `fs/tpa/preset/system/menu/menu.ml` in the Sony assets defines
  `Menu_VoiceControl_Id` in the order Voice dialling, Voice answer, Play
  caller name, Magic word, Delete all. No row icon is specified.
- `artifacts/native-offline-settings/third/081-voice-control.png` shows
  those five plain rows on a 240 by 320 LCD. Text starts at x=4, the
  inset highlight starts at (15,64), the row pitch is 31 and the divider
  is at y=235. Select and Info are visible. Delete all is dim in that
  capture. The view delegates lists to SonyUi.securityRows. The caller
  supplies actions and the interface has no disabled-row argument.

| R8BC004 MBN file offsets | Observation |
| --- | --- |
| 0x100BD2C, 0x100BD36, 0x100BD56, 0x100C7F8 | Voice answer uses slots 7967, 7960 and 7961. A conditional row marker loads speech bubble 58733. |
| 0x100DF42, 0x100DFA6, 0x100E2AC | Voice commands and New voice use 7973 and 7918. Saved command rows load 58733. |
| 0x100CFF8, 0x100D13A, 0x100D394 | The same routine receives voice indicator 60458 with flags 1, 0 and 0. Nearby 0x100D1CC loads the name prompt 7946. |
| 0x100D7C0 through 0x100D7D4 | The recording branch selects name, Answer, Busy or Magic word prompts 7946, 7942, 7943 and 7944. |
| 0xF5567C | The recorded-sound screen uses the 195 by 94 speech illustration 62174. |

The retained settings LCD establishes the outer menu. No recording prompt LCD
was found. Reusing the large speech illustration, positioning the listening
indicator, marking both saved and unsaved command choices, assigning shortcut
icons, and drawing the peak and elapsed bars are launcher choices. The menu
uses the shared seven-row window and selected-label panning. A long number
can be clipped in the list with motion disabled. The prompt sizes the full
number to fit. No microphone, recognition or device behavior is tested here.
