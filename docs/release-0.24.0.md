# K770 Native Launcher v0.24.0 preview

## Android shortcuts

![Add the same app to Applications and Games](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.24.0-shell-preview/docs/app-shortcuts-0.24.0.png)

Open **Android apps**, highlight an app and press **More**. Choose **Add to Applications** or **Add to Games**. An app can appear in both. Shortcuts appear below the original entries and launch the selected Android activity.

Choose **More > Remove shortcut** inside either Sony menu to remove just that shortcut. The original app stays installed. Missing apps keep a removable entry in case you reinstall them.

## Phone and USSD

![Simulated K770 voice calls and USSD on Android](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.24.0-shell-preview/docs/in-call-0.24.0.gif)

- **Answer** or the Call key takes an incoming call. **Busy** rejects it. Press **#** or a volume key to silence the ringer. Press the same volume key twice quickly to reject.
- During a call, the left softkey is **End call**. The right softkey opens **More** for speakerphone, microphone and available call controls. Hold **C** to toggle mute. Number keys send tones during an answered call.
- Type a carrier code such as `*102#` on standby, press **Call**, choose the SIM if prompted, review the code and press **Send**. Only use codes you recognize. Some can change services or incur charges. If you grant phone access for the first time, re-enter the code. Closing the waiting screen cannot cancel a sent request.
- Android handles one request and one reply. Numeric codes including `*123*4#` are supported. Interactive sessions and device-specific dialer commands are outside this implementation.

## Picture messages

![K770 picture templates, preview and editor](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.24.0-shell-preview/docs/picture-messages-0.24.0.gif)

**Messaging > Templates** includes Good morning and Good night. Choose **More > Preview** to play the slides or **Edit template** to make a private copy. **Use** creates a fresh draft without a recipient. **More > Save as template** copies a composition without its address. In the editor, press Down to reach the toolbar and Left or Right to choose a tool. Save template edits before restarting the launcher.

## Compatibility and checks

This debug-signed APK updates the preceding preview. Android requires default phone approval for the call interface. USSD uses phone permissions and an active SIM. Availability depends on Android, the carrier and the handset.

Tested on an Android 16 emulator with simulated calls, SIMs, replies and messages. The test app launched from Games and returned to the same shortcut. The animations use the original frame tables. Placement and playback timing are estimates. No live call, carrier request or message was sent. The physical Qin keypad and audible playback remain unverified.
