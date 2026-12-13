# Native firmware sounds

## Host integration

Register one `dev.k770.nativeui.sounds.SonySoundsApp(sonyUi)` before `SonySettingsApp` and retain that instance. Its app ID is `sounds`. Call `sounds.onKeyEvent(event)` once in the launcher after startup key queuing, before Back and Menu handling. Call `sounds.onHostPause()` from the host's pause path even when another app is active. The usual `SonyApp` lifecycle handles app switches and destruction.

| Original firmware leaf | Choices |
| --- | --- |
| `Settings_KeySound_Id` | Off by default, message click, discreet, camera focus or notification. A star marks the saved launcher choice. |
| `Settings_Sounds_SetRingSignal_Id` | Sony Ericsson MIDI first, followed by music, startup, opening tones and remaining sounds. |
| `Settings_Sounds_SetMessageAlert_Id` | Messages opens the shared alert picker. More > Phone-wide tones opens the previous system default picker with six original alerts, notification, discreet and remaining sounds. |

The list uses the original menu title symbols. The picker layout, ordering and readable file labels are native adaptations. Key feedback uses short original clips. The extraction does not establish a dedicated keypad sample or the original key-to-sample mapping. Startup, camera, battery and other event sounds can be previewed without automatically playing on those events. `Msg_Sett_MessageAlert` stays with Messages.

## Using the phone-wide picker

Up and Down move the cursor and cancel a preview. The right softkey plays or stops one preview. Back closes the list. Centre or Select saves a key choice immediately, or asks before copying and setting an Android default. Move up from the first sound to **Android settings** for the previous Android catalog, Silent option or system key-effects control. The link reopens the same leaf with a private bypass flag.

The launcher remembers the last successfully applied file for each default and restores the cursor. Other apps can change the Android default later. Android notification channels and per-contact or per-SIM settings may override it. The Android settings link provides current system readback. A default is changed only after Yes. If Android asks for Modify system settings or legacy storage access, return and press Yes again. Previewing requires neither grant.

The worker writes original bytes under Ringtones/K770 or Notifications/K770, checks SHA-256, publishes via MediaStore and compares the Android default URI with the submitted URI. Android 8 and 9 use the existing legacy storage permission. Later versions use pending media entries. A verified URI is reused by content hash and destination while launcher preferences survive. Published copies are public and remain after switching defaults or uninstalling. A device can accept a media copy but reject it as a default. In that case the copy is retained for retries.

Key feedback is limited to focused launcher key-down events, skipping repeats, system volume and power keys. A single-stream SoundPool handles keys. Preview uses asynchronous MediaPlayer playback, transient audio focus and the matching system, notification or ring stream. Silent, vibrate, muted streams and any active Do Not Disturb filter suppress playback. Preview checks again during playback and releases on focus loss, pause, completion, stop or error. There is no automatic replay on resume. Codec support, including MIDI synthesis and 3GP playback, depends on Android.

## Provenance and host checks

From the repository root, run

```powershell
python android-launcher/fidelity/sounds-native-tests/firmware_sounds.py --decode
python android-launcher/fidelity/sounds-native-tests/run_host.py
```

The first command compares the 55 packaged sources (910,278 bytes) against both file records in the extracted-v3 inventory and checks the exact packaged manifest. The source set consists of 49 3GP and two AMR system files, one startup MP3, two MIDI files and one M4A directly under user/music. Nested user/music folders are excluded. Both original names are kept for the identical notification/request and lowbattery/emptybattery pairs. Use `--pack` to populate missing files from the verified extraction. Differing files are never overwritten.

FFmpeg decoded all 53 non-MIDI assets. Some original containers produced overlapping timestamp warnings during raw checks. The decode check derives timestamps from the sample count only for the null output. Packaged audio is unchanged. The Java host check compiled the sound module with JDK 17, Java 8 release, API 35 and existing launcher classes. It parsed both MIDI sequences and passed the catalog, route, label and key filter checks. Use `--classes` or `--android-jar` for alternative compile dependency locations.

Device playback, key latency, silent and focus transitions, Android permission flows, provider behavior and default URI readback remain unverified. Device checks should include rapid Play/Stop, switching apps during preparation, changing ringer mode during playback, pressing and holding mapped keys, denying permissions and applying the same tone twice.
