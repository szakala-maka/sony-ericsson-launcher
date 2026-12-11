# Authentic K770 runtime map for an Android physical-key launcher

**Architecture superseded by explicit user clarification:** the deliverable is
a native Android launcher, not an emulator port. Do not adopt this report's
NDK-hosted-firmware recommendation or ship its runtime chain. Original source,
resource, LCD geometry and input observations below remain useful reference
evidence for the native implementation and comparison tools.

Research date: 2026-12-11. Scope: source inspection and read-only checks; no guest,
device, original function, build, network operation or private-data inspection.
Only this report is owned by this research task. The rejected Android prototype's
build/lint/host checks establish no original-screen fidelity.

## Recommendation and meaning of 1:1

Prefer an Android NDK port of the existing **full-system ARM firmware runtime**,
with a thin Android display/input/service adapter. Keep the original firmware's
UI execution, resource selection, text input and drawing. The NDK supplies the
host machine model and CPU translation; the firmware cannot simply become an
Android shared library, even on an ARM Android handset: it expects its own OS,
privileged CPU state, MMU, fixed memory map, interrupts and DB2020 peripherals.

This is the strongest route to authentic screens because the desktop predecessor
already displays original firmware-generated pixels, rather than recreating the
menus. It is not yet a demonstrated Android build or a complete phone emulator.
The parent task separately investigates NDK build feasibility.

A resource-format/layout reimplementation is a possible fallback only after
recovering original renderers, metrics, assets and state machines. Parsing the
menu XML and drawing Android widgets cannot satisfy the corrected objective.
The recovered XML contains named layouts and internal links, not complete pixel
geometry, fonts, drawing behavior or app implementation.

Define the fidelity boundary explicitly: the Sony shell remains original until
an intentional Android handoff. An Android dialer, messaging app, file picker or
third-party app has Android UI. Those external screens cannot simultaneously be
original K770 screens. If the requirement includes original in-call, inbox and
file-browser screens, Android must back their **services/data** while the guest
keeps rendering them; launching an Android activity alone does not achieve that.

## Source and runtime chain

| Layer | Concrete source/evidence | Reuse implication |
| --- | --- | --- |
| Current entrypoint | [offline.py], [offline_window.py] | `window_support()` loads the frozen `research/home-usability/launch.py` predecessor and overlays the current worker/window. Inspect this import chain before attempting to port only the small current window module. Tk controls are host chrome. |
| Current guest worker | [offline_session.py] | `OfflineSession` overrides the W580 key map with original K770 cells; launches paused, attaches SIM/DSP helpers, resumes, sends physical keys and polls native frames. |
| Process/control transport | [qemu.py] | `QemuSession.launch()` runs `-M w580,... -bios <64-MiB-image> -display none -serial none -monitor none`, QMP on loopback; optional DSP/SIM socket chardevs. QMP supplies `qom-get`, `qom-set`, `screendump`, stop/resume and flash export. |
| Machine | [board], [upstream-readme] | Current submodule contains the board overlay for QEMU 10.2.2, not the whole upstream QEMU tree. `w580.c` includes peripheral `.inc` files. |
| Runtime actually selected | [offline_runtime.py], [bundle] | Every bundled file is hash-checked. Windows executable SHA-256 `56dabd39e6de335d8eca35c43637dee44211faf0b2b592fc78ed966f010c2e1d`. DLLs and this EXE are Windows artifacts, not Android dependencies. |
| Corrected renderer | [offline-lcd], [rotation-patch], [renderer-doc] | The offline build adds bounded partial-rotation handling. Using the maintained baseline LCD file alone would lose this fix. |
| Reproduction provenance | [build-info], [offline-build] | Build metadata records QEMU 10.2.2 + senew-emu `4520fe59887383297c582be829f669400b6a5595`, local Windows/DMA patches and board-source hashes. Current submodule HEAD read during this investigation is `363d1ae19d77b97e6af108ad47ac0c146d50028d`; it is not the build metadata's revision. Reconcile source hashes before claiming the Android core reproduces the tested binary. |

