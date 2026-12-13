## Bluetooth Remote control

Open **Entertainment > Remote control**. Highlight a profile and press **Help**, then **Try** to practise offline. Use the D-pad to move the pointer. Centre and the left softkey click the left mouse button. The right softkey clicks the right button. Back returns to the guide.

| Profile | Examples |
| --- | --- |
| Desktop | **2, 4, 6, 8** send the arrow keys. **5** sends Enter. **3** switches windows. |
| Media player | **2** plays, **5** stops, **4** and **6** skip tracks. The volume buttons send the original player shortcuts. |
| Presenter | **2** starts a slide show. **5** ends it. Volume up advances and volume down goes back. |

The three profiles reproduce 29 Sony shortcuts. The computer interprets them in the focused application. Media player uses the original Windows shortcuts, so other players may respond differently.

## Connect a computer

1. Pair the computer in Android Bluetooth settings. **New device** opens those settings.
2. Select a remote profile. On Android 12 or later, grant Nearby devices access if requested, then select the profile again.
3. Select the paired computer. Check the name, Bluetooth address and profile before approving. Press **Left**, then **Centre**, or use the **Yes** softkey. Centre alone defaults to No.
4. Wait for **Connected** before pressing keys. **Back** disconnects. Leaving the launcher, losing focus or opening the Activity menu also closes the session. Reconnect manually when ready.

[Watch the Android walkthrough with a simulated computer](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.34.0-shell-preview/docs/remote-0.34.0.gif)

## Installation and limits

Install **K770-Native-Launcher-v0.34.0.apk** on Android 8 or later. This preview was built locally with the same debug signer as v0.33.0.

Live control requires Android 9 or later, Bluetooth HID Device support on the phone and a compatible computer. Some phones omit this Bluetooth profile. The offline guide and practice mode remain available. The Android 16 emulator passed 516 remote checks using a simulated computer. All 48,672 sampled opaque command pixels matched at RGB565 precision. Physical pairing, desktop application behavior and Qin F22 key delivery still need hardware verification.
