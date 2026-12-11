# Code memo device instrumentation

`CodeMemoDeviceTest` is a plain `android.app.Instrumentation` runner using Java 8
and platform APIs only, with no AndroidX or JUnit dependency. It targets the native
shell, not the historical launcher prototype. Device execution belongs to the
parent/root agent; adding this source does not establish a device pass.

Runner component after root registers it in the test manifest:

```text
dev.k770.launcher.test/dev.k770.nativeui.codememo.CodeMemoDeviceTest
```

Required test-manifest entry (root owns this change):

```xml
<instrumentation android:name="dev.k770.nativeui.codememo.CodeMemoDeviceTest"
    android:targetPackage="dev.k770.launcher"/>
```

Build the native-shell app/test APKs with the repository's existing build script.
Run the component on the root-owned disposable test device after installation;
the result Bundle contains `checks` and a sanitized `stream`. `RESULT_OK` (`-1`)
means all assertions and cleanup completed, while `RESULT_CANCELED` (`0`) means
failure. This is a custom runner, so it does not emit JUnit test-count/status
events. No runner arguments are required.

## Isolation and cleanup

Each run creates a unique `codememo-device-test-*` directory under the target
app's `noBackupFilesDir`. A `ContextWrapper` overrides `getNoBackupFilesDir` and
`getApplicationContext`; the real `AndroidCodeMemoStore` writes its normal vault
filename under that fixture directory. The lifecycle module receives this vault
through reflection **before** its first `open` or `resume`. No test reads, writes,
renames, deletes, or snapshots the user's production vault file.
The runner supplies a null initial saved-state Bundle to `NativeLauncherActivity`
so a prior task's saved active module cannot automatically probe storage before
injection. This deliberately starts a fresh test host; it is not host-restore
coverage.

The production wrapper has a fixed AndroidKeyStore alias. Tests use the actual
wrapper and therefore reuse that app-UID alias, or create it if absent. They never
delete, replace, export, or reset the alias. This is path isolation, not keystore
namespace isolation; a newly generated alias remains after a first-ever run.
The non-exportability assertion checks `SecretKey.getEncoded() == null`, not
hardware backing or StrongBox. A missing-key scenario cannot be exercised safely
through this production wrapper and is intentionally omitted.

Cleanup releases the bounded worker gate, destroys test modules, waits for worker
termination and Activity destruction, then deletes only the known fixture vault,
pending file, and directories. No recursive app-data cleanup is used. A process
kill or cleanup failure can leave a synthetic fixture directory for root to
inspect; no recovery or production-file cleanup runs automatically.

Passcodes are generated synthetic four-digit arrays and wiped at the end. Vault
checkwords, names, and codes are explicit synthetic fixtures. Assertion output
contains labels only; failures include exception types and stack locations, not
exception messages or Bundle/plaintext/key contents. This runner takes no
screenshots or recordings.

## Assertions implemented

- Real AndroidKeyStore wrap/unwrap, randomized device-envelope output,
  non-exportable key metadata, and altered-tag rejection.
- Real atomic file create, duplicate-create refusal, known-wrong unlock with
  byte-for-byte ciphertext preservation, successful reopen using a fresh store
  instance, record add/edit/delete saves, and passcode change with old-code
  rejection and new-code authentication.
- Invalid replacement passcode and closed-session save rejection without writes.
- Device-envelope header, nonce, tag, and truncation corruption; inner-envelope
  authentication corruption under valid device wrapping; oversized on-disk input.
  Rejected opens preserve the exact damaged bytes. Original synthetic ciphertext
  is restored explicitly by the test and must authenticate again.
- Injected pre-rename atomic failure for save and passcode change, pending-file
  cleanup, byte-for-byte preservation, and successful prior-code authentication.
- Actual native host entry/exit sets/clears `FLAG_SECURE`. The registered
  `SonyCodeMemoApp` unlocks asynchronously using the real isolated store. Host
  save-state contains the module identity and an empty `sony-state` Bundle.
- Instrumentation-dispatched host pause immediately locks, wipes retained
  checkword/draft arrays, closes its authenticated session, clears editor and
  sensitive references, and requires authentication on resume.
- A fresh module restored from the empty Bundle starts locked and requires
  authentication. A deliberately gated real unwrap completed after host pause
  cannot resurrect a session, plaintext data, or a queued result.

All polling, gate waits, executor barriers, and termination waits run on the
instrumentation thread, with 60-second bounds. UI reads/actions run through
`runOnMainSync`. No readiness sleep or future wait blocks the main looper.

## Limits and compile check

This does not call `Activity.recreate()`: the host's automatic restore constructs
and resumes a fresh module before the test can inject its isolated vault. The
test covers the actual module restore contract and host saved-state/entry flags,
but **does not verify host FLAG_SECURE restoration after Activity recreation**.
Pause/resume callbacks are explicitly dispatched by instrumentation rather than
triggered by Android backgrounding. There is no process-death, Recents/screenshot
redaction, hardware-keyboard, physical-device, firmware-cipher, or visual-fidelity
claim. A fresh store instance is an object-reopen test, not a process restart.

The implementation is compiled with `javac --release 8` against the installed
API 35 `android.jar`, the existing compiled native-shell application classes,
and the five current production Code memo source files. This is an API/syntax
check only: AndroidKeyStore, native atomic moves, asynchronous UI execution, and
runtime assertions require the root-owned device run. The app's declared minimum
API is 26; API 35 compilation does not prove execution on either API level.
