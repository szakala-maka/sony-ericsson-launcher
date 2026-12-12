# Native Sony profiles

`profiles.SonyProfilesApp(SonyUi)` implements `SonyApp`, reports `appId()`
`profiles`, and accepts only exact original entry **`SelectProfile_Id`**.
Register it before the existing settings module. It owns its internal profile
editor; standalone Sounds/Alerts routes continue to belong to settings.

## Original evidence and limits

The seven identities and ordering are recovered from
`research/offline-feature-inventory/registry.json`, observed menu
`observed.profile-list`, also reproduced in
`android-launcher/fidelity/app-scope/coverage.json` under
`observed_internal_options`. The original evidence is
`artifacts/native-offline-settings/second/002-profiles-before.png`.
The compressed original English `sony/fs/tpa/preset/system/language/en.lng`
contains these exact names. The following literal slots are verified by the
host suite; duplicate English strings exist at other valid slots.

| Original order | Name | Verified English LNG slot |
| --- | --- | --- |
| 1 | Normal | 39 |
| 2 | Meeting | 3475 |
| 3 | In car | 2811 |
| 4 | Outdoors | 5469 |
| 5 | Handsfree | 3587 |
| 6 | Home | 2308 |
| 7 | Office | 5377 |

`menu.ml` maps `SelectProfile_Id` to `MENU_PROFILES_TXT`. Its
`Settings_EditProfiles_Id` / `Menu_Settings_EditProfiles_Id` supplies the exact
editor order: Ring volume, Silent mode, Increasing ring, Vibrating alert,
Key sound, Divert calls, Switch to line 1, Accept calls, Answering mode,
Profile name, Accessories. Labels are resolved through the shared original
English resource decoder, including original fonts/theme/list/editor primitives.

Original More options are View and edit, Rename, Reset profiles;
`artifacts/native-offline-settings/third/035-rightsoft-cell24.png` records Rename
unavailable for Normal. `docs/k770-offline-deep-settings.md` records successful
Home rename and original Home silent/vibration selectors.
`docs/k770-offline-settings-final.md`, “Reset all profiles, separately
discovered”, establishes that the reset applies to **all** profiles, verifies
the No/Yes behavior, restores the Home name, confirms Normal Silent Off and Home
vibration On. It explicitly does not establish every default of every profile.
The seven accessory/radio/audio policies are not inferred from their names.

**Complete original firmware defaults remain unknown.** On first successful
open, the app captures the actual Android ringer mode, ring volume, and reported
call-vibration value. All seven profiles start with that same captured baseline.
That baseline and its capture time are retained; they are not recaptured on
ordinary open/resume/reset. The Apply review and Android adaptation page state
this distinction. Reset profiles restores the seven original names and this
saved Android baseline in local storage only, after Yes/No confirmation. It is
not presented as a faithful reconstruction of Sony factory audio defaults.

## Behavior

- Root Select opens a review with **Apply**; it does not immediately change the
  device. Root RSK or Menu opens More. Back/End exits; child RSK/Back cancels or
  returns. Repeated accept keys cannot save/apply again.
- View and edit saves local Ring volume, Silent mode, Vibrating alert and
  Profile name. Ring volume uses actual Android integer steps; the native
  numeric editor checks the current device range. The Android adaptation of
  Silent mode offers Sound, Vibrate, Silent. No profile switches occur on edit.
- The first profile retains the original Normal name. Other names use native
  `SonyEditor`, physical alphabet keys and multi-tap; empty, control-containing,
  malformed Unicode and overlong names are rejected. The 40 UTF-16-unit name
  limit is an Android adaptation, not a recovered Sony limit.
- Unsupported original editor fields give a native explanation. No call
  routing, increasing ring, key-sound mutation, accessory auto-selection or
  Android settings redirect is invented.
- Device values explicitly refreshes actual values on the worker. Android
  adaptation shows the last verified Apply as history, not proof that the
  device still has an active named profile. Edits to that profile and local
  reset clear its history association. Hardware keys/other apps can change the
  device independently.

## Device boundary and failure policy

