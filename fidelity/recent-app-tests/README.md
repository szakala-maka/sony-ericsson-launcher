# Recent Android apps

From the Activity menu, move left from My shortcuts to Running apps and
press the right softkey for Recent. The launcher starts with this feature
off. Only the left softkey **Turn on** enables it. Pressing the center
key on Off does nothing.

When enabled, the launcher keeps the last eight distinct Android components
successfully opened through its app bridge, newest first. Opening a component
again moves it to the front. The panel never queries Android usage history or
running tasks. Only the `recent-enabled` boolean in the Activity menu preferences
survives process exit. The list survives closing the panel and recreating the
activity in the same process.

## Keys

* Up and Down wrap through the list. The left softkey or center opens the
  highlighted app. Back returns to Running apps.
* The right softkey opens More. Choose **Remove entry** to forget the
  highlighted component. The next row takes focus, or the previous row
  if the last entry was removed.
* From More, press Down and center for **Clear list**. Confirm with Yes
  or center. No or Back keeps the list. Clearing leaves recording enabled.
* From More, press Down twice and center for **Turn off**. This forgets
  the session and returns to Off. When the list is empty, Turn off is the
  only More action. Back cancels More.

Refresh resolves current app objects by exact component ID. The same row
stays selected across label changes and moves in the history. Missing apps
show as **Unavailable** and can still be removed. A failed launch leaves
the panel open. A successful launch closes it and calls the parent.
If an entry falls out of the list, any pending action on it is canceled.

## Host verification

From the repository root on Windows with JDK 17 and Android SDK 35 installed,
set `ANDROID_HOME` to the SDK and run

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/recent-app-tests/run.ps1
```

The runner compiles the panel and Sony key constants with Java 8 compatibility
and runs a simulated catalog, preference store, bridge and SonyUi. It checks
opt-in, ordering, limits, navigation, duplicate labels, component replacement,
unavailability, success and failure callbacks, menu actions and memory resets.
With cached debug launcher classes available, it also compiles the panel and
current SonyUi against API 35. This suite does not launch Android activities
or check rendered pixels.
