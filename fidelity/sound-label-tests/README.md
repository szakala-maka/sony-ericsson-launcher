# K770 file manager sound labels

Run `python -B android-launcher/fidelity/sound-label-tests/check.py` from the
repository root with JDK 17 and Android SDK platform 35 under `ANDROID_HOME`
or `ANDROID_SDK_ROOT`. The first compilation uses Java 8 and the production
SonyUi. The host test uses a small SonyUi stand-in and the production
OriginalLanguage decoder. It checks all 54 selected slots in the bundled
en, ar, az, ru, tr and uk packs, exact key matching, language changes and
unavailable resources. No Gradle, device or private capture is required.

## LNG evidence

Use `SoundLabels.text(ui, english)` for fixed UI strings. Keep filenames and
metadata separate. The lookup preserves original line breaks, including in
`Cannot play\nthis sound` (1274) and `Media file\nnot found` (4142).
The test searches all English resources for the five absent requested keys
`Play sound`, `Rewind`, `Fast forward`, `Open with` and `Unsupported file`.
These pass through unchanged. Available alternatives include `Play` (1307),
`Play sounds` (7709), `Cannot play this file` (1058), `Playback failed`
(4143) and `Unsupported media format` (4240).

When several English strings match, the file manager and player blocks
guide slot selection. For example, 1307 gives Azerbaijani “Çal” and Turkish
“Dinlet” for audio. Adjacent 1308 gives “Göstər” and “Oynat”. The paired
Next and Previous keys use 6077 and 6080 beside Now playing and Play.
Sounds uses 6986 beside the sound recorder. Sound uses 6904 because 3761
has a blank Azerbaijani entry. The choices establish available translations.
They do not establish which controls appear during playback.

## Original file artwork

The local compatibility capture `artifacts/native-offline-exhaustive/files-final-b/step-125.png`
shows Music, a selected MIDI file and Play / More softkeys. The existing
`file-list-view-tests/FileListViewTest.java` capture checks place 59954 at
(4,99), 59932 at (4,161) and 59930 at (4,223). Steps 126 and 127 show the
file actions menu with Send and Information.

The original records under `native-shell/src/main/assets/sony/bank/` matched
the SHA-256 values in `artifacts/android-launcher/resource-linker/linked-v2/icon-bank.json`.
Visual inspection of the corresponding decoded PNGs identified these assets.

| Dimensions | IDs and artwork |
| --- | --- |
| 25 × 25 | 59921 green play triangle, 59928 single note, 59954 music folder |
| 25 × 25 | 59923 3GP audio, 59924 AAC, 59926 ASF, 59930 M4A, 59932 MID, 59933 MP3 |
| 25 × 25 | 59935 REAL, 59937 SMAF, 59938 WAV, 59939 WMA, 59940 XMF |
| 42 × 32 | 59984 paired notes, 59988 quarter note, 59989 eighth note |
| 60 × 45 | 59955 music folder |

FileListView uses 59928 as the generic audio icon and PictureCanvas uses
59984 for the audio thumbnail. Placement of these icons on a separate
playback screen remains unverified.
