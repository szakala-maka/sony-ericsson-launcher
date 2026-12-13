## Physical key setup

Press **Up, Up, Centre** from standby with the default shortcuts. You can also hold **Menu** for launcher options and select **Physical keys**.

1. Choose **Test keys**. Press or hold a button to see the Android code, scan code, assigned action, press or release state, duration and repeat count. **Back** exits. Only the most recent button is shown.
2. Select an action and choose **Change**. Press and release a spare button. Confirm with the left softkey or **Up, Centre**. The initial selection is **No**.
3. Choose **Remove** to clear one assignment. From the first row of key setup, press **Up** to find **Restore defaults**. This resets the custom keys, including previous softkey assignments. It leaves standby shortcuts and other settings alone.

You can add a button for either softkey, Call, End, Clear, Back, the Activity menu, Menu, D-pad directions, Centre, digits, star, hash and plus. The old **Map left softkey** and **Map right softkey** entries open the same editor.

### Which buttons work

- Spare buttons such as F4 through F12, letters and supported gamepad buttons can be assigned. If Android reports an unknown key with a positive scan code, you can assign that scan code. A mapping applies across keyboards. Assigning a letter replaces its normal unmodified typing action in the launcher.
- The standard navigation, softkeys, number keys and system controls stay available. F1 and F2 operate the softkeys and F3 toggles the Activity menu. Android can intercept hardware keys before an app sees them.
- External numpad digits, Multiply, Add and Enter work without requiring Num Lock. Key assignments also apply to the launcher's call, alarm, imaging, video, VideoDJ, demo and Java application activities where the action is supported.
- The tester and setup screens use the Sony theme and are specific to Android. No software keypad, global keyboard service or new permission is required.

[Watch the keypad walkthrough](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.29.0-shell-preview/docs/keys-0.29.0.gif)

### Installation and checks

Install **K770-Native-Launcher-v0.29.0.apk** on Android 8 or later. This preview uses the same debug signer as v0.28.0. Choose K770 as the Home app to use it as your launcher.

Built locally. Tested on the Android 16 emulator with synthetic button events. Call and End went to a test receiver. The dialer test entered `*102#` without submitting it. Actual Qin F22 button delivery, carrier responses and live calls remain unverified.
