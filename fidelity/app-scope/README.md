# Native app coverage and remaining work

Source-only audit of the full native firmware app-shell requirement. No builds, devices, network, Git or original-firmware execution. This does not revive the independent firmware/hardware goal.

`coverage.json` retains all **309 original declarations** by exact XML occurrence path, including duplicate IDs, labels/textids, attributes, links and source lines. The bundled actual file is `menu.ml`, byte-identical to the inventory's original `menu-00.xml` (79,106 bytes; SHA256 in JSON). It is not a reconstructed English menu.

There are **41 inline containers / 268 internal leaves**, and **297 unique IDs**. Classification counts apply to occurrences:

| Classification | All declarations | Internal leaves |
| --- | ---: | ---: |
| `native_functional_backend_implemented` | 56 | 56 |
| `original_menu_only` | 146 | 105 |
| `explicit_unavailable_or_unsupported` | 30 | 30 |
| `external_android_redirect` | 2 | 2 |
| `unverified` | 75 | 75 |

**Native functional means the stated subset has actual backend code; it does not mean complete Sony functionality or device verification. Zero current-module real-function device passes are established by this audit.** Each row states implementation limits, original parity and evidence. Menu/status screens alone never establish an implementation.

The report also preserves **406 historical firmware operation records** and **293 observed internal option occurrences (68 menus)**. Explicit command/effect audit identifies **38 internal options** and **19 operation records** with a matching native functional subset; **99 options / 264 operations remain unverified**. Other rows record absent-app/menu-only families or explicit Android redirects. These sets overlap and are not an additive completion denominator. Original firmware successes are reference evidence, not Android passes; later firmware outcomes may supersede their frozen statuses.

Original internal option IDs were not published; exact observed labels and stable inventory pointers are retained instead of invented IDs. Matching Android effects do not certify original command placement, exact historical inputs or full behavior. The four original bundled JAR identities and parent routes are separately listed in `dynamic_java_app_families`, even though no inline app model exists in menu.ml.

Ten modules are registered in source: phone, messages, RSS, imaging, media, Code memo, organizer, files, profiles, settings. Separate runtime evidence is in native-validation.md; this census does not independently replay it. The shell surface runner blocks real calls, sends, recording, playback, writes and imaging activities; a surface test cannot close those workflows.

Important scope findings:

- `PictureEditor` reaches imaging before media, so the native PhotoDJ editing subset exists despite older media documentation describing only a viewer.
- Firmware TrackID `MusicRecognition` now reaches its native service-status page. Recognition/fingerprint/backend remain unimplemented; endpoint availability is a separate unknown.
- `RSS_Reader` has a dedicated native subscription/parser/cache/reader/refresh implementation. Full original parity, enclosures, authentication and background scheduling remain open. PlayNow has no verified service endpoint.
- FM has an unsupported page and no tuner backend/public Android API. Hardware/vendor feasibility remains open. MMS pending-push preservation is not an MMS send/download/reader stack. Email has original menus without native account/transport functionality.
- `MidiComposer` (MusicDJ) and `VideoDJ` have no native implementation. Games/Applications substitute Android's app catalog; original Java manager, Photo Mate, FaceWarp, Solitaire and FotoQuest are absent. Photo Mate's six uninstalled guide modules also lack bundled content, separately from its three local modules needing a native runtime/port.
- Diagnostics for Bluetooth/carrier/APN/Java/streaming operations do not implement those operations. Screen timeout, lock delay and Android app locale are real alternate backends but do not reproduce the named Sony screensaver/key protection/bundled language function. Profiles now preserve seven original names with local edit/rename/reset and explicit Android Apply; initial/reset values are the labeled captured Android baseline.
- SMS settings now include app-local delivery-report policy, service-centre/voicemail overrides and an incoming-alert gate. These do not provision the SIM/carrier or recreate Sony's full tone catalog. Music now has local named playlists and stopped queue restoration; cold restore never autoplays.
- Code memo is registered before Organizer and implements native encrypted storage, setup/unlock/checkword, CRUD, passcode change and lifecycle locking. Its cryptography is a new format; original security equivalence is not claimed.

Prioritized next steps (full acceptance criteria and exact ID/path lists are in `prioritized_candidate_work`):

1. Qualify native phone/contacts/Telecom, SMS/provider/delivery/drafts, and real settings readback with isolated authorized fixtures; implement original message settings and missing native language/profile/keylock/screensaver behavior.
2. Implement MMS/email and missing contact/call settings; qualify and extend RSS/Code memo. Qualify media, SAF, camera and PhotoDJ save/reopen, then fill original internal commands.
3. Implement MusicDJ, VideoDJ, original Java app/game runtime or native ports; investigate TrackID backend and target FM capability; audit conditional service/accessory hooks individually.

Reproduce from the full emulator research workspace root (Python 3.12 standard library). The Android-only public source snapshot retains this report but does not include the separate research registry inputs:

```powershell
python android-launcher/fidelity/app-scope/build_coverage.py --project-root .
python android-launcher/fidelity/app-scope/build_coverage.py --project-root . --check
```

The first command writes only `coverage.json` and this README beside the script. `--check` writes nothing and compares deterministic regenerated bytes. Source hashes, exact routing anchors, original menu equality, counts and unique occurrence paths are validated; drift fails rather than silently expanding the census. Bounds: 180 input files, 8 MiB each, 32 MiB total, XML depth 64 / 5,000 nodes, output 8 MiB. No recursive project-wide search is performed. Classification judgments are explicit rules in the script and require review when implementation changes; structural checks are not functional tests.

All source pins and historical evidence references are project-relative and kept in the JSON. No root files or project-memory files are edited. The root integrator can capture these findings in project memory after integration.
