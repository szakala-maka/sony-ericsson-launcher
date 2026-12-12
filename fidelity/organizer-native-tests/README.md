# Organizer host checks

Run from the repository root with a JDK and Android SDK platform 35 available.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/organizer-native-tests/Test-Organizer.ps1 -Api35
```

Omit `-Api35` to run only the platform-independent checks. The flag adds a
Java 8 compilation of the organizer sources against the API 35 platform jar.
Neither mode registers alarms or posts notifications.

## Storage and reminder contract

The existing store reads v1, v2 and v3 from the same file. The next successful
write upgrades the format to v3. Existing alarms occupy successive slots and retain their IDs. Version 3 saves slot numbers, picture and signal filenames and the silent-mode preference. The tests include an independent v1 stream and a binary v2 fixture. The independent v1 fixture includes a timer,
a ringing alarm and all three organizer record types. New fields start empty,
with no pin, reminder or recurrence and a 30-minute appointment duration. A pin must name
an existing note or be zero. Clear it when deleting the pinned note.

Use the shared record ID allocator. Each scheduled reminder uses its owner's
ID and a positive epoch millisecond timestamp. Zero disables it. Rebuilding
the schedule preserves absolute timestamps, including overdue reminders.
Delivery consumes the timestamp and saves a generic ringing entry. Snooze
sets a new deadline nine minutes from the action. Dismiss leaves it disabled.

On deletion, completion or replacement, persist the change, cancel the old
ID, clear its ringing entry and reschedule. Completed tasks should store zero
so reopening one cannot revive a previous reminder. A delayed broadcast must
match the current ID and timestamp. Notification actions also match the
specific ringing occurrence. Only generic task and appointment labels reach
the notification and alarm screen, including after a cold read.

The host suite checks these state transitions and restored registrations.
Android delivery timing, permission prompts, sound and lock-screen rendering
require separate device verification.

## Comparing Android and handset captures

With Pillow and the private reference frames available, run `python compare.py`
from this folder after exporting the OrganizerDeviceChecks PNGs. The script
compares 240 by 262 pixels per screen. It omits the changing status bar and
the softkeys. Each count covers all RGB channels, either exact or within ten
values of the original. These are measurements of individual frames. They
do not establish matching animations or input timing.

The v0.18 API 36 run passed 110 checks in the isolated Organizer fixture.
The comparison covers eight screens with 62,880 pixels each. The figures
exclude both bars. Font edges, title backgrounds and gradients differ.

| Frame | Step | Exact | Within 10 |
| --- | ---: | ---: | ---: |
| month | 217 | 34489 | 59479 |
| week | 219 | 23449 | 59765 |
| general | 229 | 1281 | 49101 |
| duration | 237 | 1646 | 55450 |
| details | 243 | 998 | 49392 |
| eventfields | 249 | 1556 | 49222 |
| repeat | 251 | 1701 | 54822 |
| daily | 253 | 763 | 50172 |
