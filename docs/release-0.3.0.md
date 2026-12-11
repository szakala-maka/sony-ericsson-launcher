# v0.3.0-shell-preview

This development prerelease adds native Sony application screens to the
original-resource Android HOME launcher. It is not complete firmware app parity.

- Qin F22 Menu maps to the left softkey and Back to the right softkey. Actions
  occur on release; hold Menu opens launcher options and hold Back navigates back.
- Native phone/contacts/history and incoming/in-call screens use Android Telecom.
  Native SMS folders/composer/reader use Android's provider and modem. Android
  consent is required for default phone/SMS roles and permissions.
- Native media/recorder/gallery, camera/PhotoDJ/browser, organizer/tools, scoped
  files and system controls are integrated. Optional Shizuku supports bounded
  privileged operations through explicit enrollment.
- Code memo adds a native encrypted vault with passcode/checkword, CRUD and
  lifecycle locking. RSS adds subscriptions, explicit RSS2/Atom refresh, cached
  articles and read state.
- Fixed false SMS failure caused by reading the broadcast result after
  `goAsync()`, restored Code memo screenshot protection after Activity recreation,
  and a browser crash when Android has no WebView provider.

Local build and lint passed (0 errors, 32 warnings); APK v2 signature verifies.
API26 device regressions passed: 9 SMS callback/provider checks, 70 isolated real
AndroidKeyStore/Code memo checks and 408 original-resource checks. Native
virtual-modem incoming/outgoing calls, answer/hold/retrieve/End, inbound SMS/read,
outbound SMS Sent (delivery unconfirmed), Shizuku brightness readback and native
RSS refresh/cold-cache/read-state/failure/deletion were observed. The earlier
surface suite passed1,589checks before Code memo/RSS and role enrollment; the
updated nine-module suite compiles but has not been rerun on its denied-role
baseline. Builds are local; no GitHub Actions.

Remaining work includes MMS/email, several original settings and commands,
MusicDJ/VideoDJ and original Java apps/games. Carrier delivery, real Qin/OEM and
locked-screen behavior, media/SAF/camera workflows and complete visual fidelity
need further qualification. The test AVD lacks WebView: its native unavailable
screen is verified, actual web page rendering is not. See the application
coverage report and validation notes for exact limits.

Android8/API26 minimum; target35; development debug signature. Install the APK
and choose the launcher in Android's Home settings. Phone/SMS default roles and
Shizuku access remain optional explicit setup actions.

APK SHA256: `075aefa2f353bc8864412b4ec2ac620e600706cd95d453cbc8854baee99226c7`.
