# Remote control labels

Run `python android-launcher/fidelity/remote-label-tests/check.py` from the checkout
with JDK 17 and Android SDK platform 35 under `ANDROID_HOME` or `ANDROID_SDK_ROOT`.
The script compiles the production resolver for Java 8 against the actual Android
sources, then runs the host test with a small UI stand-in and the production
`OriginalLanguage` decoder. Temporary classes stay inside this directory.

The host test reads the bundled en, ar, az, ru, tr and uk packs. It checks slot
selection, original line breaks, single-line input aliases, the six blank az
entries in this set, and unchanged fallback for missing or unreadable strings.

## Source evidence

* The original `tpa/preset/system/menu/menu.ml` places `MenuItem_Bt_HID` under
  Entertainment between MidiComposer and SoundRecorder. The linked menu symbols
  resolve to title 3513, help 3512 and icon 60489. Bluetooth title 241 has the
  same text as 3513 in all six packs.
* Each original `tpa/system/loconn/remote/archive/*.hid` contains a KCF key map
  and a 240 × 320 PNG guide. Desktop, MediaPlayer and Presenter are archive
  names. The isolated word Desktop at slot 8365 belongs to a device-type list.
  The resolver preserves the profile names and the display spelling Media player.
* Slots 226 and 259 describe device selection, 288 asks to start remote control,
  and 127 describes connecting. These strings and guides do not establish the
  order of prompts or the softkeys on a running handset. The host test makes
  no Bluetooth connection and does not simulate a device.
