# Native navigation over the recovered menu

`NativeNavigation` is a Java 8 model without Android dependencies. It consumes
`OriginalMenu` parsed from the actual bundled
`sony/fs/tpa/preset/system/menu/menu.ml`. It does not execute firmware, invent
text/icon resources, implement firmware predicates, or claim complete native UI
fidelity. `OriginalMenu.isRuntimeComplete()` remains false.

## Integration contract

```java
NativeNavigation navigation = new NativeNavigation(originalMenu);
navigation.openMain();                 // first main focus: index4 Messaging
navigation.move(3);                    // main Down: Contacts
OriginalMenu.Entry entry = navigation.selectedEntry();
NativeNavigation.Action action = navigation.activate();
// MENU already changes the model; redraw it.
// HANDOFF asks the Activity to perform its explicit Android integration.
// UNRESOLVED requires honest unavailable/unsupported behavior in the Activity.
// APPS identifies the explicit Android extension, without an original entry.
String activityState = navigation.saveState();
navigation.restoreState(activityState);
```

| API | Meaning |
| --- | --- |
| `NativeNavigation(OriginalMenu)` | Validates the known 14 desktop declarations/layout/highlight and builds a qualified Android profile |
| `Screen { HOME, MAIN, LIST, APPS }`, `screen()` | Standby, observed main grid, original inline menu, explicit Android extension |
| `home()` | Return to standby, clear route, remember original menu focus |
| `openMain()` | Main with standby below it; first index4, later warm focus retained |
| `back()` | Restore the previous frame and selection; repeated standby Back is harmless |
| `move(int delta)` | Wrapped visible-index arithmetic; MAIN Left/Right -1/+1, Up/Down -3/+3; LIST -1/+1 |
| `selectIndex(int index)` | Set zero-based visible index; invalid index throws without changing selection |
| `selectedEntry()`, `selectedIndex()`, `entries()` | Actual original entries; immutable list; HOME/APPS return null/-1/empty |
| `currentMenu()`, `currentOwner()` | Actual menu/owning entry; distinguish original occurrence paths, preserve inline labels and icons |
| `currentTitleSymbol()` | MAIN selected entry's original name textid; LIST original title textid, else owner's original name; null for inline literal/HOME/APPS |
| `activate()` | Return `Action`; MENU opens the selected entry's sole inline child, or HOME's main grid; leaf HANDOFF/UNRESOLVED preserves route |
| `availableMenus()` | Selected entry's direct original child menus, in source order |
| `openChildMenu(int index)` | Explicitly open a child by its source index; supports multi-branch declarations without arbitrary precedence |
| `openApps()` | Explicit Android extension pushed above current frame; repeated calls are idempotent |
| `saveState()`, `restoreState(String)` | Versioned original occurrence paths, route frames, selection and warm menu memories; invalid restoration is atomic |
| `profileDecisions()` | Immutable decision list for every declaration, including original menu/entry path, included flag, reason, and whether grounded in the observed desktop profile |

`Action` has public fields `kind` (`NativeNavigation.Kind`), `entryId`,
`entryPath`, `internalHook`, and `detail`. `entryId` and `entryPath` identify
the original selected entry. An empty `internalHook` preserves the recovered
`<link type="internal" />`: the firmware binds it by entry identity; an empty
target is not a recovered Android component name. An unsupported populated
internal hook remains exact and returns UNRESOLVED. `detail` is diagnostic
metadata, not original display text. A HOME or APPS action has no original
selected entry identity.

Caller owns Android lifecycle/key repeat gating: call an action once per key
event. `selectIndex()` sets focus only. For the original main keypad mapping,
caller maps `1..9,*0#` to indices `0..11`, then calls `activate()`; the original
numeric accelerator requests activation. Caller owns APPS app data, selection,
Android labels/icons and saved state. Do not pass an original Applications entry
to the extension or place an Android entry in `entries()`.

LIST exposes original tab entries when `currentMenu().layout()` is `TabMenu`.
Settings therefore offers General, Sounds, Display, Calls and Connectivity as
the five original entries, each opening its actual original child menu. This
provides navigation data for a later tab renderer; it does not claim that
rendering tabs as a list recreates the original tab geometry/interactions.

## Evidence and explicit profile choices

The independent original-source/reference-frame contract is
`artifacts/android-launcher/fidelity-desktop/desktop-contract.json`, explained in
`../desktop-behavior/README.md`. The original menu is 79,106 bytes, SHA-256
`9f2e48dba3ae8f08dcf7337bdf2b00444c9a32975c079a32bbe79f3cc8e2f35c`.

