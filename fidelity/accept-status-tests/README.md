# K770 R8BC004 Accept calls indicator

Run from the repository root with the local MAIN image, packaged Sony bank,
layout XML and original offline captures available.

```powershell
.venv/Scripts/python.exe -B android-launcher/fidelity/accept-status-tests/verify_accept_status.py
```

The check reads `artifacts/native-offline-exhaustive/settings-deep-b` and uses
the existing event-status harness. It needs no device, Gradle build or Pillow.

| Native capture | State | Expected status row |
|---|---|---|
| step-518.png | All callers | Silent 61091 at (32, 2) |
| step-519.png | Accepted calls list empty | Silent followed by 58876 at (60, 2) |
| step-532.png | Only from list | Same status row as step 519 |

MAIN record **58876** is a 25×25 red handset with a horizontal arrow. Its
offsets are zero. Place it at the top left of the 26×24 StatusRow cell at
original size. The test checks both packaged records against MAIN, verifies
all 183 opaque silent pixels in step 518, then overlays the 224 opaque
screening pixels in RGB565 on that baseline. Both complete 240×28 rows must
match exactly. The changed pixels span x=62–80 and y=5–22 inclusive.

MAIN switch case 72 resolves to 58876 (hash `8dc27a`). The placement table
at `0x45cdd646` lists it in field 1, group 5, after missed call, silent and
diversion, before voicemail, SMS, warning, lock, alarm and stacked windows.
The verifier substitutes screening for diversion in the existing allocator
test and exercises 466 subsets of up to six indicators.

A separate two-flag probe of `0x4548cf0c` with diversion 60057 and screening
58876 active returned only 60057 in field 1. The 466 subsets exercise
screening without diversion. The offline frames establish the artwork and
placement for Only from list. Android call delivery and screening permissions
are outside this test.