Only the separate, visible **Apply** action invokes `ProfileApply` and
`AndroidProfileDevice`. All reads, disk I/O, and writes execute on the module's
single worker. Public `AudioManager` controls `STREAM_RING` and ringer mode with
flags 0, without an audio preview. Final combined readback verifies the requested
values. Volume can also change ringer mode, so mode is set last when needed.

`NativeSettingAccess.readStoredValue` /
`canWriteStoredValues` / `writeStoredValue` are the shared typed boundary for
`vibrate_when_ringing`, strictly **0 or 1**. The helper validates the existing
`SettingsPolicy` and uses permitted public Settings access or already-authorized
Shizuku direct Binder. Profiles do not request Shizuku authorization or start a
shell/service process. Haptic feedback is not used as a call-vibration substitute.
Android/OEM call vibration behavior is not proved by stored-value readback.

Before any writes, Apply reads all values and preflights device range,
fixed-volume restrictions, vibrator capability, Modify audio settings access,
DND access for mute/silent transitions, and stored-value write access when call
vibration changes. Missing/unrecognized call-vibration values are represented as
unknown. An unknown target leaves that field unchanged. Writing a known value
over an unknown original is refused before any writes because the typed helper
cannot restore the original absent/unrecognized value.

On write or verification failure, including a setter that mutates and then
throws, Apply attempts to restore the prior ring volume, any attempted
call-vibration change, and ringer mode. It continues the remaining restoration
steps after an individual failure and reads all values again. The native result
distinguishes verified restoration from incomplete/unverifiable restoration.
**System Apply is not atomic.** External policy changes can prevent writes and
rollback. Process death can interrupt a multi-step Apply before rollback; the
app makes no process-death durability/atomicity claim.

Access denial is explained in the Sony UI with optional explicit **Access**,
which opens shared `ShellSetup`. No permission enrollment or Android settings
page opens automatically. Returning from Access requires a fresh selection and
Apply; no failed operation is queued for retry.

Pause/Back/End/destroy invalidates queued Apply work. Work canceled after a
mutation attempts rollback. Stale callbacks cannot replace the restored UI.
Saved instance state contains only the focused profile index: it never restores
an Apply request, confirmation callback, or editor. Open/resume/restore perform
reads and initial local baseline persistence only; they never apply system values.

## Local persistence

Private `files/sony-profiles-v1.bin` retains the seven identities/names/values,
one initial Android baseline/time, and the last verified Apply association.
Storage is bounded, versioned and CRC-checked. Explicit local saves sync a
pending file and atomically replace the committed local file; there is no
non-atomic fallback. This local file policy does not make system Apply atomic.
Unreadable, malformed, oversized or future-version data is preserved, exposes
a native Retry/Access/read-error page and blocks editing/applying. No silent
reset overwrites it.

## Verification

Run from the project root without Gradle/device access:

```powershell
python -B android-launcher/fidelity/profiles-native-tests/verify_profiles.py --api35
```

2026-12-12 host validation:

- **68** model/original-LNG/persistence/Apply-policy checks pass: exact names and
  order, no invented defaults, immutable edits/reset, round trips, interrupted
  replacement, corruption/truncation/oversize preservation, access/range/DND
  preflight, coupled volume/mode changes, mutation-then-throw, rollback failure,
  readback mismatch and cancellation before/during Apply.
- **50** real controller/editor checks pass over host Android stubs and a
  synthetic audio device: original route/order, explicit Apply, local-only
  edits/rename/reset No/Yes, Normal rename denial, unsupported fields, repeated
  accepts, queued Apply cancellation, recreation, native optional Access and
  no automatic retry, corrupt store preservation.
- All five production profile sources and their actual shared UI/settings
  dependencies compile against installed **API 35**, Java 8 source/bytecode,
  existing official Shizuku **13.1.5** AARs. The standalone javac run reports
  16 warnings (source bootstrap, cached library annotation metadata and the
  API-26-compatible vibrator service constant), zero compile errors.

All outputs are temporary and removed by the runner. This suite performs no
Gradle build, device control, real setting write, call, audio/motor test or
physical Qin/F22 qualification. Parent-owned integration/device evidence must
be reported separately. Original UI pixel fidelity and complete profile/telephony
behavior are not claimed.
