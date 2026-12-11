package dev.k770.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Instrumentation;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.KeyEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * Dependency-free activity/provider integration runner for a disposable device.
 * Invoke: adb shell am instrument -w
 * dev.k770.launcher.test/dev.k770.launcher.FilesProviderSmokeTest
 *
 * Reflects only at FilesActivity's UI boundary (picker result, editor/action
 * entry points and UI state). The real BrowserSession worker, resolver, provider,
 * dialog listeners and rendering execute. No production mutation is mocked.
 * Tree injection plus a fixture-issued temporary grant does NOT exercise the
 * real system picker, persisted permissions, third-party viewers or sharing apps.
 */
public final class FilesProviderSmokeTest extends Instrumentation {
    private static final String BODY = "Bun\u0103, fi\u0219ier! \u03bb \ud83d\udcf1\nsecond line\n";
    private static final long TIMEOUT_MS = 10000;
    private static final String LIMITATIONS = "Fixture tree result and temporary grant; no real system picker, "
            + "persisted-grant/reboot, third-party viewer/share or cloud provider durability.";
    private final StringBuilder log = new StringBuilder();
    private int checks;
    private FilesActivity activity;
    private ContentResolver resolver;
    private SharedPreferences prefs;
    private String previousTree;
    private boolean prefsPrepared;

