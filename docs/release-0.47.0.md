# Radio app and saved stations

**Entertainment > Radio** now opens a Sony panel where you can save frequencies and launch an installed Android radio app. No new permissions are required.

1. Press **Choose** and type the app name with the keypad. Apps with Radio or FM in their name or package appear first.
2. Check the app and package, then press **Save**. Press **Open** when you want to listen.
3. Press **Down** on the Sony panel to open **Channels**. Pick an empty position, enter **1017** or **101*7** for 101.7 MHz, then press **OK**. You can add a name or leave it blank.
4. Use **Left** and **Right** to browse saved stations. Keys **1?9** and **0** recall positions 1?10. All 20 positions are available in **Channels**.

Use **More > Choose app** to switch apps. **Remove app** clears the shortcut and keeps your channels.

![Radio walkthrough using a test app](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.47.0-shell-preview/docs/radio-0.47.0.gif)

## What happens when you press Open

The Android app handles reception, tuning, headset requirements and sound. Enter the saved frequency in that app yourself. The launcher keeps station names and frequencies locally and sends no tuning commands. You can keep station notes even if your phone lacks an FM receiver.

The panel, pointer and digits come from the original K770 artwork. The layout and key assignments are reconstructed. The printed scale starts at 87.5 MHz, so lower frequencies display without a pointer. Some Android-specific prompts remain in English.

The walkthrough uses a test app on an Android 16 emulator. A Qin F22 tuner, physical keypad and headset remain untested.
