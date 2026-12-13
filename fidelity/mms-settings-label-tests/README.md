# K770 MMS settings labels

Run `python android-launcher/fidelity/mms-settings-label-tests/check.py` from the
repository root with JDK 17 and Android SDK 35 (`ANDROID_HOME` or
`ANDROID_SDK_ROOT`). The check compiles the resolver with the real SonyUi and
Java 8 compatibility, then uses a host SonyUi stand-in and the production
OriginalLanguage decoder. It compares each English key to the selected slot
and its exact text across en, ar, az, ru, tr and uk. It also checks missing,
blank and failed lookups, null inputs and unknown keys.

## Handset evidence

Frame numbers below are file suffixes in
`artifacts/native-offline-exhaustive/pim-followup-01/step-NNN.png` under the
repository root. These are the observed MMS settings. The handset's selected
values describe the captured session only.

| Screen and title slot | Frames | Rows in display order with LNG slots | Observed selection |
| --- | --- | --- | --- |
| Validity period (4928) | 332, 334, 336, 338 | 1 hour (4923), 12 hours (4925), 1 day (4922), 1 week (4924), Network maximum (4927) | Network maximum, then 1 week, then Network maximum |
| Auto download (3858) | 234, 236 | Always (3853), Ask in roaming (3854), Not in roaming (3856), Always ask (3852), Off (3857) | Always |
| Accept messages (3846) | 238, 240, 242, 248 | Advertisements (3908), Anonymous (3909) | Both checked, then Anonymous only, then both |

Both radio lists show Select (2270). On the checkbox screen the left key
changes from Unmark (2283) to Mark (2222) after clearing Advertisements.
Save (2264) stays on the right. The parent shows Edit (2196) and Info (2209).
Frame 338 provides the full spelling of the scrolling Network maximum row.
The original help texts are at 4926, 3855 and 3845 respectively.

The other picture-message labels follow the creation mode and scaling lists
(218, 226), MMS profile (250, 252), signature (272, 278, 280, 282), and report
screens (316, 324). Duplicate English text can differ in other languages.
For example, the Russian filter at 3909 reads “Анонимные”, while 7453 reads
“Анонимно”. The resolver uses the MMS filter slot.