Upstream's declared build dependencies include a C toolchain, ninja, pkg-config,
GLib 2.66+, pixman, Python and zlib; its script verifies the QEMU tarball and
builds `arm-softmmu`. Android cross-build availability and the necessary options
are not established by this report. Reuse the model and required local fixes in
an isolated Android build tree; the historical [offline-build] temporarily
replaces generated LCD source and is **not** a recipe to run against preserved
evidence. QEMU/model GPL licensing and original-firmware redistribution are
separate inputs to packaging; runtime feasibility does not itself settle them.

### Guest architecture and memory actually modeled

From [board] and [nor]:

| Item | Supported value |
| --- | --- |
| Guest CPU | QEMU `arm926` / ARM926EJ-S; original firmware contains ARM/Thumb code. |
| Reset PC | `0x44140000`; the board resets directly to MAIN, not a recovered complete boot-ROM chain. |
| NOR | Exactly `0x04000000` bytes, mapped at `0x44000000`; custom 16-bit NOR model, eight 8-MiB partitions, 256-KiB erase blocks. |
| Main SDRAM | Default 16 MiB at `0x20000000`. |
| BRAM / IRAM | 16 KiB at `0xF3000000`; 12 KiB at `0xF6000000`. |
| TCM | Two movable 64-KiB regions controlled by CP15; initially disabled. |
| Unmodeled I/O | Low-priority 4-GiB catch-all latch/logging region; accepting an access is not evidence that the hardware is implemented. |

64 MiB NOR + 16 MiB SDRAM is guest storage, not measured host RSS. Translation
cache, host libraries, display surfaces and Java/Android lifecycle add overhead.
No Android timing, sustained frame-rate, memory-use or battery result exists here.
The NOR source explicitly does not model all silicon timing/programming rules.

## Actual LCD pixel transport

The authoritative implementation for the accepted offline renderer is
[offline-lcd], especially `w580_pdicon_transfer()`, `w580_mmiacc_cola()` and
`w580_lcd_update()`.

1. Original code draws into guest graphics memory. PDI at `0xF7001000` issues
   Renesas R61505 panel commands. PDICON at `0xF7001400` transfers rectangles:
   `+0x40` panel size, `+0x44` panel bpp, `+0x48` x/y, `+0x4C` width/height,
   `+0x50` SDRAM-relative source, `+0x54` source stride in pixels, `+0x58` source
   bpp; writing 2/3 to `+0x04` launches the modeled transfer. Supported source
   pixels are little-endian RGB565. A typical source aperture starts at
   `0x20E80000`, but the actual source is read from registers, not hardcoded.
2. The normal path reads source pixel `(x0+x,y0+y)` at
   `0x20000000 + org + ((y0+y)*stride+x0+x)*2`. Panel cursor commands and window
   registers can change destination placement/wrapping. A raw dump of one
   guessed contiguous SDRAM region is therefore not a sufficient display API.
3. MMIACC queue `0xF7001804`, opcode `0x251`, copies source/destination graphics
   memory using a word count. This preserves double-buffer coherence. Removing
   that copy produces stale areas even when the last sent rectangle looks right.
4. The model expands RGB565 to integer `0x00RRGGBB` in `W580LCD.fb[240*320]`, using
   `r5*255/31`, `g6*255/63`, `b5*255/31`. It marks dirty, copies rows to the QEMU
   `DisplaySurface`, and calls `dpy_gfx_update(...,240,320)`. Panel sleep can make
   the visible surface black while preserving panel pixels.
5. Existing host transport calls QMP `screendump` and reads binary P6 PPM,
   `240 320`, max value 255, exactly 230,400 RGB bytes. The current worker polls
   at about 0.5 seconds when no key is held; this is a desktop observation path,
   not evidence of authentic animation timing. Tk doubles pixels to 480×640.

