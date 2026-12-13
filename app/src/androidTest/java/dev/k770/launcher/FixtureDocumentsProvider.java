package dev.k770.launcher;

import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.provider.DocumentsProvider;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Disposable SAF fixture, registered exclusively in the test APK. Document IDs
 * are opaque keys, never caller supplied paths; every byte lives below one
 * dedicated directory in this provider's private cache. No external storage.
 */
public final class FixtureDocumentsProvider extends DocumentsProvider {
    public static final String AUTHORITY = "dev.k770.launcher.test.documents";
    static final String CONTROL = "fixture.control";
    static final String TARGET = "dev.k770.launcher";
    static final Uri TREE = DocumentsContract.buildTreeDocumentUri(AUTHORITY, "root");
    private static final String[] DOCUMENT_COLUMNS = {Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS,
            Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED};
    private static final String[] ROOT_COLUMNS = {Root.COLUMN_ROOT_ID, Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE, Root.COLUMN_FLAGS, Root.COLUMN_MIME_TYPES};
    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private File data;
    private int serial, creates, writes, renames, deletes;
    private boolean readOnly, rejectWrites, rejectDeletes, rejectRenames, rejectCreates, failQueries;
    private boolean corruptCreatedWrites;
    private volatile CountDownLatch readbackEntered, readbackRelease;

    private static final class Node {
        final String id, parent, mime;
        final File file;
        final boolean locked, virtual;
        String name;
        boolean corrupted;
        Node(String id, String parent, String name, String mime, File file, boolean locked, boolean virtual) {
            this.id = id; this.parent = parent; this.name = name; this.mime = mime;
            this.file = file; this.locked = locked; this.virtual = virtual;
        }
        boolean directory() { return Document.MIME_TYPE_DIR.equals(mime); }
    }

    @Override public boolean onCreate() {
        data = new File(getContext().getCacheDir(), "files-provider-smoke");
        return true;
    }

