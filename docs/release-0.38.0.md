# Android app shortcuts

Press **Right** from standby with the default shortcuts, or choose **Organizer > Applications > Android apps**. Type digits to narrow the list. In list or grid view, highlight an app.

| Physical control | Result |
| --- | --- |
| Tap Centre | Open the highlighted app normally. |
| Hold Centre for about two thirds of a second | Show the app's shortcuts. **More > App shortcuts** also works. |
| Up or Down | Move between shortcuts or scroll through the review. |
| Centre or Right on a shortcut | Review its name, app and package before opening it. |
| Centre or Open on the review | Ask Android to run the selected shortcut. |
| Back | Cancel the review or leave the list. |

An app might offer shortcuts to start a new note, open a conversation or go to a particular screen. The app decides what happens when you choose **Open**. Some shortcuts can perform an action immediately.

![Keypad walkthrough using the Zinnia test app](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.38.0-shell-preview/docs/app-shortcuts-0.38.0.gif)

## Home access and privacy

Android normally lets the current Home app read shortcuts. If needed, **Settings** opens Android's Home chooser. Selecting K770 there changes which app handles Home. You can change back from Android settings. Ordinary app launches work without that choice.

The launcher shows up to 16 distinct enabled shortcuts for the highlighted launcher entry in the current Android user. The list includes published static and dynamic shortcuts and shortcuts Android reports as pinned to this launcher. K770 does not pin or unpin them. An app with several icons can offer different actions for each icon. Some apps offer none.

On return from a shortcut, Back normally brings you to the same search and highlighted app. Android task behavior depends on the target app. The launcher checks the shortcut again before opening it. It keeps shortcut names and IDs out of saved state. If you have enabled Recent apps, that list records only the parent app. Personal shortcut labels can appear on screen.

## Verification

On Android 9 with K770 set as Home, the instrumentation runner opened **My notes**. A separate D-pad run opened **New note**. Back restored the original search in both runs. Android 16 with the system launcher as Home showed the access explanation. Dynamic and pinned shortcuts were tested with simulated data.

The walkthrough uses the Android test package. Its two sample actions open separate screens with no network or data changes. The test app is absent from the launcher APK. Real work profiles, vendor restrictions and physical Qin keys have not been tested.

Install **K770-Native-Launcher-v0.38.0.apk** on Android 8 or later. This locally built preview uses the same debug signer as v0.37.0.