Rotation register `0xF7001460` supports modeled codes 5, 6 and 3. The separate
offline patch preserves full-frame behavior while allowing bounded partial
updates and validating source stride/aperture and partial source-corner register
`0xF700145C`. [renderer-doc] reports original PhotoDJ RAM predicting 74,640
corrected pixels, 18 geometry cases, eight guards and 20 exact native/GUI frames
across four combined startup sessions. Partial codes 3/6 have geometry evidence,
not separate device measurements. This is bounded renderer evidence.

For Android, first retain PPM as a diagnostic oracle. Then expose a synchronized
copy of the **visible output surface** through a native frame callback or buffer
interface; handle stride, channel order and alpha explicitly. Little-endian
memory bytes of `0x00RRGGBB` must not be blindly treated as Android RGBA. Present
at native 240×320 or integer nearest-neighbor scale with letterboxing. Keep
partial updates, rotation, sleep/wake and buffer lifetime semantics. This is a
proposed adapter; no such JNI callback currently exists in the inspected code.

## Physical keys: original K770 mapping

Use [mapping] and [keypad-doc], not the W580 `KEY_CELLS` constant in [qemu.py].
The current [offline_session.py] already makes this distinction.

| Guest action | Raw controller cell |
| --- | --- |
| `1 2 3 4 5 6 7 8 9 0` | `2 10 0 16 13 1 17 5 15 11` |
| `*`, `#` | `18`, `19` |
| Left soft / right soft | `12` / **`24`** |
| Up / down / left / right / center | `27` / `25` / `26` / `29` / `28` |
| Back / clear | `7` / `8` |
| Volume up / down | **`3` / `14`** |
| Activity / music | **`9` / `21`** |
| Keypad power | `30` |

Host controller contract: `qom-set /machine kp-cell (0x100+cell)` presses,
`kp-cell cell` releases; `0xFF` releases all. [keypad-model] models matrix
registers `0xFB010000/004`, active-low scan groups, a 5-ms debounce timer and IRQ
delivery. Cell 35 is the model's PMU ON line, **not** firmware diagonal key
`LEFT_UP`. Current firmware table has 40 entries; matrix/ground input covers
0..34. Do not invent extra cells for diagonal entries 35..38.

Original path supported by recovered code: `0x441C1E9C` decodes signal
`0x0BC00000`; `0x442C423C` scans, `0x442C41E0` forms `5*group+bit`,
`0x442C41A4` sends `0x0AC00080`; event handling reaches `0x44AB7A64`, which
reads the logical enum table `0x45C0A68C` with count at `0x45C0A7CC`.
Raw cell24 maps to `SK_RIGHT`, enum3. [keypad-doc] reports unchanged Thumb-byte
Unicorn fixtures for 35 press/releases and all 40 lookups, with OS IPC sink
explicitly intercepted. This establishes mapping, not full OS execution.

Android should translate physical key down/up events to those cells, release all
on focus loss/cancel, preserve held duration and let the original firmware
produce repeat/long-press/text-entry behavior. The worker's automated taps
currently hold OK for 0.12 s and other keys for 0.2 s; those are automation
parameters, not hardware measurements. Actual handset scancodes and which
HOME/POWER/soft keys Android delivers remain device qualification work.

## Verified startup image and compatibility prerequisites

The local read-only checks below reconfirmed these exact 64-MiB pins:

| Image | SHA-256 |
| --- | --- |
| Preserved customized source `artifacts/k770-session-customized-nor.bin` | `08e034ceef1ee2cb9aa140fecaafee4e6092619ba0992318e995f7169a099362` |
| Separate offline v2 image `artifacts/k770-offline-home-v2-nor.bin` | `f2dde28050a555f39a501ea96c0c8dfc7a61e3d13cc847741a965825fb56e2e5` |

[image-builder] and [home-doc] document exactly five differing bytes:

