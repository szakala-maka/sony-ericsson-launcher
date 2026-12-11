# Native organizer implementation

This module supplies functional local Sony-style organizer tools through `SonyOrganizerApp(SonyUi)`, `appId()` = `organizer`. Its primary UI uses the shared original-font/theme Canvas, logical Sony keys, list/message/editor primitives and `SonyEditor` physical multi-tap. It never opens the old Android `ToolsActivity` as its primary UI. This is an Android adaptation, not a claim that the firmware applications or their full state machines have been reproduced.

## Routing and scope

| Original source entry | Implemented behavior |
| --- | --- |
| `Menu_ViewNotes` | Persistent notes; create, open, edit and confirmed delete |
| `Application_Calculator_Id` | Native expression editor and result; shared public `dev.k770.launcher.CalculatorEngine`, last expression/answer persisted |
| `Menu_StopWatch` | Start/stop/resume, numbered laps, reset, running state and laps persisted |
| `Menu_Timer` | Set duration, start, pause/resume, reset, persistent background alert and snooze |
| `MenuItem_SetTemporaryAlarm` | Local alarm list, create/edit label, clock time, seven weekday checkboxes, on/off, confirmed delete, snooze/dismiss |
| `Menu_CalendarMain` | Month grid, selected date, local day agenda, appointment create/edit/confirmed delete, due tasks visible in agenda |
| `Menu_ViewAllToDos` | Actual source Tasks entry; local task text, optional due date, completed state, CRUD |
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

The Calendar month uses the source `fs/tpa/system/layout/cale_ui_layout.xml` MonthView row height 25, day font size 22 and weekday size 16. The 240×320 shared Canvas, original fonts, theme highlight and shared title/softkey metrics are reused. Grid origins, form composition, pagination, active-day indicator, date formatting, stopwatch/timer display positions and calculator interaction remain adaptations. There is no original-frame organizer comparison, physical-font-rasterization proof, or all-firmware fidelity claim.

## Controls

- List: up/down, centre or LSK selects; RSK/Back leaves. New record is the first row. Alarm list has an explicit More row even when empty. Clear on a record asks for delete confirmation.
- Notes: LSK/centre opens More with Edit/Delete; Clear also asks to delete; up/down scroll. Editors save with LSK/centre and cancel with RSK/Back.
- Task/appointment/alarm forms: centre edits/toggles each row; Save commits the whole form, Delete asks for confirmation. Weekdays centre toggles a day; LSK Done returns to the form. Empty weekday selection means one-shot next clock occurrence; all seven means every day.
- Date/clock/duration editors accept literal digits. `*` inserts `-` for a date and `:` for clock/duration. Clock accepts HH:MM or HHMM; date is YYYY-MM-DD; duration is HH:MM:SS. Task date can be empty.
- Calendar: arrows move one day/week; `1`/`3` move previous/next month; `5` selects today; LSK/centre opens the day agenda; RSK More provides Today, Go to date, New appointment and New task.
- Calculator: digits are literal numbers; up/down/left/right insert +/−/×/÷; centre evaluates. More supplies decimal, brackets, ans, powers, remainder, trig, logarithm and square root. Angles are degrees. Clear deletes one character.
- Stopwatch: LSK/centre starts or stops; RSK More offers New lap/Reset; Back exits while preserving operation. Up/down scroll older/newer laps. Clear resets.
- Timer: LSK/centre sets, starts or pauses; RSK More offers Set time/Reset and Android alarm access actions. Leaving the tool preserves a running countdown.
- AlarmActivity: left softkey/centre snoozes, right softkey/Back/End turns off this occurrence. The two bottom softkey regions also accept touch. Notification actions use the same persistent transitions.

## Storage and recovery

`files/sony-organizer-v1.bin` is a private versioned, bounded binary store with atomic-file rollback and fresh reads under one process lock. Note IDs, text and modification times, task status/due dates, appointments, alarm schedules/snoozes/ringing occurrences, timer state, stopwatch/laps and calculator state persist. The UI session and unsaved editor/form drafts use private `sony-organizer-ui` preferences plus `SonyApp.save/restore` bundles. A load failure is shown; the original file is not silently discarded or reset.

