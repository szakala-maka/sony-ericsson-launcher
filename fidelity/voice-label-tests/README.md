# K770 voice message labels

Run `python android-launcher/fidelity/voice-label-tests/check.py` from the
repository root with JDK 17 and Android SDK 35 available through
`ANDROID_HOME` or `ANDROID_SDK_ROOT`. The check compiles the production
resolver against Android and the real source tree with Java 8 compatibility.
It then substitutes a host UI and switches a single resolver through the six
bundled LNG files using the production decoder. It checks slot choices,
aliases and unchanged fallback, including three blank Azerbaijani slots.

## Evidence and scope

The [K770i User's guide, printed page 33](https://www.manua.ls/sony-ericsson/k770i/manual?p=35)
describes Menu → Messaging → Write new → Voice message. After recording,
select Stop → Send → Contacts look-up, choose a recipient, then select Send.
The first Send opens addressing. The guide leaves the start gesture unspecified.
The local [chooser study](../editor-firmware-study/README.md) places Voice
message third. The separate standalone Record sound help in
`sony/linked/menu-links.json` (MENU_VOICE_MEMO_HLP, 3807) describes Save to
stop and save or Back to stop without saving.

The recorder group spans slots 6975–6988. Its Voice message title (6988)
uses full Russian and Ukrainian forms where the chooser (4968) abbreviates.
MMS supplies Delete sound? (6533), From file (6596), From recorder (6597),
Record sound (6602), the size warning (6625) and the active-call warning
(3864). Resource availability alone cannot establish screen order.

Host aliases select existing Sony wording. Examples include Record new for
Record again, Delete sound? for Discard recording?, ready to use for Ready,
Remaining: for Time left, and the short Failed and Saved statuses. The
separate original Seconds remaining: key preserves the pack's line breaks.
Slots 243, 3864 and 5860 are blank in az, so those requests retain their
input text. This suite does not exercise hardware, playback or MMS delivery.
