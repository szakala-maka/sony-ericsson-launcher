## Voice messages

Open **Messaging > Write new > Voice message**. For a number already entered on standby, choose **More** and start a voice message for that number.

1. Choose **Allow** if Android asks for microphone access, then press **Record**. Granting access never starts recording.
2. Press **Stop** to review. Press Centre to play or stop the take. **Record new** starts a retake. Back during recording cancels the current take.
3. Choose **Send** to save a private draft and open addressing. Choose **Contacts look-up** or **Enter phone no.** A number from standby opens directly in the editor.
4. Check the number and press **OK**. Only the **Send** softkey on the final review submits the MMS.

To keep the recording for later, press **Down** on review and choose **Save message**. To discard it, press Back and confirm **Yes**. An interrupted recording is cancelled. A reviewed take stays in memory until you save or use it and can be lost when Android recreates the launcher.

## Picture messages

On a slide, select the sound tool or **More > Add sound**. Choose **From recorder** to record and review, then **Use** to attach. **From file** opens the Android document picker. For existing audio, the menu also offers **Play** and **Remove**. A replacement keeps the picture, text and other slides. If the draft changed while you were recording, you can save the take and original slides as a separate draft.

In either number editor, the **Contacts** softkey opens the same read-only contact list. Use the keypad to filter by name digits or phone number. Pick a contact, then the desired number when several are available. Back returns to the editor. Manual number entry works without contacts permission.

[View the Android walkthrough with generated audio and sample contacts](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.32.0-shell-preview/docs/voice-0.32.0.gif)

## Limits and installation

Recordings use mono AMR-NB and are limited to one minute or the available message space. An active call or another audio session can prevent recording. Sending requires the default SMS role, messaging permission, a configured SIM and carrier MMS support. Carrier charges may apply.

Install **K770-Native-Launcher-v0.32.0.apk** on Android 8 or later. This preview was built locally with the same debug signer as v0.31.0.

Android 16 passed 263 voice message checks with an injected recorder and sample contacts. MediaCodec encoded and decoded two seconds of generated audio. The tests compared 47,270 opaque pixels from eight recorder graphics against the original Sony bank at RGB565 precision. The reel graphics and timing come from the original Sony resources. Placement, level meter and extra review actions are launcher adaptations. Live microphone quality, speaker playback, carrier delivery and physical Qin keys remain unverified.