Each record group is capped at 10,000 by the schema; UI alarms are capped at 50, stopwatch laps at 1,000, and total committed storage at 8 MiB. Notes allow 12,000 characters, task/appointment descriptions 1,000 and alarm labels 120. Pending edit text is not committed to records until Save. Record ID validation, date/time checks, truncated-file rejection and finite calculator answer checks run before a store replacement.

Stopwatch and timer use monotonic elapsed time within the same Android boot (including sleep). After reboot they continue against saved wall time; clock accuracy over a reboot is not guaranteed. Time-change broadcasts rebase the active timer's RTC schedule from its monotonic remainder. Stopwatch reboot continuation is an explicit adaptation, not measured firmware behavior. Date parsing rejects nonexistent calendar dates and supports 1900–9999.

## Root integration contract

Parent owns manifest/build/permissions and module registration. No organizer build-file or manifest edits are made here.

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

## Alarms API 26–35 behavior

- Enabled alarms and timer deadlines are stored before registering a `RTC_WAKEUP` AlarmManager pending intent. Matching persisted due tokens reject deleted, disabled, stale, premature and duplicate delivery. One-shot alarms disable on firing; repeated alarms schedule the next strictly future selected local weekday. Notification tags prevent collision with other modules.
- API 31+ calls `canScheduleExactAlarms()`. Exact permission is requested **only** by the explicit More > Exact alarms action when absent; ordinary save does not open special-access Settings. Without permission, `setAndAllowWhileIdle` is used and the tool explicitly reports approximate timing. A permission race during exact registration also falls back. Permission return/resume and boot/package replacement restore schedules.
- Notification permission on API 33+ is requested when enabling an alarm/starting the timer, with blocked-notification status shown. Android's notification/channel settings can also be opened from explicit More actions. A persisted due occurrence remains available for notification restoration if delivery was blocked; this does not imply it sounded while blocked.
- API 26+ alarm notification channel uses alarm audio attributes, high importance, vibration, public visibility, persistent notification and Snooze/Turn off actions. Notification audio repeats until the occurrence is dismissed. Lock-screen full-screen presentation uses a full-screen notification intent, not an illegal background `startActivity` call.
- API 34+ `canUseFullScreenIntent()` is checked; absent access retains an actionable notification and explains the limitation. Full-screen consent Settings open only through explicit More > Full-screen alarms. API 35 pending-intent creation explicitly opts into background activity starts for the own immutable alarm display intent. API 26 uses legacy window flags; API 27+ uses `setShowWhenLocked`/`setTurnScreenOn`.
- Receiver wake lock is bounded to 10 seconds for delivery/storage/notification work. The native AlarmActivity keeps the display awake and uses the original Canvas/fonts; it validates the persisted ringing ID/token. Notification owns sound, avoiding competing ringtone playback. Snooze is a fixed nine minutes, an adaptation pending original timing verification.
- Spring DST gaps normalize the requested nonexistent time forward; autumn ambiguous times follow Java Calendar's standard-time choice and deliver one occurrence that day. Timezone/time-change broadcasts recompute local recurring times. No powered-off wakeup, pre-unlock alarm, Doze/OEM restriction immunity, DND bypass, force-stop recovery, alarm-permission-revocation continuity, or guaranteed lock-screen appearance is claimed. App force-stop and exact-alarm revocation can cancel OS registrations until the user next opens the app.

## Validation and remaining qualification

Run without changing persistent execution policy:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/organizer-native-tests/Test-Organizer.ps1 -Api35
```

Host checks exercise Unicode/multiline and edited/deleted records across binary cold reads, every truncated prefix, invalid counts/IDs/schema/trailing bytes, invalid dates/times/durations, all 128 weekday masks across seven start weekdays and two clock positions, DST gap/fold, timezone changes, once/repeat delivery, stale/duplicate/premature/deleted occurrences, snooze/dismiss, timer pause/resume/completion/snooze and clock/reboot behavior, stopwatch monotonic/reboot behavior, calculator valid/error cases and actual source-language labels. They never call Android scheduling APIs, post notifications or fire alarms on a device.

Result: **PASS 3,980 host checks**. All organizer production classes compile against installed Android API 35 with Java 8 source/target, using actual shared Sony classes and public calculator source. Compile emits the existing deprecated-API notes and Java 8 bootstrap-classpath warning. Full APK integration, Android lint, runtime permission flows, AlarmManager delivery, audible alerts, physical keys, Doze, reboot, notification actions and original visual comparison require parent/device qualification; none are claimed tested here.
