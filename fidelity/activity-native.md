# Activity menu

Use F3, or hold Menu for at least 650 ms and choose Activity menu. Choose Physical keys in launcher options to assign an additional Activity menu button. A standby direction can also be assigned in Settings > General > Shortcuts > More. A single Back closes one level. The right softkey remains separate.

Left and Right cycle New events, Running apps, My shortcuts and Internet. The panel opens on My shortcuts. Go Up from Bluetooth for New shortcut. Select opens the Sony picker, where the right softkey assigns the highlighted target. The right softkey on New shortcut opens the installed Android app picker. More on an existing row offers Delete and Move. Deletion affects only that shortcut. If Main menu has been removed, Clear in the Sony desktop picker adds it back. The local list holds up to 32 targets. A missing app or unfinished Sony feature can still be removed.

Running apps returns to the current Sony module or music playback. Its Recent softkey offers an optional in-memory list of the last eight Android components opened from the launcher. Android task enumeration is never used. Internet offers Enter address, Search Internet and Bookmarks. Search submits to Google over HTTPS only after explicit confirmation. Restoring a page presents its address for confirmation. Service availability and the original TrackID service are outside these tests.

Settings > General > New events saves Activity menu or Pop-up. While the launcher is resumed, it reads unread SMS and new missed call totals only where access already exists. The first successful sample is a baseline. Arrival detection compares the newest provider row IDs, so ID reuse and provider delays can affect results. A foreground standby alert requires window focus. The observer never marks anything read, requests permissions or persists message text. The Android softkey opens separate, optional app alerts.

AppAlertService requires both Android notification access and a local switch with an explicit package list. Immutable counts reach the UI only while the launcher is resumed. Badges are per package, including aliases. The New events tab opens the first launcher component in catalog order. Full details are in [the alert guide](../docs/release-0.30.0.md). A notification update cannot redirect the selected event to a different package. The launcher keyguard suppresses foreground prompts.

Status icons use [the MAIN placement table](event-status-tests/README.md). The app alert binding for 60974 and extra right softkeys are Android adaptations. The populated list uses 60836 and 58866 from the existing message and call lists. Count alignment and scrolling are inferred.

Run dev.k770.nativeui.activity.AppEventsDeviceTest on a disposable Android 16 AVD without notification access. It checks the service declaration, alert and recent settings, synthetic counts, keyguard, app catalog, notification removal while focused, and opening and returning from the isolated Zinnia fixture. Live listener binding requires separate verification.

## Original comparison

The original settings-final-01 steps 041 through 050 show the four tabs, More and Move. The activity-shortcut-01 sequence shows the lower rows, Alarms insertion and removal. The settings/third frames 043 through 045 show the New events selector. The Activity panel uses compact VanillaGlow Home_screen artwork at (13,40).
Aperture, Clarity and Grid line supply a 240 by 266 image with built-in
margins. Drawing it centred at (0,26) within the content clip from y28
to y289 preserves the body, which spans x14 through x227. Their tab
graphics use 69 by 39 and 48 by 33 pixels and the small highlight is
197 by 33. The backdrop uses the theme popup tint between the bars.
DisplayDeviceTest checks five opaque body pixels in each of these themes.
Full-plane placement follows the artwork and the shared content bounds.
The retained original captures show the compact version only.
Comparing the previous and corrected Android frames on each tab, all
pixels within the fully opaque VanillaGlow background mask were unchanged.
The backdrop tint is approximate. See [the three full-plane themes before
and after](../docs/activity-0.25.0.png).

Selected tab records 61049, 61061, 61054 and 61044 begin at x14, 52, 100 and 138, y46. Unselected records 61046, 61058, 61051 and 61041 begin at x15 + 48 per tab. Selection is drawn last. Shortcut icons begin at (18,122) and advance 31 pixels per row.

The API 36 comparison uses the opaque source mask for each original icon and compares the composed LCD with its retained firmware frame. The first five My shortcuts icons matched all 1,351 opaque pixels. The eight tab masks matched all 1,395 opaque pixels. The three Internet icons matched 297 of 1,247 pixels exactly with maximum channel difference 12. Fonts, transitions, scrollbar bevels and full-screen equality remain unqualified.

Run dev.k770.nativeui.activity.ActivityDeviceTest on a disposable Android emulator. It temporarily replaces the two Activity preferences and restores them on exit. Browser starts are intercepted. The test injects event counts and focus state. It exercises no real messages, calls, online searches or video playback. The Display test also checks the panel with each bundled theme.
