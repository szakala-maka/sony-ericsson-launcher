# K770 voice control labels

Run `python android-launcher/fidelity/command-label-tests/check.py` from the
checkout with JDK 17 and Android SDK platform 35 under `ANDROID_HOME` or
`ANDROID_SDK_ROOT`. The check compiles the production resolver for Java 8
against API 35. A host-only SonyUi stand-in supplies the original LNG decoder
with the bundled en, ar, az, ru, tr and uk files. Temporary classes stay in
this directory and are removed after the check.

## Menu evidence

The original `tpa/preset/system/menu/menu.ml` lines 656–686 and
`sony/linked/menu-links.json` identify these Settings entries in order.

| Element | English name | Name slot | Help slot |
| --- | --- | --- | --- |
| Settings_VoiceControl_Id | Voice control | 3806 | 3805 |
| VoiceControl_VoiceDial_Id | Voice dialling | 7970 | 7971 |
| VoiceControl_AnswerCalls_Id | Voice answer | 7967 | 7964 |
| VoiceControl_CallerIdPlayBack_Id | Play caller name | 7898 | 7897 |
| VoiceControl_MagicWord_Id | Magic word | 7915 | 7913 |
| VoiceControl_EraseAll_Id | Delete all | 7905 | None |

The firmware LCD capture `artifacts/native-offline-settings/third/081-voice-control.png`
shows Voice dialling selected, Delete all greyed out and Select / Info on the
softkeys. The capture establishes the list state only. The following actions
are inferred from the English LNG prompts.

* Voice dialling help describes activating calls by name. Slots 7945–7946
  prompt for a name after the tone. Contacts distinguish recorded and
  unrecorded commands in 2706–2708 and require a number in 2381.
* Voice answer help describes answering and rejecting with a handsfree kit.
  Slots 7956, 7942 and 7943 prompt for two recordings, ANSWER and BUSY.
  Slots 7933–7934 ask the user to listen and confirm. Slot 7963 prompts
  for environments. Slots 7927–7930 name four possible environments.
* Magic word help describes holding the volume button to activate voice
  control and substituting a spoken phrase with certain accessories. It
  describes marking checkboxes and confirming. Slots 7914, 7944, 7912 and
  7916 cover phrase choice, recording, environment selection and battery
  cost. The evidence leaves the volume direction, hold duration and exact
  sequence of dialogs unverified.
* Slots 7904–7906 cover an empty list and deleting all voice commands.
  The capture does not establish a confirmation flow.

## Resolver choices

The test exercises 121 distinct original slots, including every distinct
English key from 7897 through 7978. When English strings repeat, the first
slot wins. For example, Arabic 7919 and 7925 differ in line breaks, and
7945 and 7946 differ in punctuation. Both the original English line breaks
and single-line prompts resolve to the selected pack's unmodified text.

| Additional input | Original wording | Slot |
| --- | --- | --- |
| Voice answering | Voice answer | 7967 |
| Erase all | Delete all | 7905 |
| Record again | Record new | 6977 |
| Speak now | Please say the name after the tone | 7945 |
| Number required prompt without the trailing space | Same prompt with trailing space | 2381 |

Use Speak now only for name dialling. The answer, busy and magic word
recordings have separate prompts in 7942–7944. Azerbaijani slots 2709
(`Voice command:`) and 5952 (`Try again`) are blank. The resolver returns
the input unchanged for blank or unavailable resources and unknown keys.
The host test does not exercise audio, hardware gestures or calls.