| Instruction address | Existing compatibility change |
| --- | --- |
| `0x453F7494` | Thumb BL `00f0f8f8` to SIM-authentication UI thunk `0x453F7688` becomes `00f002f8` to original InitBook continuation `0x453F749C`; only address `0x453F7496` differs. |
| `0x453F8B8A` | Automatic first-run wizard BL `15f0b1fd` to `0x4540E6F0` becomes two Thumb NOPs `c046c046`; four bytes differ. Manual Settings call at `0x45412FB2` remains original. |

These are a description of a version-pinned accepted workaround, **not** a
general patch prescription. The builder checks source hash, original call bytes,
targets, continuation bytes and output equality. The source is already customized;
calling it untouched stock firmware would be false. The workaround bypasses the
authentication UI gate; it does not recover missing ROM or establish genuine
security/authentication or Normal/radio boot. Earlier one-byte v1 is a different
image and must not silently replace v2.

Additional prerequisites in [offline_session.py]:

- Machine defaults retain `i2c=0.0x4a:1.0x40,gpio-in=2.6=0`; current worker adds
  `gpio-in=2.6=0:4.1=1,ms=on,dma-pl080=on`, DSP transport and SHA1 accelerator.
  The absent-card GPIO profile matters even though Memory Stick controller
  remains enabled.
- [sim-runtime] supplies the synthetic TEST SIM over the modeled transport.
  This is not Android SIM access or mobile-network registration.
- [dsp-runtime], [dsp-backend] and [dsp-service] supply bounded startup arithmetic
  wire replies; unknown requests remain unanswered. This is not full C55 DSP,
  audio or telephony emulation. SHA1 is a separate modeled accelerator.
- [startup] recognizes captured chooser palettes, requests Down only from a
  recognized Normal selection, confirms visible Flight selection in fresh frames,
  then verifies Flight home. [flight-doc] preserves a failure in which a wake key
  consumed Down and blind OK entered Searching/Normal. Keep the observer/manual
  fallback rather than assuming a fixed key sequence is successful startup.

Port these service protocols and lifecycle together with the core. Replacing
Python helpers requires preserving their wire and error semantics; deleting
them because the display is native would remove current boot prerequisites.

## Original resource inventory and recovered dispatch

[registry] records extraction from `K770_R8BC004_FS_C_ASIA_RED53.fbn`, SHA-256
`24d9c397c37562ef6ab7a6f432aab97f46099ecdaddfc4bf01d40debdac3d989`.
The original phone path `/tpa/preset/system/menu/menu.ml` is preserved as
[menu-xml]: 79,106 bytes, SHA-256
`9f2e48dba3ae8f08dcf7337bdf2b00444c9a32975c079a32bbe79f3cc8e2f35c`.
Read-only parsing here found 309 `<element>` declarations and 42 `<menu>` nodes.
Layouts explicitly named are `DesktopTopMenuGFX2`, `TabMenu`, `TwoRowHighlight`;
the root menu also supplies `MapToKeypad` and initial highlight4.

| Actual XML declaration | Authentic data available | What remains elsewhere |
| --- | --- | --- |
| `Messaging` / `Menu_Messaging_Id` (line168) | `MENU_MESSAGES_TXT`, original selected/unselected/shortcut icon IDs; `Msg_WriteNew`, `Msg_Inbox`, email and further children. | Composer, message-store semantics, visibility predicates and send behavior. |
| `Messaging_Unified_Settings` (309) and `Messaging_Settings` (417) | Both unified tabbed and legacy declarations. | Which variant the initialized runtime admits. Do not display both merely because XML contains both. |
| `FileManager` (467) | `DB_DATABROWSER_TXT`; `DB_DESKTOP_ICN`, `DB_DESKTOP_SELECTED_ICN`, `RN_SHORTCUT_LIST_DB_ICN`; internal link. | File-browser pages, file-type actions, live contents and filesystem behavior. |
| `Phonebook` (475) | `MENU_PHONEBOOK_TXT`, `DESKTOP_PHONEBOOK_*` and shortcut icon IDs. | Contact editors, local database, provider synchronization and calling. |
| `DesktopCallListLink_Hook_Id` (491), `Calls` (494) | Replacement hook followed by `MENU_CALLS_TXT`, `DESKTOP_CALLS_*`, shortcut icon ID and internal link. | Concrete callback ABI and Android calling/history integration. The word Hook is not an implemented host hook. |
| `Applications` (509) | `DB_APPLICATIONS_TXT`, `ORGANIZER_MENU_APPLICATIONS_ICN`, internal link under Organizer. | Java application list/launch implementation; Android package mapping. |
| `SettingsTabMenuId` (593), call settings (920 onward) | Tabs and local call-related settings declarations. | Dynamic admission and service-dependent operations. |

