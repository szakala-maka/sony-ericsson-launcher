# Alarm audio on Android

From the repository root, run `powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/alarm-tone-tests/Test-AlarmTone.ps1`. The host checks use a JDK and Android API 35. They verify the exact bytes, channel IDs, resource names and mode choices. They do not play sounds.

The original Sounds folder contains MusicDJ demo, Sony Ericsson and Wonderful alarm. The Ringtones and VideoDJ folders add seven firmware clips. Reminder and Timer are extra system sounds offered in Ringtones. The Default entry keeps the Android alarm channel. Five files were already packaged under `assets/sony/sounds`. The new raw resources provide stable, named Android notification sound URIs. The table covers the seven files added from the extracted filesystem, matched to inventory.json.

| Original under tpa/user/music | SHA-256 |
| --- | --- |
| ringtones/Climb message.m4a | `5dc4283cd59ea0c276a5305225368ff1be6fc70899c26f617af471cf7c477a56` |
| ringtones/Drops message.m4a | `c83f5cea35934bd1b14cad85157fa3920a74935dc34bc5156f26e268ca328e15` |
| videodj/Bless you.amr | `08d8fb7f0a3f6604f28260760b47cb34f9a3b1aa607d8a0170ef9334f854335a` |
| videodj/Goal.amr | `dfecb2270566f9403718408d077a52d6808954b890456e212c69f36d7bfe6692` |
| videodj/Hey beautiful.amr | `790ea55ed51454ea2d1b00277285c72a6a807b2c9516e9f5b123a71944224d17` |
| videodj/Jackpot.amr | `69642dc23c772caaea1b104dc61c18ff47e00f12cb4554e08b54857bd0c17c41` |
| videodj/Stop.amr | `66e9bcdf4022d05e94cdcf651c38c6d76aa3e9db2361289c4dd7108d49e8328a` |

Channels are created lazily for individual clips, vibration, silent delivery and Android default. Disabling the original alarm channel is honored for all variants. The phone's ringer mode only changes the selected channel when the alarm has No alarm sound in silent mode. Android controls notification delivery and user overrides. Play uses the existing preview path with audio focus and silent-mode checks. It stops on navigation or pause.

The Android instrumentation opens each named resource and prepares MediaPlayer without starting playback. This covers the actual APK resource names and decoders. Lint cannot infer these dynamic references. This preview uses no resource shrinking. Test real signal delivery, volume, reboot behavior and Do Not Disturb separately on a handset.
