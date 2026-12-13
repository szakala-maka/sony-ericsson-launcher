## Camera and video

Open **Camera** from the main menu. On first use, select **Allow** to let Android enable the viewfinder. Press **Centre** or the camera key when you are ready to take a picture. Granting access never triggers the shutter.

| Control | Action |
| --- | --- |
| Up or Down | Switch between photos and video |
| Centre, left softkey or camera key | Take a photo, start recording or stop recording |
| Left or Right | Adjust brightness |
| Volume or 7 and 9 | Zoom out or in |
| Right softkey | Open Settings, or cancel a countdown |
| 1 | Picture or video size |
| 2, 3, 4, 5 | Timer, effects, focus, switch camera |
| Star or # | Cycle still flash or toggle grid |
| 0 | Show quick keys |

**Settings** also offers picture quality, white balance and a shortcut to the Android gallery. Options depend on the current lens. The launcher remembers picture size, JPEG quality and grid. The still size labels indicate target limits. The finder shows the actual dimensions selected from available streams.

**Video starts silent.** To record sound, choose **Settings > Turn on mic.** If Android asks for permission, grant it and select the option again. Check the microphone indicator before pressing Record. Leaving the camera or reviewing a saved clip turns the microphone off.

Stop a recording before switching apps. Back during recording stops and saves. Leaving the camera while recording discards the unfinished clip. Each recording is limited to five minutes or 192 MiB. H.264 requires a compatible camera and encoder combination. If a size fails, retry with a smaller one. Auto chooses a supported stream up to 1280 by 720.

## Review and picture messages

On Android 10 and newer, photos go to **Pictures/Sony Ericsson** and videos to **Movies/Sony Ericsson**. Android 8 and 9 may ask for storage access. After saving, choose **PhotoDJ** to edit a photo or **Play** to watch a clip. **More** offers sharing through Android and another shot.

In **Messaging > Write new > Picture message**, select the camera tool on the desired slide. This opens a photo-only finder with VGA selected. Choose **Use** to attach the saved picture. Back cancels the attachment. The photo stays in Pictures either way. Review the message and recipient separately before sending.

[View the camera walkthrough with a generated scene](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.31.0-shell-preview/docs/camera-0.31.0.gif)

## Installation and verification

Install **K770-Native-Launcher-v0.31.0.apk** on Android 8 or later. This local build uses the same debug signer as v0.30.0. Choose K770 as your Android Home app to use it as your launcher.

Android 16 emulator tests used simulated camera controls, a private JPEG fixture and a real silent H.264 encode and decode of generated frames. The original K770 icon bank and language packs supply artwork and labels. Portrait layout and several shortcuts are adaptations. Physical Qin F22 controls, real camera streams, microphone input and saving to shared storage remain unverified.