Labels are `textid` symbols; icon nodes with `source="internal"` are **references**,
not embedded images or complete layout specifications. [sms-source] and
[language-decoder] recover original packed `/tpa/preset/system/language/en.lng`
(8,919 indexed slots), including selected exact English text with bit-boundary
checks. That proves a usable language-format lead, not a completed general
font/icon/theme decoder. No complete implementation of the original layout
engines, font metrics or all selected/unselected animation assets was established
by this bounded inspection. A resource route must recover these explicitly.

[static-apps] inventories four original bundled JARs, without class execution:
`FaceWarp.jar`, `FotoQuestFishing.jar`, `PhotoMate.jar`, `Solitaire4Pack.jar`, all
under `/tpa/preset/default/java/`. [static-app-reader] documents actual formats:
Photo Mate `index.data` / installed module data; FotoQuest/Solitaire `l0` language
tables with big-endian offsets and length-prefixed text; FaceWarp `.lng` labels.
The XML is not their command catalog. Native firmware execution can retain its
original Java runtime and resources; native Android Java cannot directly run a
MIDP JAR as an Android app. FaceWarp's known ordinary path reaches camera init.

Known original addresses, with limits rather than invented service hooks:

| Address | Evidence-backed meaning |
| --- | --- |
| `0x454BA698` / table `0x45CEC560` | Dynamic-menu table getter/base; parser consumes it at `0x454BC2E8..0x454BC302`. [unified-source] |
| `0x45CECEF0`, `0x45CECEF8` → Thumb pointer `0x4517485D` | Two original Messaging settings name registrations sharing handler `0x4517485C`. Type2 requests control inclusion through result byte `+0x14`. [unified-source] |
| `0x45291B18` | Messaging settings-mode predicate. The original framework admits Unified on true and legacy on false. The initialized state/ordinary route remains unresolved. [unified-source] |
| `0x452321E4..0x4523222C` → pointer `0x45232F15` | SMS input setup registers original counter callback through `0x4542C3C4`, stored at input object `+0x28`; dispatcher `0x4542C274..0x4542C298` consumes it. [sms-source] |
| `0x45232F14..0x452331FE` | SMS counter callback; numeric formatting requires remaining-count byte0..20 and nonnegative signed total after other guards. Its actual visible placement/timing is not established by static code. This is **not** an SMS Send API. [sms-source] |

These addresses are build-specific source anchors, not general callable exports.
Static registration recovery demonstrates why declarations alone cannot drive a
faithful replacement. No verified Android redirect ABI, dial/send callback,
host-file adapter or Android-app launch handler was found in the inspected chain.

## Tested original functions versus open platform boundaries

Historical native evidence in [functions-doc], [renderer-doc], [flight-doc] and
linked app reports supports sampled home/grid/Settings navigation; dummy Contact,
Note, Task and appointment editing; phone-storage file operations; recipient-free
SMS drafts after local dummy Service centre configuration; utilities and sampled
Java/editor functions. Original Save-and-close plus cold reload has bounded
retention evidence. Raw NOR export can miss recently cached app changes.

