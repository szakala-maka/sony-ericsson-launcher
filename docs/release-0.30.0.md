## Android app alerts

Use **F3** to open the Activity menu, or hold **Menu** and select **Activity menu**. From My shortcuts, press **Left twice** for New events. The right softkey **Android** opens alert settings. The same choices are under **Settings > General > New events > Android**.

1. Turn on **App alerts**. Select **Choose apps** and use Centre to mark packages. Left and Right move by five. You can also highlight an app in **Android apps** and choose **More > App alerts** to jump to its package.
2. Select **Access** and read the explanation. If you want to proceed, choose **Open settings** and allow **K770 app alerts** in Android. Return to the launcher to check the connection. Some phones restrict notification access for sideloaded apps.
3. Leave **Pop-up** off for quiet counts, or turn it on for a prompt when a new alert arrives on unlocked, focused standby. This switch is separate from the original missed call and SMS alert style.

Each row represents one package. Select opens its first listed launcher activity. List and grid badges show the number of eligible active notifications, capped visually at 9+. They may differ from the app's own unread count. Opening the app leaves notification handling to that app.

### Privacy and limits

App alerts start off and no packages are selected. **Android notification access is a broad system grant.** The listener filters by user, package and notification metadata. It ignores ongoing, non-clearable, secret and group summary entries. It never opens notification actions, reads message text or dismisses notifications. Counts and notification keys are kept in memory while the launcher is active. The selected package names and switches are local preferences.

Turn off **App alerts** to clear counts. Revoke system access separately under **Access > Open settings**. SMS and missed call counts use existing Android provider permissions independently. Selecting the Android messaging or dialer app may show a second summary for the same event.

## Recent apps

From My shortcuts press **Left** for Running apps and the right softkey **Recent**. Press **Turn on** to start a local list. Centre reopens an app. **More** offers removal, clearing and turning the feature off. K770 keeps up to eight distinct Android launcher components opened through this shell, in process memory. Turning the feature off or ending the process clears the list. This feature needs no Android usage access.

[View the emulator walkthrough](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.30.0-shell-preview/docs/events-0.30.0.gif)

## Installation and verification

Install **K770-Native-Launcher-v0.30.0.apk** on Android 8 or later. This preview uses the same debug signer as v0.29.0. Choose K770 as the Home app to use it as your launcher.

Built locally. Android 16 tests use synthetic counts and a dedicated launch fixture. Notification access was left off. Live listener delivery and behavior on a physical Qin F22 remain unverified. The status strip uses original K770 artwork. The stacked windows for Android alerts and the two new softkey actions are launcher adaptations.