    /** ContentProvider.call is not a read/write URI operation: explicitly restrict this test hook. */
    @Override public synchronized Bundle call(String method, String arg, Bundle extras) {
        if (!CONTROL.equals(method)) return super.call(method, arg, extras);
        String[] packages = getContext().getPackageManager().getPackagesForUid(Binder.getCallingUid());
        boolean allowed = Binder.getCallingUid() == android.os.Process.myUid();
        if (packages != null) for (String name : packages)
            allowed |= TARGET.equals(name) || getContext().getPackageName().equals(name);
        if (!allowed) throw new SecurityException("Fixture control is for the test and target APKs only");
        long identity = Binder.clearCallingIdentity();
        try {
            if ("reset".equals(arg)) {
                getContext().revokeUriPermission(TREE, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                reset();
                getContext().grantUriPermission(TARGET, TREE, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                        | (extras!=null&&extras.getBoolean("testTree")?Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION:0));
            } else if ("cleanup".equals(arg)) {
                if (readbackRelease != null) readbackRelease.countDown();
                getContext().revokeUriPermission(TREE, Intent.FLAG_GRANT_READ_URI_PERMISSION
                        | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                erase(data); nodes.clear();
            } else if ("configure".equals(arg)) {
                if (extras == null) throw new IllegalArgumentException("Missing fixture settings");
                readOnly = extras.getBoolean("readOnly"); rejectWrites = extras.getBoolean("rejectWrites");
                rejectDeletes = extras.getBoolean("rejectDeletes"); rejectRenames = extras.getBoolean("rejectRenames");
                rejectCreates = extras.getBoolean("rejectCreates"); failQueries = extras.getBoolean("failQueries");
                corruptCreatedWrites = extras.getBoolean("corruptCreatedWrites");
                if (readbackRelease != null) readbackRelease.countDown();
                readbackEntered = extras.getBoolean("blockReadback") ? new CountDownLatch(1) : null;
                readbackRelease = extras.getBoolean("blockReadback") ? new CountDownLatch(1) : null;
            } else if ("releaseReadback".equals(arg)) {
                if (readbackRelease != null) readbackRelease.countDown();
            } else if ("makeLarge".equals(arg)) {
                Node large = add("root", "large.bin", "application/octet-stream", false, false, null);
                try (FileOutputStream stream = new FileOutputStream(large.file)) {
                    for (int i = 0; i < 200003; i++) stream.write((i * 31) % 251);
                }
            } else if (!"stats".equals(arg)) throw new IllegalArgumentException("Unknown fixture command");
        } catch (IOException ex) { throw new IllegalStateException("Fixture setup/cleanup failed", ex); }
        finally { Binder.restoreCallingIdentity(identity); }
        Bundle result = new Bundle();
        result.putInt("creates", creates); result.putInt("writes", writes);
        result.putInt("renames", renames); result.putInt("deletes", deletes);
        result.putBoolean("readbackWaiting", readbackEntered != null && readbackEntered.getCount() == 0
                && readbackRelease != null && readbackRelease.getCount() > 0);
        return result;
    }

    private void reset() throws IOException {
        if (readbackRelease != null) readbackRelease.countDown();
        readbackEntered = readbackRelease = null;
        erase(data); nodes.clear(); serial = creates = writes = renames = deletes = 0;
        readOnly = rejectWrites = rejectDeletes = rejectRenames = rejectCreates = failQueries = false;
        corruptCreatedWrites = false;
        if (!data.mkdirs()) throw new IOException("Cannot create fixture cache");
        nodes.put("root", new Node("root", null, "Fixture", Document.MIME_TYPE_DIR, data, false, false));
        Node folder = add("root", "Alpha folder", Document.MIME_TYPE_DIR, false, false, null);
        add(folder.id, "nested.txt", "text/plain", false, false, "nested fixture\n");
        Node locked = add("root", "Read only", Document.MIME_TYPE_DIR, true, false, null);
        add(locked.id, "locked.txt", "text/plain", true, false, "do not change\n");
        add("root", "hello.txt", "text/plain", false, false, "hello fixture\n");
        add("root", "virtual.bin", "application/octet-stream", true, true, "");
    }

    private Node add(String parent, String name, String mime, boolean locked, boolean virtual, String text)
            throws IOException {
        Node p = node(parent);
        String id = "n" + ++serial;
        File file = new File(p.file, id); // ID generated here, independent of display name.
        Node n = new Node(id, parent, name, mime, file, locked, virtual);
        if (n.directory()) {
            if (!file.mkdir()) throw new IOException("Cannot create fixture directory");
        } else try (FileOutputStream stream = new FileOutputStream(file)) {
            if (text != null) stream.write(text.getBytes(StandardCharsets.UTF_8));
        }
        nodes.put(id, n); return n;
    }

    private void erase(File file) throws IOException {
        // Recursive removal is confined even if a future fixture edit introduces a symlink.
        String base = data.getCanonicalPath(), path = file.getCanonicalPath();
        if (!new File(base).getParentFile().equals(getContext().getCacheDir().getCanonicalFile()))
            throw new IOException("Fixture root escaped its private cache");
        if (!path.equals(base) && !path.startsWith(base + File.separator))
            throw new IOException("Refusing a path outside the fixture cache");
        if (!file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children == null) throw new IOException("Cannot enumerate fixture cache");
            for (File child : children) erase(child);
        }
        if (!file.delete()) throw new IOException("Cannot remove fixture cache entry");
    }

    private Node node(String id) throws FileNotFoundException {
        Node n = nodes.get(id);
        if (n == null) throw new FileNotFoundException("Unknown fixture document");
        return n;
    }

    private boolean locked(Node n) {
        if (readOnly || n.locked) return true;
        return n.parent != null && locked(nodes.get(n.parent));
    }

    private int flags(Node n) {
        int flags = n.virtual ? Document.FLAG_VIRTUAL_DOCUMENT : 0;
        if (!locked(n)) {
            if (n.directory()) flags |= Document.FLAG_DIR_SUPPORTS_CREATE;
            else flags |= Document.FLAG_SUPPORTS_WRITE;
            if (n.parent != null) flags |= Document.FLAG_SUPPORTS_DELETE | Document.FLAG_SUPPORTS_RENAME;
        }
        return flags;
    }

    private void documentRow(MatrixCursor cursor, Node n) {
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : cursor.getColumnNames()) {
            if (Document.COLUMN_DOCUMENT_ID.equals(column)) row.add(n.id);
            else if (Document.COLUMN_DISPLAY_NAME.equals(column)) row.add(n.name);
            else if (Document.COLUMN_MIME_TYPE.equals(column)) row.add(n.mime);
            else if (Document.COLUMN_FLAGS.equals(column)) row.add(flags(n));
            else if (Document.COLUMN_SIZE.equals(column)) row.add(n.directory() ? null : n.file.length());
            else if (Document.COLUMN_LAST_MODIFIED.equals(column)) row.add(n.file.lastModified());
            else row.add(null);
        }
    }

