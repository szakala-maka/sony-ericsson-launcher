# K770 voice message display

Run `python -B android-launcher/fidelity/voice-view-tests/check.py` from the full
checkout, or `python -B fidelity/voice-view-tests/check.py` in the launcher.
Use JDK 17 and set `ANDROID_HOME` or `ANDROID_SDK_ROOT` to an SDK with API 35.
Add `--main` in the full checkout to check the private R8BC004 MBN directly.

The test compiles the production view with SonyUi and API 35 using
`javac --release 8`. The host run uses the production icon and language
decoders, the Sony regular font and the headless graphics classes from
the player tests. It checks all four states, frame changes, clipping,
amplitude bounds, replay progress, long captions and the final countdown
in all six language packs. The host records title, keys and progress calls.
Android draws those elements and rasterizes text on the device.

## Original evidence

| R8BC004 MAIN address | Observed use |
|---|---|
| 0x45CDC824 | Six 18-byte records for 62168–62173 in order, each with delay field 150. The following descriptor references all six. File offset 0x1B9FD64. |
| 0x45092224 | The recorder selects the first reel frame. Mode 2 uses Stop, while the default uses Save. |
| 0x45092538, 0x45092590 | The recorder builds minutes, a colon and two seconds digits, preceded by Recording (6979) and a newline. |
| 0x450926D0, 0x450926FE | The remaining-time branch starts at 10 and selects warning 60915. The formatter at 0x450925B8 appends the number to slot 6983. |
| 0x4509275C | The recorded-sound screen uses speech bubble 62174. The formatter at 0x450925DC combines a name and duration. |

All eight body assets are 195×94 with zero offsets. The smaller 25×25
icons 60118 and 60847 belong to the Entertainment menu and Write new
chooser respectively. The body uses the original bank at native size.

No recorder LCD was identified in the retained offline or launcher study
captures searched. The screen coordinates, type sizes, static ready frame,
reel reuse for playback, amplitude meter and progress bar are launcher
choices. The delay field is interpreted as milliseconds. Live timing,
Android font shaping and handset pixel fidelity remain unverified.
