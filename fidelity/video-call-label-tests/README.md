# Video call labels

Run `python android-launcher/fidelity/video-call-label-tests/check.py` from the
checkout with JDK 17 and Android SDK platform 35 under `ANDROID_HOME` or
`ANDROID_SDK_ROOT`. The check compiles the resolver against the production
sources and API 35 with Java 8 compatibility. A host-only SonyUi stand-in
then supplies the production OriginalLanguage decoder with the bundled en,
ar, az, ru, tr and uk packs. Temporary classes stay inside this directory.

## Entry and choice evidence

* In `tpa/preset/system/menu/menu.ml`, Organizer places MultimediaTelephony
  between Applications and Calendar. The element has an internal link and
  no help label. In `linked/menu-links.json`, MENU_MMT_TXT resolves to 3642
  (Video call), LIST_MENU_VIDEO_CALL_ICN to 60455 and RN_SHORTCUT_LIST_VT_ICN
  to 61038. Slot 2216 abbreviates the title in several packs.
* Slots 4024 and 4035 match in all six packs. The English help reads
  “Enter a number or select a contact to call.” Slot 4036 is Make video call.
  Slot 4083 has the same English text but different wording in az, ru and uk.
  The resolver uses 4036 alongside help 4035.
* The same group includes Enter phone no. (4030), Contacts (4025), Call...
  (4012), Calls (4013), Call (4018) and Edit before call (4022). Enter number
  is a host alias for 4030. Contacts look-up uses the shared picker label
  4835. These resources establish the available wording. They leave the
  initial screen, choice order and softkey placement unverified.
* The test checks exact slot selection, aliases, original line breaks, missing
  resources and the blank az entries for Remove (243) and Invalid number.
  (5760). Android-specific strings such as Video apps pass through unchanged.
  The check does not launch a dialer or place calls.
