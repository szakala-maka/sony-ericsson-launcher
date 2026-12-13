# Message alert labels and chooser evidence

From the checkout root, run these checks with Python 3, JDK 17 and Android
platform 35 under `ANDROID_HOME` or `ANDROID_SDK_ROOT`.

```text
python android-launcher/fidelity/message-tone-label-tests/check.py
python android-launcher/fidelity/message-tone-label-tests/evidence.py
```

The first command compiles the resolver against production SonyUi with
`javac --release 8`, then uses a host SonyUi and production OriginalLanguage
to exercise 29 slots and six compact aliases across en, ar, az, ru, tr and uk.
It checks unknown names, blank translations and lookup failures. The second
command requires the private emulator checkout. It reads raw PPM frames,
events, packaged icons, menu links and audio hashes in place. Both passed.
Neither check plays audio or requires an Android device.

## What the LCD shows

The Messaging path is `artifacts/native-offline-apps/cell24-apps/`.
`65-message-settings.png` shows Settings with Message alert first and
Select / Info. In `report.json`, actions 406–412 record that frame, right
softkey, OK, wait, `66-text-message-settings.png`, right softkey and Back.
Despite the capture name, 66 shows Message alert with Select on the left,
Play on the right and no center label. There is no intervening frame showing
a Stop label or establishing playback.

The Settings path is `artifacts/native-offline-exhaustive/settings-deep-b/`.
The following commands come from `events.jsonl`. Each number identifies
`step-NNN.png` and the corresponding `step-NNN.ppm.z`.

| Frame | Keys since previous frame | Display |
| --- | --- | --- |
| 332 | Starting point | Sounds & alerts, Message alert 1 summary, Select / Info |
| 333 | Left softkey | Click, Message alert 1 through 6, with 1 checked |
| 334 | Down, left softkey | Summary changes to Message alert 2 |
| 335 | Left softkey | Message alert 1 through 6, Drops message, with 2 checked |
| 336 | Up, left softkey | Summary returns to Message alert 1 |
| 337 | Left softkey | Same chooser as 333 |
| 338 | Back | Summary still shows Message alert 1 |

The 240 × 320 RGB frames 66, 333 and 337 are identical from y=30 through
319. In all four chooser captures the second visible row is highlighted
and checked. Each 25 × 25 bank icon starts at x=4, y=68 + 31 × row, counting
from zero. The 128 fully opaque pixels of each icon agree exactly after
BGR to RGB565 conversion. The checked icon is 58914 and unchecked is 60983.
The comparison excludes partially transparent edges. At x=235 the scroll
thumb spans y=90–262 in 333 and y=116–288 in 335. This suggests another row
above Click. Its label is unconfirmed. Slots 4601 and 4602 contain No sound
and User defined, but the four captures show neither. The Settings session
establishes reopening within the session only.

## Labels and audio

`research/offline-feature-inventory/menu-00.xml` declares
`Msg_Sett_MessageAlert` twice, under Messaging general and Messaging settings.
The Settings route is `Settings_Sounds_SetMessageAlert_Id`. The packaged
`sony/linked/menu-links.json` maps MENU_MESSAGE_ALERT_TXT to 3636, the
alternate MENU_MSG_MESSAGE_ALERT_TXT to 3656 and MSG_UI_MESSAGE_ALERT_HLP
to 4600. Slot 3636 covers all six languages. Slot 3656 is blank in az,
as is 4602, where the resolver keeps the English input.

Click is 999. The English pack and LCD show Message alert 1 through
Message alert 6 at slots 4284–4289. The compact input aliases follow
`research/offline-feature-inventory/observed-menu-options.json`. The resolver
uses short Messaging Play (4749), shared Select (2270) and Stop (2279).
Other repeated English strings use the slots listed in the resolver. The
pack checks verify their text, while the English LCD alone cannot distinguish
duplicate source IDs.

`sony/sounds/provenance.json` traces messageclick.3gp and messagealert1.3gp
through messagealert6.3gp to the preset system sound directory. Drops message
is a filename stem. The existing `res/raw/alarm_drops_message.m4a` matches
the original user ringtone hash recorded in the alarm tone tests. The file
checks establish asset identity. The captures do not record sound output.
