# K770 TrackID labels

Run `python android-launcher/fidelity/track-id-label-tests/check.py` from the
repository root with JDK 17 and Android SDK 35 (`ANDROID_HOME` or
`ANDROID_SDK_ROOT`). This checks the menu links, compiles the resolver with
Java 8 compatibility against Android, then uses the production LNG decoder
with a host UI to switch between en, tr, ru, ar, uk and az. It requires no
device, microphone or network.

## Entry and keys

The K770i user's guide describes title, artist and album results on
[printed page 45](https://www.manua.ls/sony-ericsson/k770i/manual?p=47).
[Page 46](https://www.manua.ls/sony-ericsson/k770i/manual?p=48) gives
Menu → Entertainment → TrackID™ for external sound and More → TrackID™
while the radio is playing. The packaged `sony/fs/tpa/preset/system/menu/menu.ml`
lines 61–66 declare the internal `MusicRecognition` entry. The packaged
`sony/linked/menu-links.json` resolves `MENU_TID_TRACKID_TXT` to 3770,
`TID_LIST_ICN` to 62207 and `TID_START_MUSIC_RECOGNITION_HLP` to 7229.

Two saved 240 × 320 original LCDs establish the entry points. Paths are
relative to the project root and may require the local evidence archive.

* `artifacts/native-offline-entertainment/remaining-first/007-entertainment.png`
  shows a dimmed TrackID™ between Games and Video player in flight mode.
  Radio has focus, so the visible Info key belongs to Radio.
* `research/offline-activity-shortcut-native/runs/activity-shortcut-01/step-018.png`
  highlights TrackID™ fourth in My shortcuts with Select left and More right.

The LNG strings establish the actions. Neither frame shows the app interior.
Start on left/centre and Info on right are suggested mappings. Cancel during
sampling and Back to leave are also inferred. The evidence does not establish
an automatic recording, a clip duration, an in-app layout or a history key.

| Slot | English wording or purpose |
| --- | --- |
| 7222 | Hear a song you want to know more about? |
| 7223 | Press Start to identify music |
| 7221 | Press Info to find out how. |
| 7230 / 2209 | Start / Info |
| 7227 | Sampling music. Please wait. |
| 2051 / 2558 | Identify music / No matches |
| 5952 | Try again |

Use the TrackID Start slot 7230, which gives Russian Старт. Generic Start
2278 gives Пуск. The aliases Identify and No match use the complete Sony
phrases above. The Azerbaijani 5952 is blank, so the English input survives.

## Local interpretation

The extracted `tpa/preset/default/restore/music-recognition-restore.xml`
has separate FM and TrackID info flags. Slot 7229 describes sending audio
over the Internet. Use a local explanation for Info and leave the profile,
service and response messages out of the local flow. Arabic 7227 also
describes sending a clip, so the resolver uses the recorder status 6979
there. The other five packs keep their sampling text.

History is a local addition. The browser group supplies History (7594),
History list empty (7593), History deleted (7592) and Delete all history
(7516). The original TrackID group provides no evidence of a history list.
The host tests cover label selection and fallback only.