    private interface Checked { void run() throws Exception; }
    private interface Condition { boolean ready() throws Exception; }

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void onStart() {
        Throwable failure = null;
        try { exercise(); }
        catch (Throwable ex) { failure = ex; }
        finally {
            try { cleanup(); }
            catch (Throwable ex) { if (failure == null) failure = ex; else failure.addSuppressed(ex); }
        }
        Bundle result = new Bundle();
        result.putInt("passed", checks);
        result.putString("limitations", LIMITATIONS);
        result.putString("stream", (failure == null ? "PASS " + checks + " Files/SAF checks\n"
                : "FAIL after " + checks + " passed Files/SAF checks\n") + log
                + (failure == null ? "" : android.util.Log.getStackTraceString(failure))
                + "LIMITATIONS: " + LIMITATIONS + "\n");
        finish(failure == null ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }

    private void exercise() throws Exception {
        resolver = getTargetContext().getContentResolver();
        // Avoid even querying a real previously selected folder; restore this preference afterwards.
        prefs = getTargetContext().getSharedPreferences("k770_files", Activity.MODE_PRIVATE);
        previousTree = prefs.getString("tree", null);
        check(prefs.edit().remove("tree").commit(), "temporarily detach any pre-existing folder preference");
        prefsPrepared = true;
        control("reset", null);
        PackageInfo target = getTargetContext().getPackageManager().getPackageInfo(
                getTargetContext().getPackageName(), PackageManager.GET_PROVIDERS);
        boolean productionProvider = false;
        if (target.providers != null) for (ProviderInfo p : target.providers)
            productionProvider |= FixtureDocumentsProvider.AUTHORITY.equals(p.authority);
        check(!productionProvider, "fixture authority is absent from the production APK");

        activity = (FilesActivity) startActivitySync(new Intent(getTargetContext(), FilesActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        waitForIdleSync();
        check(names().isEmpty() && text("breadcrumb").contains("Choose a folder"), "file browser starts without a real folder");
        // Use the current private request constant, rather than coupling to its numeric value.
        final int request = ((Integer) field(FilesActivity.class, null, "PICK_TREE"));
        ui(() -> activity.onActivityResult(request, Activity.RESULT_CANCELED,
                new Intent().setData(FixtureDocumentsProvider.TREE)));
        ui(() -> activity.onActivityResult(request, Activity.RESULT_OK, new Intent().setData(Uri.parse("file:///unused"))));
        check(names().isEmpty() && text("breadcrumb").contains("Choose a folder"), "canceled and unsupported picker results leave browser unchanged");

        ui(() -> activity.onActivityResult(request, Activity.RESULT_OK,
                new Intent().setData(FixtureDocumentsProvider.TREE).addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION)));
        settled();
        check(names().equals(Arrays.asList("Alpha folder", "Read only", "hello.txt", "virtual.bin")),
                "actual folder query renders directories first, with sorted display names");
        check(text("status").contains("temporary access only"), "injected non-persistable grant displays temporary-access warning");

        select("Alpha folder"); click("open"); settled();
        check(names().equals(Arrays.asList("nested.txt")) && text("breadcrumb").contains("Fixture / Alpha folder"),
                "Open selected navigates into the selected directory");
        check(enabled("up"), "Up folder is enabled inside a subdirectory");
        click("up"); settled();
        check(names().contains("hello.txt") && !enabled("up"), "Up returns to the fixture root and cannot escape it");

        select("Read only"); click("open"); settled();
        select("locked.txt"); click("actions");
        check(!menuEnabled("New text document") && !menuEnabled("New folder"), "read-only directory disables both create actions");
        check(!menuEnabled("Rename selected") && !menuEnabled("Delete selected"), "read-only document disables rename and delete actions");
        sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); waitForIdleSync();
        ui(() -> activity.onBackPressed()); settled();
        check(names().contains("Alpha folder"), "Back navigates up from a read-only directory");

        int creates = stats().getInt("creates");
        beginEditor("text", null);
        ui(() -> {
            ((EditText) field(activity, "nameInput")).setText("bad/name");
            ((AlertDialog) field(activity, "editor")).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
        check(readUi(() -> ((AlertDialog) field(activity, "editor")).isShowing()
                && ((EditText) field(activity, "nameInput")).getError() != null)
                && stats().getInt("creates") == creates, "invalid document name stays in editor without provider mutation");
        submitEditor("created-utf8.txt", BODY); settled();
        Uri created = document("root", "created-utf8.txt");
        check(names().contains("created-utf8.txt") && created != null && BODY.equals(read(created)),
                "text dialog creates a document through SAF and writes exact UTF-8 bytes");
        check(text("status").contains("Created"), "successful creation is reported after refresh");

        beginEditor("folder", null); submitEditor("Created folder", null); settled();
        select("Created folder"); click("open"); settled();
        check(names().isEmpty() && text("status").contains("Folder is empty"), "new folder is navigable and renders its empty state");
        beginEditor("text", null); submitEditor("inside.txt", "inside newly created folder\n"); settled();
        check(names().equals(Arrays.asList("inside.txt")), "new text is created in the currently navigated folder");
        click("up"); settled();
        check(document("root", "inside.txt") == null, "nested creation does not leak into tree root");

        select("created-utf8.txt");
        Intent view = intercept(() -> clickOnMain("open"), null);
        check(view != null && Intent.ACTION_VIEW.equals(view.getAction()) && created.equals(view.getData())
                && "text/plain".equals(view.getType()), "Open selected builds the document VIEW intent");
        check(readGrant(view, created), "VIEW includes ClipData and read-only URI grant");
        Intent chooser = intercept(() -> invoke("shareSelected"), null);
        Intent send = chooser == null ? null : chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        check(chooser != null && Intent.ACTION_CHOOSER.equals(chooser.getAction()) && send != null
                && Intent.ACTION_SEND.equals(send.getAction()) && "text/plain".equals(send.getType())
                && created.equals(send.getParcelableExtra(Intent.EXTRA_STREAM)), "Share selected builds a chooser with the selected document");
        check(send != null && readGrant(send, created), "share payload includes ClipData and read-only URI grant");
        for (String fault : new String[]{"missing", "denied", "invalid"}) {
            check(intercept(() -> clickOnMain("open"), fault) != null && !activity.isFinishing(),
                    "Open selected handles " + fault + " viewer launch");
            check(intercept(() -> invoke("shareSelected"), fault) != null && !activity.isFinishing(),
                    "Share selected handles " + fault + " chooser launch");
        }
        click("refresh"); settled();
        check(names().contains("created-utf8.txt"), "browser remains usable after open/share launch errors");
        select("virtual.bin");
        check(intercept(() -> clickOnMain("open"), null) == null, "virtual document does not launch a raw VIEW intent");
        check(intercept(() -> invoke("shareSelected"), null) == null, "virtual document does not launch a raw share intent");

        select("created-utf8.txt"); beginEditor("rename", selectedEntry());
        submitEditor("renamed.txt", null); settled();
        check(names().contains("renamed.txt") && !names().contains("created-utf8.txt")
                && BODY.equals(read(document("root", "renamed.txt"))), "rename updates actual listing while preserving file bytes");
        configure("rejectRenames"); select("renamed.txt");
        int renames = stats().getInt("renames");
        beginEditor("rename", selectedEntry()); submitEditor("must-not-exist.txt", null); settled();
        check(stats().getInt("renames") == renames + 1 && names().contains("renamed.txt")
                && !names().contains("must-not-exist.txt") && text("status").contains("does not support"),
                "rejected rename reaches provider, preserves original and reports failure");
        configure();

        int deletes = stats().getInt("deletes");
        select("renamed.txt"); deleteConfirmation(false); settled();
        check(stats().getInt("deletes") == deletes && names().contains("renamed.txt"), "canceling delete confirmation never calls the provider");
        configure("rejectDeletes"); select("renamed.txt"); deleteConfirmation(true); settled();
        check(stats().getInt("deletes") == deletes + 1 && names().contains("renamed.txt")
                && text("status").contains("does not support"), "rejected delete retains document and reports provider failure");
        configure(); select("renamed.txt"); deleteConfirmation(true); settled();
        check(!names().contains("renamed.txt") && document("root", "renamed.txt") == null
                && text("status").contains("Deleted"), "confirmed deletion removes the actual fixture document");
        select("Created folder"); deleteConfirmation(true); settled();
        check(!names().contains("Created folder") && document("root", "Created folder") == null,
                "confirmed directory deletion removes its nested fixture content");

        configure("rejectCreates"); creates = stats().getInt("creates");
        beginEditor("text", null); submitEditor("creation-rejected.txt", BODY); settled();
        check(stats().getInt("creates") == creates + 1 && !names().contains("creation-rejected.txt")
                && text("status").contains("does not support"), "rejected creation does not invent an entry and reports failure");
        configure("rejectWrites"); deletes = stats().getInt("deletes");
        beginEditor("text", null); submitEditor("write-rejected.txt", BODY); settled();
        Uri partial = document("root", "write-rejected.txt");
        check(partial != null && names().contains("write-rejected.txt") && "".equals(read(partial))
                && stats().getInt("deletes") == deletes && text("status").contains("text could not be written"),
                "failed write leaves the created artifact visible and does not silently delete it");
        configure(); beginEditor("text", null); submitEditor("write-recovered.txt", BODY); settled();
        check(BODY.equals(read(document("root", "write-recovered.txt"))), "creation recovers after a provider write failure");

        configure("failQueries"); click("refresh"); settled();
        check(names().isEmpty() && text("status").contains("access was denied") && enabled("choose"),
                "failed folder query clears stale rows and leaves folder recovery available");
        configure(); click("refresh"); settled();
        check(names().contains("hello.txt") && names().contains("write-recovered.txt"), "Refresh recovers the real listing after query access returns");

        transferChecks();

        select("Alpha folder"); click("open"); settled();
        // Transfers intentionally retain completed and failed destinations in this folder.
        List<String> expectedAfterTransfers = Arrays.asList("cancel-transfer.txt", "copied.txt",
                "corrupt-transfer.txt", "delete-refused.txt", "failed-transfer.txt", "large-copy.bin",
                "moved.txt", "nested.txt");
        check(names().equals(expectedAfterTransfers), "exact transfer fixture listing is present before recreation");
        ActivityMonitor recreate = addMonitor(FilesActivity.class.getName(), null, false);
        try {
            ui(() -> activity.recreate());
            Activity replacement = waitForMonitorWithTimeout(recreate, TIMEOUT_MS);
            check(replacement instanceof FilesActivity, "file browser recreates inside fixture subdirectory");
            activity = (FilesActivity) replacement; waitForIdleSync(); settled();
            check(names().equals(expectedAfterTransfers) && text("breadcrumb").contains("Fixture / Alpha folder") && enabled("up"),
                    "directory path, entries and Up action survive activity recreation");
        } finally { removeMonitor(recreate); }
    }

    private void transferChecks() throws Exception {
        control("makeLarge", null); click("refresh"); settled();
        select("large.bin"); ui(() -> invoke("rememberFile", false));
        select("Alpha folder"); click("open"); settled();
        beginEditor("paste", null); submitEditor("large-copy.bin", null); settled();
        check(readBytes(document("n1", "large-copy.bin")).length == 200003
                && Arrays.equals(readBytes(document("root", "large.bin")), readBytes(document("n1", "large-copy.bin"))),
                "multi-buffer Copy preserves all 200003 binary bytes");
        click("up"); settled();
        select("hello.txt"); ui(() -> invoke("rememberFile", false));
        select("Alpha folder"); click("open"); settled();
        beginEditor("paste", null); submitEditor("copied.txt", null); settled();
        Uri copy = document("n1", "copied.txt");
        check(copy != null && "hello fixture\n".equals(read(copy)), "Copy/Paste writes exact file bytes to the navigated destination");
        check(document("root", "hello.txt") != null && text("status").contains("Source kept"), "Copy preserves the original and reports completion");
        int creates = stats().getInt("creates");
        beginEditor("paste", null); submitEditor("copied.txt", null); settled();
        check(stats().getInt("creates") == creates && "hello fixture\n".equals(read(copy)), "Paste refuses an existing name without overwriting its bytes");
        click("up"); settled();

        select("hello.txt"); ui(() -> invoke("rememberFile", true));
        select("Alpha folder"); click("open"); settled();
        beginEditor("paste", null); submitEditor("moved.txt", null); settled();
        Uri moved = document("n1", "moved.txt");
        check(moved != null && "hello fixture\n".equals(read(moved)) && document("root", "hello.txt") == null
                && text("status").contains("Moved"), "Cut/Paste verifies destination bytes before deleting the original");
        click("up"); settled();

        select("write-recovered.txt"); ui(() -> invoke("rememberFile", true));
        select("Alpha folder"); click("open"); settled();
        configure("rejectWrites"); int deletes = stats().getInt("deletes");
        beginEditor("paste", null); submitEditor("failed-transfer.txt", null); settled();
        check(document("root", "write-recovered.txt") != null && BODY.equals(read(document("root", "write-recovered.txt")))
                && stats().getInt("deletes") == deletes && text("status").contains("Source untouched"),
                "failed Cut destination write retains the complete source and never requests deletion");
        configure(); click("up"); settled();

        select("write-recovered.txt"); ui(() -> invoke("rememberFile", true));
        select("Alpha folder"); click("open"); settled();
        configure("rejectDeletes");
        beginEditor("paste", null); submitEditor("delete-refused.txt", null); settled();
        check(BODY.equals(read(document("n1", "delete-refused.txt"))) && BODY.equals(read(document("root", "write-recovered.txt")))
                && text("status").contains("deletion was not confirmed"),
                "rejected Cut source deletion preserves both copies and reports the uncertain result");
        configure(); click("up"); settled();

        select("write-recovered.txt"); ui(() -> invoke("rememberFile", true));
        select("Alpha folder"); click("open"); settled();
        configure("corruptCreatedWrites"); deletes = stats().getInt("deletes");
        beginEditor("paste", null); submitEditor("corrupt-transfer.txt", null); settled();
        check(BODY.equals(read(document("root", "write-recovered.txt"))) && stats().getInt("deletes") == deletes
                && text("status").contains("destination byte verification failed"),
                "Cut refuses to delete the source when a provider corrupts accepted destination bytes");
        configure(); click("up"); settled();

        select("write-recovered.txt"); ui(() -> invoke("rememberFile", true));
        select("Alpha folder"); click("open"); settled();
        deletes = stats().getInt("deletes"); configure("blockReadback");
        beginEditor("paste", null); submitEditor("cancel-transfer.txt", null);
        await("destination readback barrier", () -> stats().getBoolean("readbackWaiting"));
        ActivityMonitor recreate = addMonitor(FilesActivity.class.getName(), null, false);
        try {
            ui(() -> activity.recreate());
            Activity replacement = waitForMonitorWithTimeout(recreate, TIMEOUT_MS);
            check(replacement instanceof FilesActivity, "file browser recreates during blocked transfer verification");
            activity = (FilesActivity) replacement; waitForIdleSync();
            check(text("actions").contains("Cancel transfer") && stats().getBoolean("readbackWaiting"),
                    "in-flight transfer and cancellation control survive recreation without restarting the operation");
        } finally { removeMonitor(recreate); }
        click("actions"); control("releaseReadback", null);
        settled();
        check(BODY.equals(read(document("root", "write-recovered.txt"))) && stats().getInt("deletes") == deletes
                && text("status").toLowerCase(java.util.Locale.ROOT).contains("cancel"),
                "Cancel during blocked readback preserves the source and avoids deletion");
        configure();
        click("up"); settled();
    }

    private void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks++; log.append("PASS ").append(name).append('\n');
    }

    private Bundle control(String command, Bundle settings) {
        Bundle result = resolver.call(Uri.parse("content://" + FixtureDocumentsProvider.AUTHORITY + "/fixture-control"),
                FixtureDocumentsProvider.CONTROL, command, settings);
        if (result == null) throw new AssertionError("Fixture returned no control result");
        return result;
    }
    private Bundle stats() { return control("stats", null); }
    private void configure(String... enabled) {
        Bundle settings = new Bundle();
        for (String key : enabled) settings.putBoolean(key, true);
        control("configure", settings);
    }

    private void await(String description, Condition condition) throws Exception {
        long end = SystemClock.uptimeMillis() + TIMEOUT_MS;
        do {
            if (condition.ready()) return;
            SystemClock.sleep(25);
        } while (SystemClock.uptimeMillis() < end);
        throw new AssertionError("Timed out waiting for " + description);
    }
    private void settled() throws Exception {
        await("FilesActivity worker and UI", () -> readUi(() -> {
            Object session = field(activity, "session");
            return !(Boolean) field(session, "loading") && !(Boolean) field(session, "mutating");
        }));
        waitForIdleSync();
    }
    private void ui(Checked action) throws Exception {
        final Throwable[] error = {null};
        runOnMainSync(() -> { try { action.run(); } catch (Throwable ex) { error[0] = ex; } });
        if (error[0] instanceof Error) throw (Error) error[0];
        if (error[0] instanceof Exception) throw (Exception) error[0];
        if (error[0] != null) throw new AssertionError(error[0]);
    }
    @SuppressWarnings("unchecked") private <T> T readUi(Callable<T> read) throws Exception {
        Object[] result = {null}; ui(() -> result[0] = read.call()); return (T) result[0];
    }
    private static Object field(Object owner, String name) throws Exception { return field(owner.getClass(), owner, name); }
    private static Object field(Class<?> type, Object owner, String name) throws Exception {
        Field f = type.getDeclaredField(name); f.setAccessible(true); return f.get(owner);
    }
    private Object invoke(String name, Object... args) throws Exception {
        for (Method method : FilesActivity.class.getDeclaredMethods()) if (method.getName().equals(name)) {
            method.setAccessible(true);
            try { return method.invoke(activity, args); }
            catch (InvocationTargetException ex) {
                Throwable cause = ex.getCause();
                if (cause instanceof Exception) throw (Exception) cause;
                if (cause instanceof Error) throw (Error) cause;
                throw ex;
            }
        }
        throw new NoSuchMethodException("FilesActivity." + name);
    }
    private List<String> names() throws Exception {
        return readUi(() -> {
            ListView list = (ListView) field(activity, "list");
            List<String> result = new ArrayList<>();
            for (int i = 0; i < list.getAdapter().getCount(); i++)
                result.add((String) field(list.getAdapter().getItem(i), "name"));
            return result;
        });
    }
    private String text(String name) throws Exception { return readUi(() -> ((TextView) field(activity, name)).getText().toString()); }
    private boolean enabled(String name) throws Exception { return readUi(() -> ((View) field(activity, name)).isEnabled()); }
    private void clickOnMain(String name) throws Exception {
        Button button = (Button) field(activity, name);
        if (!button.isEnabled()) throw new AssertionError("Disabled UI action: " + name);
        button.performClick();
    }
    private void click(String name) throws Exception { ui(() -> clickOnMain(name)); }
    private void select(String name) throws Exception {
        ui(() -> {
            ListView list = (ListView) field(activity, "list");
            for (int i = 0; i < list.getAdapter().getCount(); i++) {
                if (!name.equals(field(list.getAdapter().getItem(i), "name"))) continue;
                list.setSelection(i);
                // Use the activity's actual selection-only long-click listener; don't replace session state.
                list.getOnItemLongClickListener().onItemLongClick(list, null, i, list.getAdapter().getItemId(i));
                return;
            }
            throw new AssertionError("Missing UI entry: " + name);
        });
    }
    private Object selectedEntry() throws Exception { return readUi(() -> invoke("selectedEntry")); }
    private void beginEditor(String action, Object entry) throws Exception {
        ui(() -> invoke("editOperation", action, entry, null, null));
    }
    private void submitEditor(String name, String body) throws Exception {
        ui(() -> {
            ((EditText) field(activity, "nameInput")).setText(name);
            if (body != null) ((EditText) field(activity, "textInput")).setText(body);
            AlertDialog dialog = (AlertDialog) field(activity, "editor");
            if (!dialog.isShowing()) throw new AssertionError("Expected a visible document editor");
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        });
    }

    private AccessibilityNodeInfo findNode(AccessibilityNodeInfo root, String text, boolean exact) {
        if (root == null) return null;
        CharSequence value = root.getText();
        if (value != null && (exact ? text.equalsIgnoreCase(value.toString()) : value.toString().startsWith(text)))
            return AccessibilityNodeInfo.obtain(root);
        for (int i = 0; i < root.getChildCount(); i++) {
            AccessibilityNodeInfo child = root.getChild(i);
            if (child == null) continue;
            AccessibilityNodeInfo found;
            try { found = findNode(child, text, exact); } finally { child.recycle(); }
            if (found != null) return found;
        }
        return null;
    }
    private AccessibilityNodeInfo node(String text, boolean exact) {
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
        if (root == null) return null;
        try { return findNode(root, text, exact); } finally { root.recycle(); }
    }
    private boolean menuEnabled(String prefix) throws Exception {
        await("action menu item " + prefix, () -> {
            AccessibilityNodeInfo found = node(prefix, false);
            if (found == null) return false;
            found.recycle(); return true;
        });
        AccessibilityNodeInfo item = node(prefix, false);
        if (item == null) throw new AssertionError("Action menu disappeared: " + prefix);
        while (item != null) {
            boolean enabled = item.isEnabled();
            AccessibilityNodeInfo parent = item.getParent(); item.recycle();
            if (!enabled) { if (parent != null) parent.recycle(); return false; }
            item = parent;
        }
        return true;
    }
    private void deleteConfirmation(boolean accept) throws Exception {
        ui(() -> invoke("confirmDelete"));
        String button = accept ? "Delete" : "Cancel";
        await("delete confirmation " + button, () -> {
            AccessibilityNodeInfo node = node(button, true);
            if (node == null) return false;
            try { return node.performAction(AccessibilityNodeInfo.ACTION_CLICK); } finally { node.recycle(); }
        });
        waitForIdleSync();
    }

    private Intent intercept(Checked action, String fault) throws Exception {
        final Intent[] captured = {null};
        ActivityMonitor monitor = new ActivityMonitor() {
            @Override public ActivityResult onStartActivity(Intent intent) {
                if (!Intent.ACTION_VIEW.equals(intent.getAction()) && !Intent.ACTION_CHOOSER.equals(intent.getAction()))
                    throw new AssertionError("Unexpected external activity intent: " + intent.getAction());
                captured[0] = new Intent(intent);
                if ("missing".equals(fault)) throw new ActivityNotFoundException("Fixture viewer/chooser unavailable");
                if ("denied".equals(fault)) throw new SecurityException("Fixture viewer/chooser denied");
                if ("invalid".equals(fault)) throw new IllegalArgumentException("Fixture viewer/chooser invalid");
                return new ActivityResult(Activity.RESULT_CANCELED, null);
            }
        };
        addMonitor(monitor);
        try { ui(action); } finally { removeMonitor(monitor); }
        return captured[0];
    }
    private boolean readGrant(Intent intent, Uri uri) {
        return (intent.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0
                && (intent.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == 0
                && intent.getClipData() != null && intent.getClipData().getItemCount() == 1
                && uri.equals(intent.getClipData().getItemAt(0).getUri());
    }
    private Uri document(String parent, String name) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(FixtureDocumentsProvider.TREE, parent);
        try (Cursor cursor = resolver.query(children, new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cursor == null) throw new AssertionError("No fixture verification cursor");
            while (cursor.moveToNext()) if (name.equals(cursor.getString(1)))
                return DocumentsContract.buildDocumentUriUsingTree(FixtureDocumentsProvider.TREE, cursor.getString(0));
        }
        return null;
    }
    private String read(Uri uri) throws Exception {
        if (uri == null) throw new AssertionError("Missing fixture document for byte verification");
        try (InputStream stream = resolver.openInputStream(uri); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
            if (stream == null) throw new AssertionError("No fixture input stream");
            byte[] buffer = new byte[1024]; int count;
            while ((count = stream.read(buffer)) != -1) bytes.write(buffer, 0, count);
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }
    private byte[] readBytes(Uri uri) throws Exception {
        if (uri == null) throw new AssertionError("Missing fixture binary document");
        try (InputStream input = resolver.openInputStream(uri);
             ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            if (input == null) throw new AssertionError("Missing fixture binary stream");
            byte[] buffer = new byte[4096]; int count;
            while ((count = input.read(buffer)) != -1) data.write(buffer, 0, count);
            return data.toByteArray();
        }
    }
    private void cleanup() throws Exception {
        Throwable problem = null;
        if (activity != null) {
            try { ui(() -> activity.finish()); waitForIdleSync(); } catch (Throwable ex) { problem = ex; }
        }
        try { if (resolver != null) control("cleanup", null); }
        catch (Throwable ex) { if (problem == null) problem = ex; else problem.addSuppressed(ex); }
        if (prefsPrepared) {
            SharedPreferences.Editor restore = prefs.edit();
            if (previousTree == null) restore.remove("tree"); else restore.putString("tree", previousTree);
            if (!restore.commit()) {
                AssertionError ex = new AssertionError("Could not restore pre-test tree preference");
                if (problem == null) problem = ex; else problem.addSuppressed(ex);
            }
        }
        if (problem instanceof Exception) throw (Exception) problem;
        if (problem != null) throw new AssertionError("Fixture cleanup failed", problem);
    }
}
