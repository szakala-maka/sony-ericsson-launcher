# Native organizer implementation

This module supplies functional local Sony-style organizer tools through `SonyOrganizerApp(SonyUi)`, `appId()` = `organizer`. Its primary UI uses the shared original-font/theme Canvas, logical Sony keys, list/message/editor primitives and `SonyEditor` physical multi-tap. It never opens the old Android `ToolsActivity` as its primary UI. This is an Android adaptation, not a claim that the firmware applications or their full state machines have been reproduced.

## Routing and scope

| Original source entry | Implemented behavior |
| --- | --- |
| `Menu_ViewNotes` | Saved notes, standby pin, edit, SMS draft and confirmed delete |
| `Application_Calculator_Id` | K770 keypad, memory, sign and percent. Up opens the expression editor using `dev.k770.launcher.CalculatorEngine`, last expression/answer persisted |
| `Menu_StopWatch` | Start/stop/resume, numbered laps, reset, running state and laps persisted |
| `Menu_Timer` | Six-digit duration, live standby countdown, pause/resume, turn off, alert and restart |
| `MenuItem_SetTemporaryAlarm` | Five alarm slots, two settings tabs, weekday masks, label, sounds, pictures, silent policy, snooze and dismiss |
| `Menu_CalendarMain` | Month, week, day agenda, appointments and series, timed reminders and due tasks |
| `Menu_ViewAllToDos` | Text and phone tasks, due dates, reminders, copies, completion and deletion |
| `Menu_Tasks` | Requested compatibility alias for `Menu_ViewAllToDos`; not present in the recovered `menu.ml` |
| `Menu_CodeWallet` | Explicitly deferred: no fake PIN, plaintext code store, credential reset/bypass or claim of original security |

The source organizer menu additionally declares `Applications`, `MultimediaTelephony`, `Settings_Synchronisation`, `Menu_FlashLight` and accessory hooks. This module returns false for those IDs so their owners can route them. There is no converter entry in this source menu; no invented converter has been added. Optional Android Calendar Provider integration is not implemented: appointments and tasks use the real local store, not an external calendar UI or an implied sync service.

## Source-backed presentation and adaptations

Source menu and symbols: `native-shell/src/main/assets/sony/fs/tpa/preset/system/menu/menu.ml`. Primary titles resolve the exact `MENU_NT_NOTES_TXT`, `MENU_CALE_TODOS_TXT`, `MENU_CALE_CALENDAR_TXT`, `MENU_TR_TIMER_TXT`, `MENU_STOP_WATCH_TXT`, `MENU_TR_ALARMS_TXT`, `MENU_CALCULATOR_TXT`, and `MENU_CODEWALLET_TXT` resources through `SonyUi.label`.

Host decoding of the actual compressed `en.lng` confirms these lowest equal-English slots:

| Label | Original LNG slot |
| --- | --- |
| Notes / Tasks / Calendar | 3677 / 505 / 322 |
| Timer / Stopwatch / Alarms | 3787 / 3752 / 3777 |
| Calculator / Code memo | 3515 / 3556 |
| Save / Delete / Edit | 302 / 140 / 362 |
| Snooze / Turn off | 7261 / 278 |
| New note / New task / New appointment | 5122 / 440 / 602 |
| Time / Date / Start / Stop | 3289 / 460 / 2278 / 2279 |

Other exact-English actions attempt original LNG lookup. Missing strings remain explicit adaptation text, including Android consent/notification explanations, error/help text, the New alarm addition, recurrence summaries and new form composition; equal English alone is not proof of an original application binding. No replacement artwork or Android widget form is used. Notification shade/system permission settings necessarily use Android's own UI and small notification icon.

## Organizer controls and original frames

References are retained offline K770 LCDs in `pim-deep-01`. Step numbers refer to the original capture sequence. The APK draws with packaged resources. The v3 store accepts v1 and v2 records. Older builds cannot read the upgraded file.

