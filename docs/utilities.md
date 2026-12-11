# Native Android utilities

These are platform Android activities, implemented in Java with no external
libraries or firmware assets. They use Android widgets and the configured input
method; they do not draw a software phone keypad. The activities are intended to
be nonexported, with minSdk 26, compileSdk 35, targetSdk 35 and Java 8 source
compatibility. They do not depend on the launcher's theme classes.

## Integration

Launch `dev.k770.launcher.ToolsActivity` with an explicit intent and the string
extra `tool`:

| Value | Screen |
| --- | --- |
| `notes` | Notes list and editor |
| `calculator` | Expression calculator |
| `stopwatch` | Stopwatch with laps |
| `converter` | Unit converter |
| `help` | Physical key guide |

Missing or unknown values open help. Launch
`dev.k770.launcher.FilesActivity` with an explicit intent, without extras. Both
activities use their own dark blue and green widget styling and handle system
insets. Android 13+ back dispatch is registered explicitly; older versions use
`onBackPressed()`.

## Physical controls

- D-pad moves focus or selects a list item. Centre / Enter activates a focused
  button or list item. Text editors use arrows for caret movement; Tab and
  Shift+Tab move between controls when supported by the keyboard.
- Focused controls have a green border; selected list rows have a green
  background/outline. The file browser also names the selected item below the
  list, so an action's target stays visible after moving focus away from it.
- Spinner choices and file action menus are native Android popups, navigable
  with Up / Down and Centre / Enter. Disabled file actions are dimmed or disabled
  in the action menu according to provider capability flags.
- Back navigates within Files before leaving the activity. In the notes editor,
  Back asks to Save, Discard or Keep editing. Home and device-specific softkey
  mappings belong to Android and the installed input method. T9/multi-tap is not
  implemented by these activities.

## Notes

Add, open, edit and save notes. Delete and Discard changes require confirmation.
Deleting removes the saved note and its open draft. An empty title becomes
`Untitled`; a wholly empty note cannot be saved. Titles accept up to 200
characters and note text up to 65,536 characters.

Saved notes use JSON in private `k770_tools` SharedPreferences, under `notes`.
Each note has a UUID `id`, `title` and `body`. Save/delete check the durable write
result and leave the editor open on failure. They merge against the latest saved
list to preserve unrelated changes from another activity instance. Unreadable
stored JSON is preserved and reported rather than silently overwritten.

One unfinished draft is saved on pause, including when leaving with Home, and is
reopened on the next Notes launch. Editor contents and list selection also
survive configuration changes. This is app-private storage, not encrypted
storage or a backup service; uninstalling or clearing app data removes notes.
The host application's backup policy applies.

## Calculator

Type an expression and press Enter, `=`, or Calculate. Insert last answer places
`ans` at the caret or replaces the selection. Expression and last successful
answer survive reopening; rotation also preserves the displayed result/error.

- Operators: `+ - * / % ^`, parentheses and unary signs. `%` is remainder;
  `^` is exponentiation and associates to the right. `-2^2` means `-(2^2)`.
- Decimal and scientific notation are accepted, with `.` as the decimal mark.
  Multiplication/division/minus Unicode glyphs are accepted as input too.
- Constants: `pi`, `e`, `ans`.
- Functions: `sqrt`, `abs`, `sin`, `cos`, `tan`, `log` (base 10), `ln`.
  Function arguments require parentheses. Trigonometry uses degrees.
- Implicit multiplication is not supported: use `2*pi`, not `2pi`.

The recursive-descent parser never invokes Java/script evaluation. It limits
input to 2,048 characters and recursion to 64 levels, rejects trailing input,
division/remainder by zero, unknown names, nonfinite results and invalid real
domains. It uses double precision and formats up to 13 significant scientific
digits or 12 decimal places. It is not a symbolic or financial calculator.

## Stopwatch

Start/Stop, record up to 100 laps with cumulative and split times, and Reset with
confirmation. `SystemClock.elapsedRealtime()` supplies elapsed time, including
device sleep. UI refresh callbacks run only while the activity is resumed;
timing does not depend on the number of refreshes.

Running/paused state survives rotation and reopening on the same boot. A saved
boot counter detects reboot and pauses at the last persisted duration instead
of applying timestamps from a previous boot. Laps survive rotation; laps are not
persisted after process death. This is not an alarm, background service or wake
lock, and a process killed without a final pause can lose the latest unsaved
interaction.

## Unit converter

Choose a category, value, source and destination, then Convert; Swap units also
converts. Rotation retains the current inputs and unit selections.

