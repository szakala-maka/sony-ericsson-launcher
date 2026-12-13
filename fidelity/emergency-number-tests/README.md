# E41 emergency number reader

On API 29 and later, `EmergencyNumbers.read(Context)` checks the existing
`READ_PHONE_STATE` grant and calls the public, no-argument
`TelephonyManager.getEmergencyNumberList()` once per read. Android returns a
`Map<Integer, List<EmergencyNumber>>` grouped by subscription. The reader
traverses only the values and calls only `EmergencyNumber.getNumber()` on each
entry. It ignores subscription keys and all other metadata.

The worker receives a display-only snapshot. Exact duplicates collapse in
first-seen order across groups, preserving leading zeroes. Android controls
the source order and contents. An empty map or only empty lists yields an
empty result. The reader supplies no fallback numbers and makes no assessment
of availability or call routing.

## Reader limits

These are local display and processing limits. Android may supply other formats.

- Up to 16 groups and 256 total entries, including duplicates.
- Up to 64 distinct strings of 1 to 15 ASCII digits each.
- Reject the entire snapshot on overflow, null data, or any other character,
  including spaces, prefixes such as `+`, control characters and dial modifiers.
  The reader never truncates or reformats a number.

Unsupported Android versions, missing permission or service, invalid responses
and provider runtime failures produce a generic `IOException`. The reader
does not log errors, request permissions, read location or identifiers,
launch intents or place calls.

## Host verification

Run from the repository root with Python 3, JDK 17 and Android SDK platform
35 installed under `ANDROID_SDK_ROOT` or `ANDROID_HOME`.

```powershell
python android-launcher/fidelity/emergency-number-tests/check.py
```

The script compiles the production reader against API 35 with Java 8
compatibility and warnings treated as errors. It runs that bytecode with
local Android doubles and removes temporary classes afterward. Checks cover
API 28, 29 and 35, permission gating and revocation, provider failures, empty
and malformed responses, duplicate handling, fresh reads and boundary values.
Device telephony responses and UI behavior are outside these host checks.
