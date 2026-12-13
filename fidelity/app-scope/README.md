# Native app coverage and remaining work

Source-only audit of the full native firmware app-shell requirement. No builds, devices, network, Git or original-firmware execution. This does not revive the independent firmware/hardware goal.

`coverage.json` retains all **309 original declarations** by exact XML occurrence path, including duplicate IDs, labels/textids, attributes, links and source lines. The bundled actual file is `menu.ml`, byte-identical to the inventory's original `menu-00.xml` (79,106 bytes; SHA256 in JSON). It is not a reconstructed English menu.

There are **41 inline containers / 268 internal leaves**, and **297 unique IDs**. Classification counts apply to occurrences:

| Classification | All declarations | Internal leaves |
| --- | ---: | ---: |
| `native_functional_backend_implemented` | 116 | 116 |
| `original_menu_only` | 64 | 23 |
| `explicit_unavailable_or_unsupported` | 15 | 15 |
| `external_android_redirect` | 39 | 39 |
| `unverified` | 75 | 75 |

**Native functional means the stated subset has actual backend code; it does not mean complete Sony functionality or device verification. Zero current-module real-function device passes are established by this audit.** Each row states implementation limits, original parity and evidence. Menu/status screens alone never establish an implementation.

The report also preserves **406 historical firmware operation records** and **293 observed internal option occurrences (68 menus)**. Explicit command/effect audit identifies **119 internal options** and **69 operation records** with a matching native functional subset; **134 options / 337 operations remain unverified**. Other rows record menu-only commands or external Android handoffs. These sets overlap and are not an additive completion denominator. Original firmware successes are reference evidence, not Android passes; later firmware outcomes may supersede their frozen statuses.

Original internal option IDs were not published; exact observed labels and stable inventory pointers are retained instead of invented IDs. Matching Android effects do not certify original command placement, exact historical inputs or full behavior. The four original bundled JAR identities and parent routes are separately listed in `dynamic_java_app_families`, even though no inline app model exists in menu.ml.

The host registers **34 modules** through direct constructor calls. Registration order is phone, email, mms, area, push, signature, messages, rss, imaging, musicdj, videodj, jme, media, codememo, organizer, files, profiles, display, idle, sounds, shortcuts, activity, demo, keypad, security, tips, status, counters, light, bluetooth, remote, answer, connections, settings. Separate runtime evidence is in native-validation.md; this census does not independently replay it. The shell surface runner blocks real calls, sends, recording, playback, writes and imaging activities; a surface test cannot close those workflows.

Important scope findings:

- `PictureEditor` reaches imaging before media, so the native PhotoDJ editing subset exists despite older media documentation describing only a viewer.
- TrackID uses a local fingerprint index of selected songs. Online catalog access and real acoustic accuracy remain unverified.
- `RSS_Reader` has a dedicated native subscription/parser/cache/reader/refresh implementation. Full original parity, enclosures, authentication and background scheduling remain open. PlayNow has no verified service endpoint.
- FM has an unsupported page and no tuner backend/public Android API. Hardware/vendor feasibility remains open.
- Phonebook has a five-tab editor, local groups, keypad search and selective vCard transfer. File manager opens .vcf files in the new contact flow. Validate multiple-number edits, aggregation and permissions on a disposable Android provider.
- Write new routes picture and voice messages to MMS and email to Email. MMS uses picked media, confirmed camera photos, AMR voice recordings, contact lookup, private drafts, a separate non-draft list, bounded PDUs and carrier downloads. Manual is the default. Automatic retrieval requires a confirmed server and SIM. Layout and size are local preferences. The profile page offers Android APN settings. No carrier transaction is verified.
- Email has local accounts, encrypted storage, folders, text composition and TLS transport code for IMAP, POP3 and SMTP. AutoConfig gives manual guidance and Debug shows counts. OAuth, full attachment support and verified delivery remain open.
- MusicDJ has a four-lane pattern editor, local save/open, MIDI conversion and playback code. VideoDJ has a visual timeline, preview and silent MP4 export. Pattern packaging, audible output, codec compatibility and exported media remain unverified.
- Games lists FotoQuestFishing and Solitaire 4 Pack. Applications lists FaceWarp and Photo Mate. Both keep their built-in Java ME suites, use a dedicated loader for prepared DEX assets and accept Android app shortcuts. Applications also has an Android apps extension with keypad search, favourites, folders and current-user app shortcuts. Reading shortcuts requires Android Home access. The four inventory digests match preparation declarations. The inventory alone does not establish Java ME runtime compatibility. Photo Mate has three local modules, inferred installer defaults and six missing payloads.
- Diagnostics for Bluetooth/carrier/APN/Java/streaming operations do not implement those operations. Screen timeout, lock delay and Android app locale remain separate from Sony screensaver, keypad and LNG menu controls. Profiles now preserve seven original names with local edit/rename/reset and explicit Android Apply; initial/reset values are the labeled captured Android baseline.
- Messaging supports local text, phone number and physical keypad search within loaded SMS folders and conversations. Use number in the reader opens a reviewed editor handoff. No background index or automatic call, send or contact write.
- SMS settings now include app-local delivery-report policy, service-centre/voicemail overrides and an incoming-alert gate. The message alert chooser includes Click, six numbered alerts and Drops message. Android notification settings apply. These choices do not provision the SIM/carrier. Music includes the recovered library, Now playing, local playlists, shuffle, loop, five-band equalizer and stereo widening settings. Cold restore stays silent. Live audio effects depend on the Android device and output route.
- Code memo is registered before Organizer and implements native encrypted storage, setup/unlock/checkword, CRUD, passcode change and lifecycle locking. Its cryptography is a new format; original security equivalence is not claimed.

Prioritized next steps (full acceptance criteria and exact ID/path lists are in `prioritized_candidate_work`):

1. Qualify native phone/contacts/Telecom, SMS/provider/delivery/drafts, and real settings readback with isolated authorized fixtures; implement original message settings and missing native language/profile/screensaver behavior.
2. Qualify MMS and email storage and transport, then extend contact and call settings; qualify and extend RSS/Code memo. Qualify media, SAF, Camera2 streams, microphone opt-in, MMS photo return and PhotoDJ save/reopen.
3. Verify MusicDJ playback, VideoDJ output and each Java ME suite on Android; measure TrackID microphone accuracy and investigate target FM capability; audit conditional service/accessory hooks individually.

Reproduce from the full emulator research workspace root (Python 3.12 standard library). The Android-only public source snapshot retains this report but does not include the separate research registry inputs:

```powershell
python android-launcher/fidelity/app-scope/build_coverage.py --project-root .
python android-launcher/fidelity/app-scope/build_coverage.py --project-root . --check
```

The first command writes only `coverage.json` and this README beside the script. `--check` writes nothing and compares deterministic regenerated bytes. Source hashes, exact routing anchors, original menu equality, counts and unique occurrence paths are validated; drift fails rather than silently expanding the census. Bounds: 453 input files, 8 MiB each, 32 MiB total, XML depth 64 / 5,000 nodes, output 8 MiB. No recursive project-wide search is performed. Classification judgments are explicit rules in the script and require review when implementation changes; structural checks are not functional tests.

All source pins and historical evidence references are project-relative and kept in the JSON. No root files or project-memory files are edited. The root integrator can capture these findings in project memory after integration.
