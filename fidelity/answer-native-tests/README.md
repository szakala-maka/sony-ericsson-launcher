# K770 answering and caller name settings

Run `python android-launcher/fidelity/answer-native-tests/check.py` from the emulator
checkout with a JDK and Android SDK 35. The host pass compiles the production
sources and exercises them with synthetic calls, a silent speech engine and six
packaged LNG files. Add `--original` in the private checkout for the two MAIN
tables and four original LCDs. Neither pass places calls or plays audio.

## Firmware evidence

| Resource | LNG slots |
| --- | --- |
| Settings_AnswerMode_Id, MENU_ANSWERING_MODE_TXT | 3495 |
| Normal, Any key, Automatic | 39, 3496, 3500 |
| VoiceControl_CallerIdPlayBack_Id, VC_CALLER_ID_PLAYBACK_TXT and HLP | 7898, 7897 |
| GUI_ON_TXT, GUI_OFF_TXT, GUI_SELECT_SK | 2244, 2242, 2270 |

The original R8BC004 MAIN has consecutive little-endian 32-bit answering
choices at file offsets 0x297BDC and 0x1B93608. English has multiple copies
of Normal. These tables identify slot 39. In settings-deep-b steps 277,
279, 281 and 382, bank records 58914 (checked) and 60983 (empty) match all
128 opaque pixels per radio at x=4, y=68+31 times the zero-based row.
The Play caller name title and original voice-command help are linked from
menu.ml. Its On/Off layout follows the shared Sony radio picker by inference.

## Launcher behavior

Up or Down moves focus. Select or the left softkey saves and exits.
Back or the right softkey cancels. Automatic stays visible and cannot
be selected. Normal and Off are the initial launcher settings, shared
across profiles. Only two booleans are persisted in sony-answer-v1.
The English restriction notes describe Android behavior.

The call screen checks `SonyAnswerApp.anyKey(context)`. The service owns
one `CallerAnnouncer(context)` on its main thread. Supply a stable ringing
Call token and only the matched local Contacts name after presentation
checks. Empty names cancel pending or active speech. Call
`update(null, "")` when ringing ends or is silenced, withhold silenced
calls from future updates and call `close()` on service teardown.

Android speech replaces the original recorded voice command. It depends
on the selected Android engine honoring its installed offline voice and
embedded synthesis declarations. The code checks access before binding,
again before submission, and every 200 ms during a bounded ten-second
session. Host doubles cannot establish vendor behavior or audio routing.