These are inherited desktop compatibility observations, not rerun here, and not
an exhaustive all-functions pass. [registry] is a dated structural inventory,
not current coverage acceptance. [sms-source] specifically leaves the visible
counter claim unresolved. Calls/radio, camera and general audio are not established
by those offline results; do not promote them because an integrity verifier passes.

| Requested Android function | Boundary preserving original UI | Real unresolved work |
| --- | --- | --- |
| Apps | Retain original Applications/list selection and intercept a recovered launch dispatch, mapping entries to explicit Android component identities. | Package enumeration, stable selection identifiers, names/icons/font rules, original list insertion/launch ABI, and activity-return behavior. No such ABI is recovered here; changing XML alone does not create it. |
| Calls | Let original number/contact UI form a request; hand it off at a recovered dial/service boundary. A dialer intent is a possible external-screen handoff. | Number encoding/lifetime, call-state/results back into original UI, call log mapping and Android permissions/default-dialer role if supplying original in-call behavior. Flight-mode UI can reject actions before a hypothetical low-level radio bridge; exact refusal/dispatch chain needs recovery. |
| SMS/messages | Retain original editor/store/UI; translate a recovered messaging service request into an Android operation, or deliberately hand off to Android messaging. | Recipient/body/encoding/segments, original send result/error callbacks, receive/store synchronization, Android SMS role/provider access. Synthetic TEST SIM and local draft tests provide no send boundary. Original Flight/SMSC gates precede delivery. |
| Files | Retain original browser semantics and bridge an explicit virtual-storage contract to app storage or authorized SAF content. | SAF URI versus guest path mapping, enumeration, seek/read/write/rename semantics, permission loss, file-type/open behavior and cache consistency. Do not insert arbitrary files into live NOR or assume the factory parser safely supports used phone stores. |
| Return/home | Resume the same original book/focus state with no stuck physical keys. | Android activity/process recreation, background restrictions, clean shutdown/checkpoint policy and original pending-service completion. A framebuffer capture is not a persisted guest state. |

The Android APIs above are proposed platform endpoints, not evidence that this
repository already implements authentic guest interception. A screen recognizer
or key-position heuristic cannot reliably extract call/SMS payloads or tell a
launch from an unrelated modal. Prefer a recovered semantic request boundary,
bounded payload translation and explicit completion/error feedback. If initial
scope accepts external Android UI, document that scope before claiming 1:1.

## Concrete implementation sequence and acceptance

1. Reconcile the tested offline build's source pins and corrected LCD with the
   parent's NDK feasibility results. Implement an isolated native-core harness,
   never replacing preserved Windows binaries, firmware or evidence. Retain the
   current version-pinned compatibility contract and all required boot helpers.
2. Establish original chooser → positively observed Flight home → grid →
   Settings → Back on Android using the K770 cells. Compare guest 240×320 RGB
   bytes with desktop-native references at matching state; mask clocks/carets
   only when explicitly justified. Compare Android presentation back to guest
   pixels independently. Include lost Down, wake, focus loss and cold restart.
3. Replace file-based frame polling only after the simple path matches. Verify
   every dirty rectangle, rotation, RGB expansion, sleep/wake and double-buffer
   copy. Measure animation cadence and latency separately; still-frame equality
   alone cannot qualify behavior/timing.
4. Recover each required semantic boundary from original registration tables,
   framework requests and service consumers. Start with one explicit app launch
   and safe return; then recover call and SMS payload/result contracts using
   synthetic fixtures. A function address without argument/ownership/event
   semantics is insufficient. No delivery or real-account action is required
   to establish those contracts.
5. For original file/messages/contacts screens backed by Android data, define
   mappings and ownership before implementing providers. Qualify local dummy
   operations, cancellation/errors and cold retention. Preserve original
   shutdown/save ordering; do not replace it with an arbitrary delay/raw dump.
