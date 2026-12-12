# K770 native launcher v0.12.0 preview

![Menu movement sampled from the Android launcher](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.12.0-shell-preview/docs/motion-0.12.0.gif)

## Try the restored motion

- Open **Menu**. The icons spread into position. Move with the D-pad and the corner frame follows. Pause on an icon to see the repeating pulse.
- Open **Settings**. The labels arrive in sequence, followed by the inactive tab icons. Switch tabs with Left or Right to slide the new list into view.
- Open **Messaging > Write new**. Watch the divider below Email appear and settle. Press Down to move the highlight while the icons stay still.

The launcher follows Android's animation setting. The existing Aperture Flash desktop keeps its own animation.

## Keypad improvements

- In **Settings > Calls > Speed dial**, choose a slot and a contact. From standby, press the digit and then **Call** to review the saved number. Press **Call** again to dial. Replace the saved number if the contact changes.
- In **File manager**, type to find a filename in the current folder. Back clears the filter. **More > Sort by** offers name, date, file type and size.

## Verification and limits

The timing comes from consecutive LCD captures of the original firmware in an emulator. The selected frame contracted from 91 to 61 pixels in both the reference and Android samples. The Android frame was one pixel taller at the narrowest sampled point. Curves and reverse transitions are approximate. The preview above uses sampled launcher frames with shortened pauses.

This is a debug-signed Android preview. API 36 checks used an isolated picture folder and a synthetic speed dial entry. No call was placed. Physical Qin timing, live contact permissions and third-party theme behavior still need testing.