Observed desktop profile, row-major:

1. `PlayNow`, `InternetServices`, `Entertainment`
2. `Camera`, `Messaging`, `MediaPlayer`
3. `FileManager`, `Phonebook`, `MenuItem_SetTemporaryAlarm`
4. `Calls`, `Organizer`, `Settings`

These are original IDs, not user-facing replacement labels. Alarms and Contacts
are resolved through `MENU_TR_ALARMS_TXT` and `MENU_PHONEBOOK_TXT`, respectively.
Both selected and unselected icons remain actual `entry.icons()` declarations.
The main title follows original `name` resources rather than a synthetic Main
menu heading. Initial focus4 and modulo12 movement agree with TopmenuWFX and
the observed Messaging→Contacts→Organizer→Settings route. Fresh lifecycle focus
retention beyond that evidence is an explicit Android warm-navigation policy.

The observed profile selects PlayNow over its adjacent OperatorWebPage
alternative. For Calls it selects the `Calls` visual fallback declaration over
the unlabeled `DesktopCallListLink_Hook_Id`. Original pixels prove the Calls
visuals, not which runtime hook instance was active. The original source model
retains all14 declarations, locks and replacements; navigation never asserts it
recovered their runtime predicates. A different desktop declaration set is
rejected instead of being silently reinterpreted as this profile.

Submenu visibility has not been independently observed/recovered. This Android
projection preserves direct source order and all named original entries/inline
branches, including named debug declarations. Unpopulated dynamic hooks lacking
an original name and inline menu are omitted; no placeholder labels are made up.
This may include named firmware features unavailable on Android: activation must
remain UNRESOLVED unless explicitly integrated. The model makes no claim that
every named declaration was visible on an original handset.

Messaging declares two original Settings alternatives with the same original
label. The Android profile exposes `Messaging_Unified_Settings` (its actual
three tab branches) and omits the duplicate `Messaging_Settings` generic branch.
This is an explicit Android selection, not an observed firmware predicate.
Both declarations remain untouched in `OriginalMenu`; each selection decision is
inspectable. No arbitrary first-match resolution is used for duplicate IDs,
including the two `Menu_DataComSettings` occurrences. Menus are keyed by XML
occurrence path throughout navigation and Activity state.

Leaf HANDOFF allowlist: InternetServices, Camera, MediaPlayer, FileManager,
Phonebook, MenuItem_SetTemporaryAlarm, Calls, Msg_WriteNew, Msg_Inbox,
Msg_Email_WriteNew, Msg_Email_Inbox, Menu_CalendarMain, Application_Calculator_Id,
MenuItem_Clock_SetTime and MenuItem_Clock_SetDate. These require the recovered
single empty internal-link form. They are requests for explicit Android
integration, not proof that the original firmware behavior has been implemented.
The Activity must verify an Android handler exists. All other hooks remain
UNRESOLVED. In particular Organizer's original `Applications` refers to the
original Java application feature; it is not renamed into Android APPS.

Activity state is private version1 text using original generated XML paths and
numeric indices. Restoration checks each direct parent-child relationship,
original owning-entry path, profile index and saved focus before replacing any
live state. It preserves duplicate-ID occurrences and the Back stack. State
does not execute hooks or carry Android intents. An incompatible or invalid
saved state throws `IllegalArgumentException`; Activity may explicitly fall
back to standby. A changed firmware/menu profile should discard old state.

## Validation

Run from the repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/native-navigation/Test-NativeNavigation.ps1
```

The runner compiles with `javac --release 8 -Xlint:all`, writing class files and
the independently exported desktop-contract TSV only under a unique temporary
directory. It checks the bundled XML equals the original recovered
`research/offline-feature-inventory/menu-00.xml`, runs the existing complete
OriginalMenu tests on the asset, then navigation tests. No Android runtime,
device, service handoff or visual rendering is exercised by these host tests.

Confirmed 2026-12-11: OriginalMenuTest **34,764 assertions**;
NativeNavigationTest **3,404 checks**, including all12 contract identities,
original selected/normal icon references and title resources, all48 directional
targets,38 reachable original inline menus in original order, every reachable
navigation frame's Activity recreation and Back route, parent focus, explicit
APPS separation, unsupported hook identity, atomic invalid-state rejection,
duplicate-menu occurrence focus and warm standby restoration, and explicit
multi-child source ordering on a synthetic fixture. Four source
menus are intentionally outside the reachable profile: the root container,
root Edit Profiles and Hidden Elements branches, and duplicate generic
Messaging Settings. This is host navigation validation, not device fidelity
acceptance.