Categories are length, mass, temperature, area, volume, speed and data size.
Temperature conversion handles Celsius, Fahrenheit and Kelvin and rejects
values below absolute zero. Other categories accept nonnegative finite values.
Data sizes label decimal kB/MB/GB and binary KiB/MiB/GiB separately; volume
distinguishes US and imperial gallons. Conversion uses double precision, not
arbitrary precision. Value entry accepts up to 128 characters and a decimal dot.

## Files and provider behavior

Choose folder opens `ACTION_OPEN_DOCUMENT_TREE`; the returned read/write URI
grant is persisted with `takePersistableUriPermission` when supported. The last
tree URI is stored in private `k770_files` preferences. A temporary-only grant
produces a warning; access failures offer choosing the folder again. Folder
availability and protected-location restrictions are controlled by Android and
the document provider.

The browser uses `DocumentsContract` and `ContentResolver`, not AndroidX
`DocumentFile`, raw filesystem paths, legacy external-storage access, or broad
storage permissions. Child URIs are built within the selected tree. Folders
sort before files; names sort without regard to case. The visible breadcrumb,
Up folder and Back navigate only inside the selected root.

Centre / Open selected opens a folder or sends `ACTION_VIEW` for a file with its
MIME type, a read URI grant and `ClipData`. Actions provides:

- Create a folder or a new UTF-8 text document. Text entry is limited to 65,536
  characters; names are nonempty, at most 255 characters, and cannot contain
  slash, backslash, NUL or be `.` / `..`. Providers may apply further rules or
  adjust duplicate names. Existing document content is not overwritten here.
- Rename, where the provider advertises `FLAG_SUPPORTS_RENAME`.
- Delete, where supported, with explicit confirmation naming the target and
  warning that a folder's contents may also be removed. There is no app undo.
- Share a regular file using `ACTION_SEND`, `EXTRA_STREAM`, `ClipData` and a read
  URI grant. Directory sharing is not offered.

Folder creation uses `FLAG_DIR_SUPPORTS_CREATE`; provider flags are hints and a
provider may still refuse an operation. Virtual documents are identified and
direct users to their provider/system picker rather than trying to read an
unsupported representation. No handler for a file type, revoked grants,
unsupported operations, null cursors and provider failures are reported without
crashing the activity. Operations refresh the listing even after failure because
providers can partially complete a request. If creation succeeds but writing
text fails, the new document is deliberately left visible with a warning so the
user can inspect or remove it.

Directory queries and mutations run on a serial worker using application
context; independent file-picker MIME lookup uses a separate worker so a stalled
tree provider does not block the fallback. A retained session attaches to the replacement activity
after rotation, so a submitted create/rename/delete runs once. Stale query
results are discarded, and cancelled queries use `CancellationSignal`. Choosing
another folder remains possible while a query is loading. An already submitted
write is allowed to finish when the activity closes. A provider that reports
`EXTRA_LOADING` asks the user to Refresh; live change observation and automatic
cloud refresh are not implemented. A provider that ignores cancellation can
still delay the serial queue.

Rotation preserves the folder stack, selected row and an open create/rename
dialog's input. Delete confirmations are intentionally not restored. Process
recreation can restore a saved folder stack; a fresh launch starts at the saved
tree root. Unsubmitted dialog text is not durable across a completely fresh
launch. Provider operations cannot be made transactional or guaranteed durable
across process termination by this UI.

System file picker is always available as an `ACTION_OPEN_DOCUMENT` fallback.
It opens the chosen file in a handler app after resolving its MIME type off the
UI thread. A one-shot picked file does not create an additional persisted grant.

## Validation and integration checks

On 2026-12-11, both Java sources compiled successfully with `javac -encoding
UTF-8 -source 8 -target 8` against the installed API 35 `android.jar`. Only the
expected source-8 bootstrap and deprecated platform-API notes were emitted.
An isolated JVM harness passed 42 calculator-parser cases, covering precedence,
right-associative powers, unary signs, functions, degree trigonometry, Unicode
operators, scientific notation, malformed input, zero divisors, domain errors,
overflow and input/depth bounds. The harness and class outputs stayed in the
system temporary directory.

These checks do not establish device behavior. The root integration build and
device test should cover D-pad traversal, native IME entry, rotation while
editing/timing/loading/writing, font scaling and system insets, plus a real SAF
provider's create/open/rename/share/delete, read-only/revoked access, picker
cancellation and missing handler behavior. No device or provider test was run
by the utility implementation sub-agent.
