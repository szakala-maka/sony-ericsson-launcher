# Call history labels and empty popup

Run `python android-launcher/fidelity/call-history-label-tests/verify.py` from the project root with the installed JDK. It compiles into a temporary directory, reads the original English LNG and VanillaGlow artwork, and checks the draw calls with a host Canvas double. The reference comparisons run when the private captures are available.

## Capture evidence

In `artifacts/native-offline-exhaustive/settings-final-01/report.json`, steps 034, 035 and 036 follow actions 51, 52 and 53. Pressing the left softkey on standby opens the **Call lists empty** information popup. Pressing the same key again dismisses it. Step 035 shows **OK** alone on the left. The capture establishes this path only. It does not show the result of a denied Android permission, a provider failure, or an empty filtered tab.

The launcher supplies the standby wallpaper, operator, date and time with a status clock. The popup dims only rows 28 through 289. The factory Canvas tint approximates the original RGB565 blending. In the host blend model the 3,144 left-edge pixels differ by at most one RGB565 step per channel between steps 034 and 035. Other themes use their own popup dim color.

The original 214 × 234 `Popup_image` begins at (13, 41). The 25 × 25 bank icon 60236 begins at (25, 144). After the launcher's channel swap and LCD quantization, all 252 opaque icon pixels and 33,234 sampled panel pixels match step 035. The English text occupies x=54–214 and y=150–171. The 25 px font origin at (53, 167) is inferred from those bounds. The host test checks placement and leaves Android glyph rasterization unverified.

## Label choices

The helper resolves slots through the active phone language on each lookup. Missing keys, empty translations and I/O failures preserve the supplied text.

| Controller key | English LNG text | Slot |
|---|---|---|
| Call list is empty, No calls | Call lists empty | 987 |
| Private number | Withheld | 997 |
| Loading... | Loading | 3072 |

Other requested keys match the supplied English exactly. The call-list group supplies **All**, **Answered**, **Missed**, **Dialled**, **Unknown**, and the three empty-tab messages. **Missed calls** uses the longer label at 2312. For duplicate English strings, the IDs select matching call-list or shared labels where available. English matches for Android-specific states such as **Blocked** and **Rejected** do not establish original call-list behavior.