6. If the native route is infeasible on the target device, scope a separate
   recovered renderer/state-machine effort: original font/icon/theme extraction,
   layout implementations, dynamic menu predicates, text input and per-app
   behaviors with pixel/action comparisons. Missing pieces remain blockers to
   1:1; prototype styling and green widget tests cannot substitute for them.

## Checks performed for this report

One read-only Python invocation used the existing `.venv/Scripts/python.exe -B -`
with an in-memory script. It parsed [menu-xml] using `ElementTree`, read existing
registry/mapping/static-app JSON, SHA-256 hashed the two named 64-MiB images,
compared their changed byte addresses, and hashed the selected offline EXE and
corrected LCD source. Result: PASS, the exact pins and counts above matched;
five differing addresses were `453F7496`, `453F8B8A..453F8B8D`. Corrected LCD hash:
`a9dc568f10c2f6d46897b81b89ad647fda8fe247b65a5c4f998f81973482fb8f`.
`git -C third_party/senew-emu rev-parse HEAD` established the current checkout
revision stated above. No historical verifier suite or Android/native runtime
test was run; cited old results retain their original scope. Memory integration
is left to the parent assignment; this report changes no memory/index/coverage.

[offline.py]: /C:/Users/Admin/SonyEricssonEmulator/k770/offline.py
[offline_window.py]: /C:/Users/Admin/SonyEricssonEmulator/k770/offline_window.py
[offline_session.py]: /C:/Users/Admin/SonyEricssonEmulator/k770/offline_session.py
[qemu.py]: /C:/Users/Admin/SonyEricssonEmulator/k770/qemu.py
[board]: /C:/Users/Admin/SonyEricssonEmulator/third_party/senew-emu/qemu/hw/arm/w580.c
[nor]: /C:/Users/Admin/SonyEricssonEmulator/third_party/senew-emu/qemu/hw/arm/w580-nor.inc
[keypad-model]: /C:/Users/Admin/SonyEricssonEmulator/third_party/senew-emu/qemu/hw/arm/w580-perif.inc
[upstream-readme]: /C:/Users/Admin/SonyEricssonEmulator/third_party/senew-emu/README.md
[offline_runtime.py]: /C:/Users/Admin/SonyEricssonEmulator/k770/offline_runtime.py
[bundle]: /C:/Users/Admin/SonyEricssonEmulator/tools/native-qemu-offline/offline-bundle.json
[offline-lcd]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-photodj-runtime/w580-lcd.inc
[rotation-patch]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-photodj-runtime/partial-rotation.patch
[renderer-doc]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-renderer.md
[build-info]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-photodj-runtime/runtime/build-info.json
[offline-build]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-photodj-runtime/build.ps1
[mapping]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-keypad-map/mapping.json
[keypad-doc]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-keypad-map.md
[image-builder]: /C:/Users/Admin/SonyEricssonEmulator/research/home-startup/build_offline.py
[home-doc]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-home.md
[sim-runtime]: /C:/Users/Admin/SonyEricssonEmulator/k770/sim_runtime.py
[dsp-runtime]: /C:/Users/Admin/SonyEricssonEmulator/k770/dsp_runtime.py
[dsp-backend]: /C:/Users/Admin/SonyEricssonEmulator/k770/dsp_backend.py
[dsp-service]: /C:/Users/Admin/SonyEricssonEmulator/k770/dsp.py
[startup]: /C:/Users/Admin/SonyEricssonEmulator/k770/offline_startup.py
[flight-doc]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-flight-startup.md
[registry]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-feature-inventory/registry.json
[menu-xml]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-feature-inventory/menu-00.xml
[sms-source]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-sms-counter-source.md
[language-decoder]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-sms-counter-source/explore.py
[static-apps]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-feature-inventory/static-app-resources.json
[static-app-reader]: /C:/Users/Admin/SonyEricssonEmulator/research/offline-feature-inventory/static_app_resources.py
[unified-source]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-unified-dispatch.md
[functions-doc]: /C:/Users/Admin/SonyEricssonEmulator/docs/k770-offline-functions.md
