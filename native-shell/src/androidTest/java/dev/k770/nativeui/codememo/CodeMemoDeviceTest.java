package dev.k770.nativeui.codememo;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.WindowManager;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import javax.crypto.SecretKey;

/** Platform-only device runner. All vault paths are synthetic; the fixed keystore alias is retained. */
@SuppressWarnings("try") // Expected-failure probes still close any unexpectedly returned secret-bearing resource.
public final class CodeMemoDeviceTest extends Instrumentation {
    private static final long TIMEOUT_MS = 60000;
    private final StringBuilder log = new StringBuilder();
    private int checks;
    private File fixtureRoot;
    private NativeLauncherActivity stage;
    private SonyCodeMemoApp app, restored;
    private GatedWrapper gated;
    private boolean hostPaused;
    private volatile CountDownLatch activityDestroyed;

    private interface Work { void run() throws Exception; }
    private interface Condition { boolean ready() throws Exception; }

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void callActivityOnCreate(Activity activity, Bundle state) {
        // Never allow a pre-existing task's saved module to probe the production vault before injection.
        // This runner deliberately tests module restore separately, not automatic host recreation.
        super.callActivityOnCreate(activity, activity instanceof NativeLauncherActivity ? null : state);
    }

    @Override public void callActivityOnDestroy(Activity activity) {
        super.callActivityOnDestroy(activity);
        if (activity == stage && activityDestroyed != null) activityDestroyed.countDown();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        boolean success = false;
        char[] original = new char[4], changed = new char[4];
        try {
            check(Looper.myLooper() != Looper.getMainLooper(), "runner and waits execute off the main thread");
            SecureRandom random = new SecureRandom();
            for (int i = 0; i < original.length; i++) original[i] = (char) ('0' + random.nextInt(10));
            System.arraycopy(original, 0, changed, 0, original.length);
            changed[0] = (char) ('0' + (original[0] - '0' + 1) % 10);
            fixtureRoot = Files.createTempDirectory(getTargetContext().getNoBackupFilesDir().toPath(),
                    "codememo-device-test-").toFile();
            Context fixture = isolatedContext("vault");
            AndroidCodeMemoStore store = new AndroidCodeMemoStore(fixture);
            wrapping(store);
            vaultRoundTrip(fixture, store, original, changed);
            corruption(fixture, store, changed);
            atomicFailure(fixture, store, changed);
            lifecycle(isolatedContext("lifecycle"), original);
            success = true;
        } catch (Throwable failure) {
            failure("test", failure);
        } finally {
            Arrays.fill(original, '\0');
            Arrays.fill(changed, '\0');
            try { cleanup(); }
            catch (Throwable failure) { success = false; failure("cleanup", failure); }
        }
        result.putInt("checks", checks);
        result.putString("stream", log.toString());
        finish(success ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }

    private void check(boolean value, String label) {
        if (!value) {
            log.append("FAIL assertion ").append(label).append('\n');
            throw new AssertionError(label);
        }
        checks++;
        log.append("PASS ").append(label).append('\n');
    }

    // Print locations and exception types, never messages, Bundle contents, keys or fixture text.
    private void failure(String phase, Throwable failure) {
        log.append("FAIL ").append(phase).append(' ').append(failure.getClass().getName()).append('\n');
        for (StackTraceElement frame : failure.getStackTrace()) log.append("  at ").append(frame).append('\n');
        Throwable cause = failure.getCause();
        if (cause != null && cause != failure) {
            log.append("CAUSE ").append(cause.getClass().getName()).append('\n');
            for (StackTraceElement frame : cause.getStackTrace()) log.append("  at ").append(frame).append('\n');
        }
    }

    private Context isolatedContext(String name) throws IOException {
        final File directory = new File(fixtureRoot, name);
        if (!directory.mkdir()) throw new IOException("Could not create fixture directory");
        return new ContextWrapper(getTargetContext()) {
            @Override public File getNoBackupFilesDir() { return directory; }
            @Override public Context getApplicationContext() { return this; }
        };
    }

    private static File vaultFile(Context context) {
        return new File(context.getNoBackupFilesDir(), "sony-codememo-v1.vault");
    }

    private static CodeMemoData syntheticData() {
        CodeMemoData data = new CodeMemoData();
        data.checkword = "Synthetic checkword".toCharArray();
        data.records.add(new CodeMemoData.Record("Synthetic name \u03a9".toCharArray(),
                "Synthetic code \u4e2d".toCharArray()));
        return data;
    }

    private void sameData(CodeMemoData expected, CodeMemoData actual) {
        boolean same = Arrays.equals(expected.checkword, actual.checkword)
                && expected.records.size() == actual.records.size();
        for (int i = 0; same && i < expected.records.size(); i++) {
            same = Arrays.equals(expected.records.get(i).name, actual.records.get(i).name)
                    && Arrays.equals(expected.records.get(i).code, actual.records.get(i).code);
        }
        check(same, "authenticated synthetic content round-trips exactly");
    }

    private void rejectedUnlock(CodeMemoVault vault, char[] passcode, AndroidCodeMemoStore store,
            String label) throws Exception {
        byte[] before = store.read();
        boolean rejected = false;
        try (CodeMemoVault.Opened ignored = vault.unlock(passcode)) { /* Must fail closed. */ }
        catch (CodeMemoVault.LockedException expected) { rejected = true; }
        check(rejected, label);
        check(Arrays.equals(before, store.read()), "rejected unlock preserves exact ciphertext");
        Arrays.fill(before, (byte) 0);
    }

    private void wrapping(AndroidCodeMemoStore store) throws Exception {
        byte[] input = new byte[64];
        new SecureRandom().nextBytes(input);
        byte[] first = store.wrap(input), second = store.wrap(input);
        check(Arrays.equals(input, store.unwrap(first)), "real AndroidKeyStore wrapper authenticates a round trip");
        check(!Arrays.equals(first, second), "repeated real device wrapping uses fresh nonces");
        Field aliasField = AndroidCodeMemoStore.class.getDeclaredField("ALIAS");
        aliasField.setAccessible(true);
        KeyStore keys = KeyStore.getInstance("AndroidKeyStore");
        keys.load(null);
        SecretKey key = (SecretKey) keys.getKey((String) aliasField.get(null), null);
        check(key != null && key.getEncoded() == null, "device wrapping key is non-exportable through getEncoded");
        first[first.length - 1] ^= 1;
        boolean rejected = false;
        try { store.unwrap(first); } catch (GeneralSecurityException expected) { rejected = true; }
        check(rejected, "real device wrapper rejects an altered authentication tag");
        check(!store.exists(), "wrapper-only operations do not create a vault file");
        Arrays.fill(input, (byte) 0);
        Arrays.fill(first, (byte) 0);
        Arrays.fill(second, (byte) 0);
    }

    private void vaultRoundTrip(Context context, AndroidCodeMemoStore store, char[] original,
            char[] changed) throws Exception {
        CodeMemoVault vault = new CodeMemoVault(store, store);
        try (CodeMemoData initial = syntheticData(); CodeMemoVault.Opened opened = vault.create(original, initial)) {
            sameData(initial, opened.data);
            check(vault.exists() && vaultFile(context).isFile(), "create commits only the isolated no-backup vault file");
            byte[] committed = store.read();
            boolean rejected = false;
            try (CodeMemoVault.Opened ignored = vault.create(changed, initial)) { /* No overwrite. */ }
            catch (IOException expected) { rejected = true; }
            check(rejected && Arrays.equals(committed, store.read()), "duplicate create cannot overwrite the vault");
            rejectedUnlock(vault, changed, store, "known-wrong passcode cannot authenticate");
            opened.data.records.add(new CodeMemoData.Record("Another synthetic name".toCharArray(),
                    "Another synthetic value".toCharArray()));
            opened.data.records.get(0).close();
            opened.data.records.set(0, new CodeMemoData.Record("Edited synthetic name".toCharArray(),
                    "Edited synthetic value".toCharArray()));
            vault.save(opened.session, opened.data);
            check(!Arrays.equals(committed, store.read()), "save commits new authenticated ciphertext");
            AndroidCodeMemoStore restarted = new AndroidCodeMemoStore(context);
            CodeMemoVault reopened = new CodeMemoVault(restarted, restarted);
            try (CodeMemoVault.Opened again = reopened.unlock(original)) { sameData(opened.data, again.data); }
            opened.data.records.remove(1).close();
            vault.save(opened.session, opened.data);
            try (CodeMemoVault.Session next = vault.changePasscode(opened.session, opened.data, changed)) {
                rejectedUnlock(reopened, original, store, "old passcode fails after passcode change");
                try (CodeMemoVault.Opened again = reopened.unlock(changed)) { sameData(opened.data, again.data); }
                byte[] afterChange = store.read();
                rejected = false;
                try (CodeMemoVault.Session ignored = vault.changePasscode(next, opened.data, new char[]{'1'})) { }
                catch (GeneralSecurityException expected) { rejected = true; }
                check(rejected && Arrays.equals(afterChange, store.read()), "invalid replacement passcode preserves ciphertext");
            }
            Arrays.fill(committed, (byte) 0);
        }
        try (CodeMemoVault.Opened opened = vault.unlock(changed)) {
            opened.session.close();
            byte[] before = store.read();
            boolean rejected = false;
            try { vault.save(opened.session, opened.data); }
            catch (GeneralSecurityException expected) { rejected = true; }
            check(rejected && Arrays.equals(before, store.read()), "closed authenticated session cannot save");
        }
        check(!new File(vaultFile(context).getPath() + ".pending").exists(), "successful atomic saves leave no pending file");
    }

    private void corruption(Context context, AndroidCodeMemoStore store, char[] passcode) throws Exception {
        CodeMemoVault vault = new CodeMemoVault(store, store);
        byte[] good = store.read();
        try {
            for (int offset : new int[]{0, 4, good.length - 1}) {
                byte[] damaged = good.clone();
                damaged[offset] ^= 1;
                store.write(damaged);
                rejectedUnlock(vault, passcode, store, "outer header, nonce or tag corruption fails closed");
            }
            store.write(Arrays.copyOf(good, 12));
            rejectedUnlock(vault, passcode, store, "truncated device envelope fails closed");
            byte[] inner = store.unwrap(good);
            try {
                // Re-wrap with a valid device tag to exercise the passcode envelope's own authentication.
                inner[inner.length - 1] ^= 1;
                store.write(store.wrap(inner));
                rejectedUnlock(vault, passcode, store, "inner authentication corruption fails closed despite valid device wrapping");
            } finally { Arrays.fill(inner, (byte) 0); }
            byte[] oversized = new byte[CodeMemoVault.MAX_BYTES + 1];
            Files.write(vaultFile(context).toPath(), oversized);
            boolean rejected = false;
            try (CodeMemoVault.Opened ignored = vault.unlock(passcode)) { }
            catch (IOException expected) { rejected = true; }
            check(rejected && Arrays.equals(oversized, Files.readAllBytes(vaultFile(context).toPath())),
                    "oversized on-disk input is refused without modifying its bytes");
        } finally {
            store.write(good);
            Arrays.fill(good, (byte) 0);
        }
        try (CodeMemoVault.Opened ignored = vault.unlock(passcode)) {
            check(true, "original synthetic ciphertext still opens after corruption fixtures are removed");
        }
    }

    private void atomicFailure(Context context, AndroidCodeMemoStore store, char[] passcode) throws Exception {
        AtomicCodeMemoFile failing = new AtomicCodeMemoFile(vaultFile(context), pending -> {
            throw new IOException("Injected pre-replace failure");
        });
        CodeMemoVault vault = new CodeMemoVault(failing, store);
        byte[] before = store.read();
        try (CodeMemoVault.Opened opened = vault.unlock(passcode)) {
            opened.data.records.add(new CodeMemoData.Record("Uncommitted synthetic name".toCharArray(),
                    "Uncommitted synthetic code".toCharArray()));
            boolean rejected = false;
            try { vault.save(opened.session, opened.data); } catch (IOException expected) { rejected = true; }
            check(rejected && Arrays.equals(before, store.read()), "injected atomic replacement failure preserves committed ciphertext");
            check(!new File(vaultFile(context).getPath() + ".pending").exists(), "failed atomic replacement removes only the synthetic pending file");
            rejected = false;
            try (CodeMemoVault.Session ignored = vault.changePasscode(opened.session, opened.data, passcode)) { }
            catch (IOException expected) { rejected = true; }
            check(rejected && Arrays.equals(before, store.read()), "failed passcode replacement preserves committed ciphertext");
        }
        try (CodeMemoVault.Opened ignored = new CodeMemoVault(store, store).unlock(passcode)) {
            check(true, "prior passcode still authenticates after failed atomic writes");
        }
        Arrays.fill(before, (byte) 0);
    }

    private static Object field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private static void setVault(SonyCodeMemoApp target, CodeMemoVault vault) throws Exception {
        Field field = SonyCodeMemoApp.class.getDeclaredField("vault");
        field.setAccessible(true);
        field.set(target, vault);
    }

    private void ui(Work work) throws Exception {
        final Throwable[] error = {null};
        runOnMainSync(() -> { try { work.run(); } catch (Throwable failure) { error[0] = failure; } });
        if (error[0] != null) throw new Exception("Main-thread test action failed", error[0]);
    }

    private void awaitUi(String label, Condition condition) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new AssertionError("Main-thread wait forbidden");
        long deadline = SystemClock.uptimeMillis() + TIMEOUT_MS;
        do {
            final boolean[] ready = {false};
            ui(() -> ready[0] = condition.ready());
            if (ready[0]) { check(true, label); return; }
            Thread.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        log.append("FAIL timeout ").append(label).append('\n');
        throw new AssertionError(label);
    }

    private void phase(String expected) throws Exception {
        awaitUi("native controller reached phase " + expected, () -> expected.equals(field(app, "screen")));
    }

    private static void type(SonyCodeMemoApp target, char[] text) {
        for (char value : text) target.key(0, value, 0);
    }

    private static void accept(SonyCodeMemoApp target) { target.key(SonyApp.LSK, 0, 0); }

    private static ExecutorService worker(SonyCodeMemoApp target) throws Exception {
        return (ExecutorService) field(target, "worker");
    }

    private void barrier(SonyCodeMemoApp target) throws Exception {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new AssertionError("Main-thread wait forbidden");
        worker(target).submit(() -> { }).get(TIMEOUT_MS, TimeUnit.MILLISECONDS);
        ui(() -> { }); // Flush callbacks posted by the finished worker job.
    }

    private void cleared(SonyCodeMemoApp target) throws Exception {
        check(field(target, "session") == null && field(target, "data") == null
                && field(target, "firstPass") == null && field(target, "draftName") == null
                && ((SonyEditor) field(target, "editor")).text.isEmpty(), "locked module retains no sensitive controller or editor references");
        check(target.save().isEmpty(), "module saves an empty Bundle");
    }

    private void lifecycle(Context fixture, char[] passcode) throws Exception {
        AndroidCodeMemoStore store = new AndroidCodeMemoStore(fixture);
        gated = new GatedWrapper(store);
        CodeMemoVault vault = new CodeMemoVault(store, gated);
        try (CodeMemoData initial = syntheticData(); CodeMemoVault.Opened ignored = vault.create(passcode, initial)) { }
        stage = (NativeLauncherActivity) startActivitySync(new Intent(getTargetContext(), NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        awaitUi("native host resources and modules attach", () -> stage.originalView != null && !stage.nativeApplications().isEmpty());
        ui(() -> {
            stage.home();
            for (SonyApp candidate : stage.nativeApplications()) if (candidate instanceof SonyCodeMemoApp) app = (SonyCodeMemoApp) candidate;
            check(app != null && field(app, "vault") == null, "host Code memo is uninitialized before isolated vault injection");
            setVault(app, vault); // Before open/resume can submit any storage work.
            stage.openSonyApp("Menu_CodeWallet", new Bundle());
            check(stage.activeApp() == app, "host opens the registered native Code memo module");
            check((stage.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0,
                    "native host sets FLAG_SECURE on Code memo entry");
        });
        phase("unlock");
        ui(() -> { type(app, passcode); accept(app); });
        phase("check");
        final Bundle[] saved = {null};
        final CodeMemoVault.Session[] previousSession = {null};
        final char[][] previousWord = {null}, previousDraft = {null};
        ui(() -> {
            saved[0] = app.save();
            check(saved[0].isEmpty(), "unlocked module never serializes sensitive state");
            Bundle hostState = new Bundle();
            callActivityOnSaveInstanceState(stage, hostState);
            check("codememo".equals(hostState.getString("sony-app"))
                    && hostState.getBundle("sony-state") != null && hostState.getBundle("sony-state").isEmpty(),
                    "host saved state identifies the module with an empty module Bundle");
            previousSession[0] = (CodeMemoVault.Session) field(app, "session");
            previousWord[0] = ((CodeMemoData) field(app, "data")).checkword;
            accept(app); // Checkword -> list -> new record -> code editor, including a sensitive draft.
            accept(app);
            type(app, "Synthetic draft name".toCharArray());
            accept(app);
            type(app, "Synthetic unfinished code".toCharArray());
            previousDraft[0] = (char[]) field(app, "draftName");
            check(previousDraft[0] != null && previousDraft[0].length > 0, "native editor holds an actual synthetic draft before pause");
            callActivityOnPause(stage);
            hostPaused = true;
            check("locked".equals(field(app, "screen")), "host pause immediately locks Code memo");
            cleared(app);
            check(allZero(previousWord[0]) && allZero(previousDraft[0]), "pause wipes referenced checkword and draft arrays");
            boolean closed = false;
            try (CodeMemoVault.Session ignored = previousSession[0].copy()) { }
            catch (GeneralSecurityException expected) { closed = true; }
            check(closed, "pause closes the live authenticated session");
            callActivityOnResume(stage);
            hostPaused = false;
        });
        phase("unlock");
        ui(() -> check(field(app, "data") == null && field(app, "session") == null, "resume requires fresh authentication"));

        // A fresh module receives the same empty Bundle and an injected vault before restore/resume.
        // This intentionally avoids Activity.recreate(), whose host restore would probe the production path.
        ui(() -> {
            restored = new SonyCodeMemoApp((SonyUi) field(stage, "sonyUi"));
            setVault(restored, vault);
            restored.restore(saved[0]);
            check("locked".equals(field(restored, "screen")), "fresh module restore starts locked");
            cleared(restored);
            restored.resume();
        });
        awaitUi("restored module requires authentication", () -> "unlock".equals(field(restored, "screen")));
        ui(() -> { cleared(restored); restored.destroy(); });
        check(worker(restored).awaitTermination(TIMEOUT_MS, TimeUnit.MILLISECONDS), "restored module worker terminates");

        // Pause while actual device unwrap is gated; release and drain off-main to detect stale resurrection.
        gated.arm();
        ui(() -> { type(app, passcode); accept(app); });
        check(gated.entered.await(TIMEOUT_MS, TimeUnit.MILLISECONDS), "unlock worker reaches bounded real-wrapper gate");
        final Object[] pending = {null};
        try {
            ui(() -> {
                pending[0] = field(app, "pending");
                check(pending[0] != null, "unlock is pending before pause cancellation");
                callActivityOnPause(stage);
                hostPaused = true;
            });
        } finally { gated.release.countDown(); }
        barrier(app);
        ui(() -> {
            check("locked".equals(field(app, "screen")), "cancelled worker completion cannot unlock the paused module");
            cleared(app);
            check(field(pending[0], "result") == null, "cancelled worker retains no plaintext result");
            callActivityOnResume(stage);
            hostPaused = false;
        });
        phase("unlock");
        ui(() -> {
            stage.home();
            check((stage.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) == 0,
                    "native host clears FLAG_SECURE after Code memo exit");
        });
    }

    private static boolean allZero(char[] value) {
        if (value == null) return false;
        for (char c : value) if (c != 0) return false;
        return true;
    }

    private static final class GatedWrapper implements CodeMemoVault.DeviceWrapper {
        final AndroidCodeMemoStore actual;
        volatile CountDownLatch entered, release;
        GatedWrapper(AndroidCodeMemoStore actual) { this.actual = actual; }
        void arm() { entered = new CountDownLatch(1); release = new CountDownLatch(1); }
        @Override public byte[] wrap(byte[] value) throws GeneralSecurityException, IOException { return actual.wrap(value); }
        @Override public byte[] unwrap(byte[] value) throws GeneralSecurityException, IOException {
            CountDownLatch signal = entered, permit = release;
            if (signal != null) {
                signal.countDown();
                try {
                    if (!permit.await(TIMEOUT_MS, TimeUnit.MILLISECONDS)) throw new GeneralSecurityException("Test gate timeout");
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new GeneralSecurityException("Test gate interrupted");
                }
            }
            return actual.unwrap(value);
        }
    }

    private void cleanup() throws Exception {
        if (gated != null && gated.release != null) gated.release.countDown();
        ui(() -> {
            if (restored != null) restored.destroy();
            if (app != null) app.destroy();
            if (stage != null && !stage.isDestroyed()) {
                if (hostPaused) { callActivityOnResume(stage); hostPaused = false; }
                stage.home();
                activityDestroyed = new CountDownLatch(1);
                stage.finish();
            }
        });
        if (app != null) check(worker(app).awaitTermination(TIMEOUT_MS, TimeUnit.MILLISECONDS), "native module worker terminates before fixture cleanup");
        if (restored != null) check(worker(restored).awaitTermination(TIMEOUT_MS, TimeUnit.MILLISECONDS), "fresh module worker is stopped before fixture cleanup");
        if (activityDestroyed != null) check(activityDestroyed.await(TIMEOUT_MS, TimeUnit.MILLISECONDS), "test host Activity is destroyed before fixture cleanup");
        if (fixtureRoot != null) {
            // Enumerate only known fixture directories/files. Never recurse into application data or touch aliases.
            for (String directory : new String[]{"vault", "lifecycle"}) {
                File child = new File(fixtureRoot, directory);
                for (String name : new String[]{"sony-codememo-v1.vault.pending", "sony-codememo-v1.vault"})
                    Files.deleteIfExists(new File(child, name).toPath());
                Files.deleteIfExists(child.toPath());
            }
            check(Files.deleteIfExists(fixtureRoot.toPath()), "only this run's isolated ciphertext fixtures are deleted; keystore alias is retained");
        }
    }
}
