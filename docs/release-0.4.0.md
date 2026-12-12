# v0.4.0-shell-preview

This preview replaces the generic SMS composition flow with screens and key
behavior studied in the original running firmware. It remains an incomplete
native port, not a complete or visually identical Sony Ericsson experience.

- Original four-choice Write new popup; SMS body first, Send to, Phone number,
  and a separate Send message review. Only an explicit fresh Send action sends.
- Original full/small input panels, context pictograms, Aa/lower-a/numeric
  indicators, editor More panel, and Save / Don't save / Continue writing exit.
- First visible7x7 symbol page:37 literal entries insert at the caret. Twelve
  original pictograms are displayed but insertion is unavailable pending a
  verified transport conversion. Later pages remain unfinished.
- Corrected nested title color and sampled menu spacing. Cursor scrolling,
  wrapped Up/Down, Unicode limits and sentence-case/separator input improved.
- Seven named profiles with local editing/rename/reset and explicit Apply with
  Android readback. Initial/reset values are the labeled captured Android
  baseline; complete firmware defaults remain unknown.
- SMS delivery-report policy, app-only service-centre/voicemail overrides, and
  incoming-alert On/Off. SIM/carrier provisioning is not modified.
- Named music playlists, editing/order/sort and stopped queue restoration.
  Restoring or opening music never starts playback automatically.

Keep holding Back to navigate; short Back remains the right softkey. The
Shizuku settings-compatibility path is retained. The owner confirmed connection
on Qin F22/Android11; privileged writes and these new screens still need physical
handset qualification. Carrier calls/SMS, media playback and profile Apply are
not established by the safe UI regression runner.

Original theme/icon/table/pixel evidence and remaining rendering differences:
[firmware study](../fidelity/editor-firmware-study/README.md),
[shared UI corrections](../fidelity/shared-ui-corrections.md), and
[validation](native-validation.md). MMS/email, T9 prediction, several editor
submenus, contacts lookup in the SMS recipient picker, MusicDJ/VideoDJ and
original Java apps/games remain incomplete. This release adds no GitHub Actions.

Validation:530 safe integrated UI checks,28 Back/Shizuku recovery checks,
9 SMS-callback/provider checks without modem dispatch,408 resource checks;
735 Messages,118 Profiles and63735 media-model host checks. Local app/test build,
lint(0 errors,32 warnings), v2 signature and source coverage replay pass.
Ten synthetic frame exports were compared with preserved original firmware
captures. Bounded panel/icon/caret matches do not establish complete fidelity.

APK SHA256: `45b33fdf582bc4d79b4b4b408aa7c3cb51ba1fcf8220819723cc5663f9fcbf31`.
