# Bluetooth screens

Register `dev.k770.nativeui.bluetooth.SonyBluetoothApp` ahead of the legacy Settings controller.
Its app ID is `bluetooth`. It accepts only the following case-sensitive IDs.

| Original entry | K770 title symbol and English slot | Android data |
| --- | --- | --- |
| `MenuItem_Bt_MyDevices` | `BT_MY_DEVICES_TXT` 189, My devices | Paired devices from the adapter |
| `MenuItem_Bt_Connected` | `BT_LIST_OF_CON_DEVICES_TXT` 183, Connected devices | Devices connected to HEADSET or A2DP, merged by device identity |
| `MenuItem_Bt_Handsfree` | `BT_HANDSFREE_TXT` 166, Handsfree | Active HEADSET devices plus paired devices with cached headset or hands-free service UUIDs or headset, hands-free or car audio classes |
| `MenuItem_Bt_Visibility` | `BT_VISIBILITY_TXT` 291, Visibility | Classic discoverability on API 26–30 where available, unknown on Android 12 and later |

## Original evidence and controls

The bundled `sony/fs/tpa/preset/system/menu/menu.ml` lines 1157–1176 give the four titles and help symbols. Lines 1113–1118 also place Handsfree under Calls with Bluetooth as the menu label and Handsfree as the shortcut label. The linked `RN_SHORTCUT_LIST_BT_ICN` (61016) belongs to that shortcut and the Bluetooth parent. The menu assigns no device-row artwork to these internal actions. The native lists therefore use text rows. Original help slots 188, 182, 164 and 290 describe adding devices, checking connections, managing handsfree devices and visibility.

The bundled English LNG includes New device (99 and 195), New handsfree (196), Show phone (267), Hide phone (172), Refresh (240), No paired devices added (204) and No handsfree found (200). Titles use current-language symbol lookup. Shared controls and matching messages use exact English lookups through SonyUi. Android-specific explanations and status combinations are authored in English. List, message and More geometry and keys follow the shared shell controls. The internal K770 screens have no pixel or key-trace verification here.

- Up and Down wrap the list. Select or LSK opens Details. Up and Down scroll longer text.
- RSK or Menu opens More. Populated lists offer Details, a settings action and Refresh. Empty pages omit Details. Back or RSK dismisses a panel. Back at the root and End exit.
- New device, New handsfree and Settings explicitly open Android Bluetooth settings. Empty pages and Visibility expose the settings action directly. Select or LSK in Details opens settings for connection management. Android chooses its own page and handles pairing, connection changes and visibility. The launcher passes no device identifiers and reports a missing settings handler.
- Resume and Refresh take new snapshots. State saves a validated entry, page and numeric cursors only. Restored selection follows position after refresh. Names, device objects and addresses are never persisted or logged.

## Scope and limits

The adapter path checks the existing legacy Bluetooth permission through API 30 and Nearby devices (BLUETOOTH_CONNECT) from API 31. It never prompts, scans, changes the radio or fetches remote services. Android 12 and later require BLUETOOTH_SCAN to read scan mode. No such permission is added. A visible/hidden reading refers only to the classic scan mode at the time of the read.

A profile can remain connected during silence and between calls. Other profiles including LE Audio, HID and PAN are outside this list. The hands-free classification is a best effort from cached metadata. Audio-only speakers may support A2DP without qualifying as hands-free. Missing profiles or a three-second proxy timeout permit partial results, with an incomplete-status warning in Details or a connection-specific empty message. An empty paired list reflects the adapter's public response. A disabled radio and missing access have distinct states.

Each proxy is closed after its snapshot. Pause, replacement, timeout and destruction detach the listener and remove the timeout. Android offers no cancellation handle for a requested proxy before delivery. A late proxy is closed without reading it or updating the screen.

## Verification

Run from the repository root with JDK 17 and the Android SDK in ANDROID_HOME or ANDROID_SDK_ROOT.

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/bluetooth-native-tests/verify_bluetooth.py --api35
```

The host test compiles the production controller and Android backend against temporary doubles, checks labels against the packed English LNG and linked MAIN text table, and simulates device filtering, callbacks, failures, navigation, restore, settings and cancellation. The optional API 35 pass compiles production sources with the real shared Java source path and android.jar in a separate directory. Neither check exercises physical Bluetooth hardware or renders pixels.

For device fixtures inject `new SonyBluetoothApp(ui, backend)`. Implement public `BluetoothBackend.start(Listener)`, `stop()` and `boolean openSettings()`. A fake may synchronously call `listener.onState(State.ON, rows)`. Device constructor arguments are name, paired, handsfreeCapable, headsetConnected and a2dpConnected. Visibility defaults to unknown and can be overridden. Call `resume()` after `open()` or `restore()` as the launcher does.