- **Notes** (119-138). Select New note, write and save. On a saved row, press More to show or hide it on standby, edit, open a text message draft or delete. A pin follows its record ID. Deleting the note also clears its pin. The overlay appears only on unlocked standby. See [Notes measurements](notes-view-tests/README.md).
- **Tasks** (158-214). Choose Task or Phone call. Use digits for a phone number and star at the start for +. Set a reminder or decline to save without one. Saved entries offer completion, editing, SMS draft, copy, delete and reminders. Call hands the number to the Android dialer. Bank records 58853, 58851 and 58856 distinguish open, completed and phone rows.
- **Calendar** (217-226). Arrows change day or week. Keys 1/3 move by week, 4/6 by month and 7/9 by year, as shown in the original Help screen in pim-recovery-01 step 338. Key 5 jumps to today. More opens View week, New appointm., Change date and additional controls. Change in week view accepts a date. Back returns to month. See [grid tests](calendar-view-tests/README.md).
- **Appointments** (229-259). Open a day and select New appointm. Switch tabs with Left or Right. The General and Details headings use bank images 58827-58830. Tab transitions use the shared menu animation with estimated timing. General has subject, start time, duration, reminder and start date. Details has location, description, all day and recurrence. Select edits and the right softkey saves. Use DDMMYYYY and HHMM for planner dates and times. Duration > Other accepts 0001 through 2400 with valid minutes. All day uses midnight and 24 hours.
- **Series**. Daily, weekly, monthly and yearly entries use one starting date. Only matching local dates are shown. Shorter months skip missing dates. Edit, Reschedule and Delete apply to the entire series. Copy makes an independent entry without a reminder. Per-occurrence exceptions and end dates are unavailable.
- **Reminders**. The app saves one absolute instant per task or appointment, even for a recurring series. Recheck it when changing the start time or date. Choose None to remove it. DST gaps are rejected during planner input. Alerts show a generic label. Snooze creates a new deadline. See [migration and delivery tests](organizer-native-tests/README.md).
- **Alarms**. Edit a slot, switch tabs with Left or Right and select fields. Save enables the alarm. On the list, the right softkey shows Info for empty slots and toggles configured ones. Clear leaves a saved slot intact. Star provides Android access, additional slots and a confirmed reset. See [controls](../docs/release-0.19.0.md), [artwork and motion](alarm-view-tests/README.md) and [tone policy](alarm-tone-tests/README.md).
- **Alarm pictures**. Select a bundled picture or import a camera thumbnail or a local document. Personal pictures are LCD-sized app-private copies. Removing an association leaves the source untouched. Stock GIFs can animate on the ringing screen. The layout of this alert is an adaptation. The original configuration captures did not include an expiry.
### Calculator, Stopwatch and Timer

The reference is the retained K770 utilities-live sequence. See the [walkthrough](../docs/release-0.20.0.md).

* Calculator (006-040, 103-106) uses bank records 58820-58822. Left and Right move along the seven operators. Centre and Select apply the focused operation. More opens Save, Retrieve, Clear memory and +/-. When the memory is empty the two middle rows are dimmed. A second Equals keeps the result. Entering a tenth digit has no effect. Clear removes the last digit or resets a result. The scientific editor is still available with Up or Down. Its directions enter +, -, multiply and divide. More includes brackets, ans, powers, trig in degrees, logarithm and square root. Back returns to the K770 strip.
* Stopwatch (078-102) shows tenths of a second. Left softkey starts, stops or restarts. Right softkey records a new lap while running and resets while stopped. Left and Right while stopped show total time through the selected split and the individual lap below. Back while running offers to continue. Yes leaves the original watch icon in the status bar and No resets. The hand in the retained reference is static.
* Timer (048-077) accepts HHMMSS. A 6 through 9 in either tens field for minutes or seconds is ignored. Zero starts an immediate timer, represented by a one-millisecond scheduler interval. Reopening an active timer shows the preset for replacement or Turn off. Up or Down opens the additional pause, resume, reset, information and system access controls. During standby the remaining seconds are truncated and clamped at zero. The preset is part of the private UI session. A pre-upgrade countdown without a preset uses the remaining duration.
* The Timer alert uses the original picture 62226 and the Timer notification channel. OK, centre and Back dismiss it. Restart dismisses that occurrence and opens its preset for editing. A new Start is required. The Android notification shade keeps Snooze and Turn off. On ordinary alarm screens the left softkey or centre snoozes, and the right softkey or Back dismisses. Configured physical softkeys and touch regions are supported.

See [Calculator](calculator-view-tests/README.md), [Stopwatch](stopwatch-view-tests/README.md) and [Timer](timer-view-tests/README.md) for measurements and limits. More uses the shared corner animation. Animation timing, rounding and arithmetic beyond measured examples, navigation beyond four laps, and Android typography are adaptations. Delivery, screen wake and sound depend on Android.

## Storage and recovery

`files/sony-organizer-v1.bin` is a private versioned, bounded binary store with atomic-file rollback and fresh reads under one process lock. Note IDs, text and modification times, task status/due dates, appointments, alarm schedules/snoozes/ringing occurrences, timer state, stopwatch/laps and calculator state persist. The UI session and unsaved editor/form drafts use private `sony-organizer-ui` preferences plus `SonyApp.save/restore` bundles. A load failure is shown; the original file is not silently discarded or reset.

Each record group is capped at 10,000 by the schema; UI alarms are capped at 50, stopwatch laps at 1,000, and total committed storage at 8 MiB. Notes allow 12,000 characters, task and appointment subjects 1,000, location 500, appointment description 4,000 and alarm labels 120. Pending edit text is not committed to records until Save. Record ID validation, date/time checks, truncated-file rejection and finite calculator answer checks run before a store replacement.

Stopwatch and timer use monotonic elapsed time within the same Android boot (including sleep). After reboot they continue against saved wall time; clock accuracy over a reboot is not guaranteed. Time-change broadcasts rebase the active timer's RTC schedule from its monotonic remainder. Stopwatch reboot continuation is an explicit adaptation, not measured firmware behavior. Date parsing rejects nonexistent calendar dates and supports 1900â€“9999.

