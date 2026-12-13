# Android alert settings

From **Settings > General > New events**, the right softkey **Android** opens
the setup. The original **Activity menu** and **Pop-up** radio buttons still
control the original events. The direct entry `AndroidAlerts` opens the same
setup without the radio screen. Both routes use the Sony app ID `events`.

Up and Down wrap. Select or the left softkey activates one row. Back or the
right softkey returns one level. Back from the direct entry exits to the host.
These sequences start from the first row of setup.

| Keys | Result |
| --- | --- |
| Select | Toggle **App alerts**. Default off. |
| Down, Select | Open **Choose apps**. Select marks or unmarks only the highlighted package. Left and Right move by five rows. |
| Down twice, Select | Read **Access**, including the Android grant and listener connection status. Up and Down scroll. |
| Down twice, Select, Select | **Open settings** launches Android's notification listener settings. The user can allow or revoke **K770 app alerts** there. |
| Up, Select | Toggle **Pop-up** for Android app alerts on standby. Default off. |

Android grants broad notification access. This integration uses app identity
and counts. Opening the panel or granting access does not select apps or
enable alerts. Turn on **App alerts**, mark individual apps and grant access
to receive their counts. Turning off app alerts leaves Android access and
the saved package choices unchanged.

The launcher writes `app-alerts`, `alert-packages` and `alert-interrupt` in
`sony-activity-v1`. The service observes changes to the first two while
subscribed. The picker uses the first launcher label per package and shows
the package under the list. A catalog refresh follows the focused package
when available. Missing packages retain their preference until unmarked.
Saved UI state carries the route, page, row and focused package. Restoring
a page never opens system settings.

## Host verification

With JDK 17 and Android API 35 under `ANDROID_HOME`, run from the project root.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/alert-settings-tests/run.ps1
```

The runner compiles the production settings code as Java 8 with warnings
treated as errors. Host doubles exercise the keys, theme drawing requests,
preference changes, duplicate packages, catalog changes, restoration, access
states and unavailable settings. With cached debug launcher classes, a second
compile checks the real service and launcher UI against API 35. The host
suite does not render pixels, grant Android access or deliver notifications.