    @Override public synchronized Cursor queryRoots(String[] projection) {
        MatrixCursor cursor = new MatrixCursor(projection == null ? ROOT_COLUMNS : projection);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : cursor.getColumnNames()) {
            if (Root.COLUMN_ROOT_ID.equals(column) || Root.COLUMN_DOCUMENT_ID.equals(column)) row.add("root");
            else if (Root.COLUMN_TITLE.equals(column)) row.add("Disposable K770 test fixture");
            else if (Root.COLUMN_FLAGS.equals(column)) row.add(Root.FLAG_SUPPORTS_CREATE | Root.FLAG_LOCAL_ONLY);
            else if (Root.COLUMN_MIME_TYPES.equals(column)) row.add("*/*");
            else row.add(null);
        }
        return cursor;
    }

    private void queryAllowed() { if (failQueries) throw new SecurityException("Fixture query access revoked"); }

    @Override public synchronized Cursor queryDocument(String id, String[] projection) throws FileNotFoundException {
        queryAllowed(); MatrixCursor cursor = new MatrixCursor(projection == null ? DOCUMENT_COLUMNS : projection);
        Node n = node(id);
        if (corruptCreatedWrites && !n.corrupted && n.name.startsWith("corrupt-") && n.file.length() > 0) {
            try (RandomAccessFile file = new RandomAccessFile(n.file, "rw")) {
                int first = file.read(); file.seek(0); file.write(first ^ 0x7f); n.corrupted = true;
            } catch (IOException ex) { throw missing(ex); }
        }
        documentRow(cursor, n); return cursor;
    }

    @Override public synchronized Cursor queryChildDocuments(String parent, String[] projection, String sortOrder)
            throws FileNotFoundException {
        queryAllowed();
        if (!node(parent).directory()) throw new FileNotFoundException("Not a fixture directory");
        MatrixCursor cursor = new MatrixCursor(projection == null ? DOCUMENT_COLUMNS : projection);
        for (Node n : nodes.values()) if (parent.equals(n.parent)) documentRow(cursor, n);
        return cursor;
    }

    @Override public synchronized boolean isChildDocument(String parent, String child) {
        Node n = nodes.get(child);
        while (n != null && n.parent != null) {
            if (parent.equals(n.parent)) return true;
            n = nodes.get(n.parent);
        }
        return false;
    }

    @Override public synchronized String createDocument(String parent, String mime, String name) throws FileNotFoundException {
        creates++;
        Node p = node(parent);
        if (locked(p)) throw new SecurityException("Read-only fixture directory");
        if (rejectCreates) throw new UnsupportedOperationException("Fixture rejects creation");
        if (!p.directory() || name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Invalid fixture name");
        try { return add(parent, name, mime, false, false, null).id; }
        catch (IOException ex) { throw missing(ex); }
    }

    @Override public ParcelFileDescriptor openDocument(String id, String mode, CancellationSignal cancellation)
            throws FileNotFoundException {
        if (cancellation != null) cancellation.throwIfCanceled();
        final File file;
        final CountDownLatch barrier;
        synchronized (this) {
            Node n = node(id); file = n.file;
            if (n.directory() || n.virtual) throw new FileNotFoundException("Not a stream document");
            if (!"r".equals(mode)) {
                writes++;
                if (locked(n)) throw new SecurityException("Read-only fixture document");
                if (rejectWrites) throw new FileNotFoundException("Fixture rejects writes");
            }
            barrier = "r".equals(mode) && n.name.startsWith("cancel-") ? readbackRelease : null;
            if (barrier != null && readbackEntered != null) readbackEntered.countDown();
        }
        // Never hold the provider monitor: the test must be able to release this Binder call.
        if (barrier != null) try {
            if (!barrier.await(20, TimeUnit.SECONDS)) throw new FileNotFoundException("Fixture readback barrier timed out");
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new FileNotFoundException("Fixture interrupted"); }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.parseMode(mode));
    }

    @Override public synchronized String renameDocument(String id, String name) throws FileNotFoundException {
        renames++; Node n = node(id);
        if (locked(n) || n.parent == null) throw new SecurityException("Read-only fixture document");
        if (rejectRenames) throw new UnsupportedOperationException("Fixture rejects rename");
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Invalid fixture name");
        n.name = name; return n.id;
    }

    @Override public synchronized void deleteDocument(String id) throws FileNotFoundException {
        deletes++; Node n = node(id);
        if (locked(n) || n.parent == null) throw new SecurityException("Read-only fixture document");
        if (rejectDeletes) throw new UnsupportedOperationException("Fixture rejects deletion");
        try { erase(n.file); } catch (IOException ex) { throw missing(ex); }
        ArrayList<String> removed = new ArrayList<>();
        for (String child : nodes.keySet()) if (id.equals(child) || isChildDocument(id, child)) removed.add(child);
        for (String child : removed) nodes.remove(child);
    }

    private FileNotFoundException missing(IOException cause) {
        FileNotFoundException ex = new FileNotFoundException("Fixture I/O failure"); ex.initCause(cause); return ex;
    }
}
