# Native Phone status

Register `dev.k770.nativeui.status.SonyStatusApp(sonyUi)` before `SonySettingsApp`.
Its app ID is `status`. It accepts only `Settings_Status_Id`, except for the explicit
`statusControls=true` handoff to the existing settings controller. Keep that controller's
status entry and the separate `Settings_Battery_Id` route.

## Original evidence

The source menu in `sony/fs/tpa/preset/system/menu/menu.ml` identifies an internal
entry under Settings → General. The MAIN text table resolves `MENU_PHONE_STATUS_TXT`
to slot 3693. The captured General tab and status screen are
`artifacts/native-offline-settings/third/047-general-bottom.png` and
`artifacts/native-offline-settings/third/048-phone-status.png`.
The corresponding 048 PPM is the measurement source. Neither image ships as UI.

| English text | Original language slot |
| --- | ---: |
| Phone status | 3693 |
| Profile: | 6995 |
| Model: | 7003 |
| Phone memory: | 6998 |
| free | 7001 |
| Battery: | 6993 |

The original screen shows Normal, K770i, 15 MB free and 72% battery. Those values
are a host test fixture. The app reads the selected language pack and uses the
shell's original navigation art, regular Sony font, title, softkey and status bars.
The five captured dark text bands begin at y=75, 99, 123, 147 and 171. Text starts
at x=9 with 22 px nominal size, first baseline 90 and 24 px pitch. The panel's
one-pixel frame spans x=6…230 and y=69…283. A shadow extends right and below.

Compositing an 80% opaque #f6f6f6 fill over the bundled 6024.1 theme's
`navigation.png` approximates the captured translucent interior. The mean absolute
channel error against 048 was 2.14 on a 0–255 scale for x=7…229 and y=190…282,
excluding text. The frame and shadow use black at approximately 70% and 40%
opacity. This compares calculated colors with the original capture. Android
font rasterization and device screenshots have not been compared here.

## Android data and keys

The shell samples on resume and explicit Refresh. The Profile row reflects the
current Android ringer mode. It cannot identify a named Sony profile from the mode
alone. Model uses `Build.MODEL`. Phone memory is available space on the Android
data volume in whole decimal MB. The battery percentage uses the sticky battery
broadcast with a valid level and scale. Details shows the default network transport
with VPN taking priority, Android release/API, ringer mode and a storage explanation.
A missing default network reads Offline. Unavailable services and invalid battery
samples display Not available. No permission prompts, identifiers, network requests
or changes to settings are needed. Saved state holds only navigation fields.

The original capture has OK alone. More is an Android extension, drawn with the
shared Sony More panel. Android explanations and some values remain in English.

| Keys from the summary | Expected result |
| --- | --- |
| LSK, centre or Back individually | Close Phone status |
| RSK → centre | Open Details. OK or Back returns to the summary |
| RSK → Down → centre | Open the existing settings controller with system information, battery, connectivity, rotation, timeout and access controls |
| RSK → Up → centre | Refresh the current values |
| RSK → Back | Cancel More |
| Up / Down on overflowing text | Scroll within bounds |

## Verification

Run from the repository root with Java 17 and the project Python environment.

```powershell
.\.venv\Scripts\python.exe android-launcher/fidelity/status-native-tests/verify_status.py --api35
```

The host suite passed 74 checks with the real menu parser, symbol and language
decoders, status controller and Android reader over test doubles. Checks cover
six language packs, panel geometry, the captured values, navigation, restore,
the settings handoff, overflow, sensor availability and battery bounds.
The API 35 compile passed with Java 8 source/target, current shared UI, language
and artwork sources, and the remaining cached native-shell debug classes.
Omit `--api35` to run host checks without a previous debug build. Outputs stay
under `artifacts/android-launcher/status-study`. No Gradle or device run is
part of this check.
