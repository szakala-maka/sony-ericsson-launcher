## Voice control

Open **Settings > General > Voice control**. The first, second, fourth and fifth entries now work inside the launcher. **Play caller name** remains available separately.

### Voice dialling

1. Choose **Contacts** or **Enter number**. You can also edit a saved contact, switch to its third tab and select **Voice command** for the number.
2. Select **Record**. If prompted, grant microphone access, then press **Record** again. Speak a short, distinctive name and press **Stop** or wait four seconds. Repeat when asked and save the match.
3. Choose **Start** and press **Record** to say a saved name. Check the matched number. **Open** puts it in the dialer. Only **Call** places the call.
4. **Edit names** lets you test, replace or delete commands. **Volume +** enables a standby shortcut. Hold Volume Up for about one second and release to open the recording prompt. Short taps still control Android volume.

### Voice answer and Magic word

Record different commands for **Answer** and **Busy**, then choose **Activate**. With the launcher as the default phone app and a headset on the active call audio route, press **Clear** on an unlocked incoming call. Press **Record**, say a command and check the result. The left softkey confirms. Centre defaults to No. You can also press Up and Centre to confirm. Call waiting is excluded. Device audio policy can prevent recording during ringing.

**Magic word** adds a second step to voice dialling. Record your phrase, activate it, then use **Start**. After you press **Record**, the phone listens for the phrase. A match starts a second short recording for the name. Each recording lasts at most four seconds. There is no background listening.

### Privacy and limits

Up to 29 saved number commands, two answer commands and one magic word stay in private app storage. The launcher retains sound features and number copies. It discards the recording. Editing a contact does not change the stored number. **Delete all** removes all voice commands and resets the Volume Up shortcut. **Android voice** opens the separate system voice service option, which may use the network.

Install **K770-Native-Launcher-v0.36.0.apk** on Android 8 or later and choose it as the Home app. This local preview build uses the same debug signer as v0.35.0.

[Watch the keypad walkthrough with synthetic input](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.36.0-shell-preview/docs/voice-control-0.36.0.gif)

The Android 16 emulator passed 272 voice-control checks with generated speech-like sounds, a simulated microphone and simulated calls. Prompt layouts and some English instructions are Android adaptations. Recognition can fail or select a similar-sounding command. Verify the number or call action every time. Real voices, OEM volume keys, microphone access and headset routing on Qin phones still need hardware checks.
