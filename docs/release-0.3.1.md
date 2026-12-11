# v0.3.1-shell-preview

Fixes for physical Back navigation and the Shizuku connection screen.

- Holding Back for about650ms now performs Back while the button is still held,
  without first invoking the right softkey. Repeat events and release cannot
  perform a second action. Short Back retains right-softkey behavior. The same
  handler is used in the launcher, phone, imaging/browser and video screens;
  pending holds cancel on pause/focus loss.
- Shizuku state changes arriving while a settings page loads are retained and
  refreshed after loading. The UI can no longer drop a successful connection
  notification and retain its older Connecting text.
- Connections have a12second timeout and an explicit Retry action. Late
  callbacks cannot revive an expired attempt or disconnect a newer attempt.
  Activity cleanup detaches only its client, rather than killing a service used
  by another Activity. Service version2 replaces cached version1 code.

The reported device is Qin F22/Android11 with Shizuku13.6.0.r1086.2650830c.
The test emulator has that exact Shizuku build on Android8/API26; actual Qin/
Android11 behavior still needs confirmation. No settings values, permissions,
default roles, calls or SMS are changed by the recovery test runner.

Validation: **28 recovery checks passed**, including a real approved Shizuku
connection and two-client lifecycle test. App/test assembly and lint passed
(0 errors, 32 warnings), and APK v2 signature verifies.

APK SHA256: `2153f2c5ebb594d87b0484d3599426ab3bb189b10710e812a6aa8ec49afa6144`.

This remains a development prerelease. The previous application coverage and
incomplete MMS/email/settings/MusicDJ/VideoDJ/Java-app and visual-parity limits
remain; this patch does not claim those features have been completed.
