# K770 R8BC004 status artwork

Run from the repository root with the local MAIN and launcher assets available.

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/event-status-tests/verify_event_status.py
```

The check reads the pinned MAIN, compares its records byte for byte with the
launcher bank and runs isolated Thumb routines in Unicorn. All nine records
are 26×24 zlib RGBA with zero offsets. The table follows MAIN placement order.
The cases come from 0x454074f0. Names below are candidate spellings consistent
with the original 24-bit hashes. Hash collisions prevent proving literal names.

| Artwork | ID | Hash | Case | Candidate symbol |
|---|---:|---|---:|---|
| Missed call, red arrow | 58868 | 927f1b | 65 | CALLS_MISSED_STATUS_ICN |
| Silent | 61091 | f013a8 | 2 | SILENT_MODE_ICN |
| Call diversion, red handset | 60057 | c9d754 | 29 | DIVERTED_ICN |
| Voicemail | 62309 | a8a493 | 17 | VOICEMAIL_ICN |
| Text message, closed envelope | 60839 | c617bc | 5 | MSG_UI_TEXT_MESSAGE_STATUS_BAR_ICN |
| Warning triangle | 58920 | 24114a | 40 | Unknown |
| Key lock | 60443 | c5e3a1 | 1 | KEYLOCK_ICN |
| Alarm clock | 62232 | 53ed99 | 12 | Unknown |
| Stacked windows | 60974 | 4976cc | 30 | Unknown |

With the return of query 0x44f29db8(31, 0) supplied as 1 or 0, MAIN paths
0x44f1fd5c and 0x44f319ec set and clear 58868. Message type 1 at 0x45184318
sets and clears 60839. The test intercepts the common setter at 0x453f9910.
Call list 58866 and shortcut or event records 60510, 61067 and 61026 measure 25×25.
They and the stacked envelopes 60773 are absent from this placement table.

MAIN setup 0x454ae7b8 registers the ID, grouping and placement tables at
0x45cdd43c, 0x45cdd582 and 0x45cdd646. With the original portrait layout.xml
StatusRow cells, 0x4548cf0c packs field 1 at x = 32, 60, 88, 116, 144, 172
and y = 2. All 466 subsets of up to six of the nine icons passed with 60171
and 58774 active. This includes simultaneous voicemail and SMS. The harness
supplies scratch memory, active bits and XML cells without field remapping.

The clock spans x = 114–195 and overlaps the last three cells. Clock and
Android transport reservations, overflow, live event triggers and a generic
Android app binding for stacked windows remain outside this check. No generic
event meaning was established for the triangle or stacked windows.

## Android rendering

Run AppEventsDeviceTest on the default API 36 test emulator with the
original theme and cellular bars, silent mode off and the stopwatch stopped.
Copy events30-status.png and events30-selected.png from the debug app's
files/display-checks directory into a local folder. With Pillow installed,
run `python check_android.py <folder>` here. This checks every opaque
pixel of the three active status icons and three populated event rows.
It requires the packaged icon bank and no firmware image.