## Root integration contract

The launcher registers the organizer and forwards lifecycle events. The following Android components support alarm delivery.

```xml
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.WAKE_LOCK" />
<uses-permission android:name="android.permission.VIBRATE" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
<uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />
<receiver android:name=".organizer.OrganizerAlarmReceiver" android:exported="false">
  <intent-filter>
    <action android:name="android.intent.action.BOOT_COMPLETED" />
    <action android:name="android.intent.action.TIME_SET" />
    <action android:name="android.intent.action.TIMEZONE_CHANGED" />
    <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
    <action android:name="android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" />
  </intent-filter>
</receiver>
<activity android:name=".organizer.AlarmActivity" android:exported="false"
  android:showWhenLocked="true" android:turnScreenOn="true"
  android:excludeFromRecents="true" android:launchMode="singleTop" />
```

All components stay in the app's default process. Non-exported receiver accepts protected system broadcasts and own explicit immutable PendingIntents. No direct-boot claim: private data is credential-encrypted and boot restore is after user unlock. Receiver action whitelist is enforced. Root forwards module lifecycle, saved-state bundles and permission callbacks. Only reserved permission code **7740** is used. Source inclusion must retain the existing public `CalculatorEngine` from `app/src/main/java`; it is already included by native-shell's source set.

## Alarms API 26â€“35 behavior

- Enabled alarms and timer deadlines are stored before registering a `RTC_WAKEUP` AlarmManager pending intent. Matching persisted due tokens reject deleted, disabled, stale, premature and duplicate delivery. One-shot alarms disable on firing; repeated alarms schedule the next strictly future selected local weekday. Notification tags prevent collision with other modules.
- API 31+ calls `canScheduleExactAlarms()`. Exact permission is requested **only** by the explicit star > Exact alarms action when absent; ordinary save does not open special-access Settings. Without permission, `setAndAllowWhileIdle` is used and the tool explicitly reports approximate timing. A permission race during exact registration also falls back. Permission return/resume and boot/package replacement restore schedules.
- Notification permission on API 33+ is requested when enabling an alarm, setting a reminder or starting the timer, with blocked-notification status shown. Android's notification/channel settings can also be opened from the star menu. A persisted due occurrence remains available for notification restoration if delivery was blocked; this does not imply it sounded while blocked.
- Android channels use alarm audio attributes and persistent notifications with Snooze and Turn off actions. Silent delivery uses a separate quiet channel. Alarm labels can appear on the lock screen. The app requests repeating notification audio. Android has final control. Lock-screen full-screen presentation uses a full-screen notification intent, not an illegal background `startActivity` call.
- API 34+ `canUseFullScreenIntent()` is checked; absent access retains an actionable notification and explains the limitation. Full-screen consent Settings open only through explicit star > Full-screen alarms. API 35 pending-intent creation explicitly opts into background activity starts for the own immutable alarm display intent. API 26 uses legacy window flags; API 27+ uses `setShowWhenLocked`/`setTurnScreenOn`.
- Receiver wake lock is bounded to 10 seconds for delivery/storage/notification work. The native AlarmActivity keeps the display awake and uses the original Canvas/fonts; it validates the persisted ringing ID/token. Notification owns sound, avoiding competing ringtone playback. Snooze is a fixed nine minutes, an adaptation pending original timing verification.
- Spring DST gaps normalize the requested nonexistent time forward; autumn ambiguous times follow Java Calendar's standard-time choice and deliver one occurrence that day. Timezone/time-change broadcasts recompute local recurring times. No powered-off wakeup, pre-unlock alarm, Doze/OEM restriction immunity, DND bypass, force-stop recovery, alarm-permission-revocation continuity, or guaranteed lock-screen appearance is claimed. App force-stop and exact-alarm revocation can cancel OS registrations until the user next opens the app.

## Validation and remaining qualification

Run without changing persistent execution policy:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/organizer-native-tests/Test-Organizer.ps1 -Api35
```

Host checks exercise Unicode/multiline and edited/deleted records across binary cold reads, every truncated prefix, invalid counts/IDs/schema/trailing bytes, invalid dates/times/durations, all 128 weekday masks across seven start weekdays and two clock positions, DST gap/fold, timezone changes, once/repeat delivery, stale/duplicate/premature/deleted occurrences, snooze/dismiss, timer pause/resume/completion/snooze and clock/reboot behavior, stopwatch monotonic/reboot behavior, calculator valid/error cases and actual source-language labels. They never call Android scheduling APIs, post notifications or fire alarms on a device.

Run the calendar and note host checks separately. DisplayDeviceTest also runs OrganizerDeviceChecks with a temporary store, synthetic records and scheduling disabled. Device delivery, reboot, audible alerts, physical keypad timing and notification controls require separate testing. The adapted agenda, Android font rasterization, week interval indicators and long text layout can differ from the K770.
