package dev.k770.nativeui.files;

import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.files.FilesTransfer.Store;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Worker-only, metadata-only search. The store owns containment and cancellation of in-flight I/O. */
final class FileTreeSearch {
    static final int MAX_ROWS = 20000, MAX_FOLDERS = 1024, MAX_DEPTH = 24, MAX_HITS = 100;
    static final int MAX_CHARS = 2 * 1024 * 1024;
    static final long TIME_MS = 8000;

    /** Bound Android cursor and directory enumeration before retaining a whole large folder. */
    private static final class Exhausted extends IOException {
        private static final long serialVersionUID = 1L;
        final List<Info> prefix;
        Exhausted(List<Info> rows) {
            super("Folder too large to verify.");
            prefix = rows.subList(0, rows.size() - 1);
        }
    }

    static boolean tooLarge(Exception e) { return e instanceof Exhausted; }

    static final class Budget implements FilesTransfer.RowCheck {
        private final long start = System.nanoTime();
        private int rows = MAX_ROWS, chars = MAX_CHARS;

        @Override public void check(List<Info> items) throws IOException {
            Info row = items.get(items.size() - 1);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Cancelled");
            if (--rows < 0 || System.nanoTime() - start >= TIME_MS * 1000000L ||
                    (chars -= row.name.length() + row.uri.length() + row.mime.length()
                            + row.identity.length()) < 0) throw new Exhausted(items);
        }
    }

    static final class Result {
        final List<Hit> hits;
        final boolean partial;
        final int scanned; // Every examined child row costs work, even an invalid row or alias.

        private Result(List<Hit> hits, boolean partial, int scanned) {
            this.hits = Collections.unmodifiableList(hits);
            this.partial = partial;
            this.scanned = scanned;
        }
    }

    static final class Hit {
        final Info item;
        final List<Info> parents;
        final String relative;
        private final Info root;
        private final int rank;

        private Hit(Info root, List<Info> parents, Info item, int rank) {
            this.root = root;
            this.parents = parents;
            this.item = item;
            this.rank = rank;
            StringBuilder path = new StringBuilder();
            for (Info parent : parents) path.append(parent.name).append('/');
            relative = path.append(item.name).toString();
        }
    }

    private final BooleanSupplier cancelled;
    private final long start = System.nanoTime();
    private int scanned;
    private boolean partial;
    private final List<Hit> hits = new ArrayList<>();

    private FileTreeSearch(BooleanSupplier cancelled) {
        this.cancelled = cancelled;
    }

    private void check() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean())
            throw new InterruptedIOException("Search cancelled.");
    }

    private boolean expired() throws InterruptedIOException {
        check();
        return System.nanoTime() - start >= TIME_MS * 1000000L;
    }

    private void checkFailure(Exception error) throws InterruptedIOException {
        if (error instanceof InterruptedException) Thread.currentThread().interrupt();
        check();
        // A provider timeout by itself is an unreadable branch, not a cancelled worker.
        if (error instanceof InterruptedIOException && !(error instanceof SocketTimeoutException))
            throw (InterruptedIOException) error;
        if (error instanceof CancellationException) throw new InterruptedIOException("Search cancelled.");
    }

    private static boolean present(String value, int limit) {
        return value != null && value.length() <= limit && !value.trim().isEmpty();
    }

    private static boolean usable(Info item) {
        return item != null && item.directory != item.regular && present(item.uri, 4096)
                && present(item.identity, 4096) && present(item.mime, 256) && present(item.name, 256);
    }

    private static boolean safeChild(Info item) {
        if (!usable(item)) return false;
        try {
            FilesTransfer.validName(item.name);
            return true;
        } catch (IOException unsafe) {
            return false;
        }
    }

    // Ancestor timestamps can change when unrelated siblings change. Pin the selected item's version.
    private static boolean same(Info expected, Info now, boolean selected) {
        return usable(now) && expected.uri.equals(now.uri) && expected.identity.equals(now.identity)
                && expected.name.equals(now.name) && expected.mime.equals(now.mime)
                && (expected.directory ? now.directory && (!selected || expected.modified == now.modified)
                                       : expected.sameVersion(now));
    }

    private void retain(Info root, List<Info> path, Info item, int rank) {
        if (rank < 0) return;
        // Insert after equal ranks, preserving provider order within each breadth-first level.
        int at = hits.size();
        while (at > 0 && hits.get(at - 1).rank > rank) at--;
        if (hits.size() == MAX_HITS) {
            partial = true;
            if (at == MAX_HITS) return;
            hits.remove(MAX_HITS - 1);
        }
        hits.add(at, new Hit(root, path, item, rank));
    }

    /** A partial snapshot can still be displayed. Cancellation aborts publication with InterruptedIOException. */
    static Result scan(Store store, Info root, String query, BooleanSupplier cancelled) throws IOException {
        FileTreeSearch search = new FileTreeSearch(cancelled);
        search.check();
        if (!usable(root) || !root.directory) throw new IOException("Search folder unavailable.");
        if (query != null && query.length() > 256) throw new IOException("Search text too long.");
        if (query != null && !query.trim().isEmpty()) search.walk(store, root, query);
        search.check();
        return new Result(search.hits, search.partial, search.scanned);
    }

    private void walk(Store store, Info root, String query) throws IOException {
        ArrayDeque<List<Info>> queue = new ArrayDeque<>();
        Set<String> ids = new HashSet<>(), uris = new HashSet<>();
        ids.add(root.identity);
        uris.add(root.uri);
        queue.add(Collections.emptyList());
        int folders = 1, remaining = MAX_CHARS;
        while (!queue.isEmpty()) {
            if (expired() || scanned == MAX_ROWS) { partial = true; return; }
            List<Info> path = queue.remove();
            Info folder = path.isEmpty() ? root : path.get(path.size() - 1);
            try {
                if (!same(folder, store.info(folder.uri), false)) { partial = true; continue; }
                if (expired()) { partial = true; return; }
                List<Info> rows;
                boolean exhausted = false;
                try {
                    rows = store.children(folder.uri);
                } catch (Exhausted limit) {
                    // Only scan may inspect a prefix. Go to still requires a complete listing.
                    rows = limit.prefix;
                    partial = exhausted = true;
                }
                if (expired()) { partial = true; return; }
                if (rows == null) { partial = true; continue; }
                for (Iterator<Info> it = rows.iterator(); it.hasNext();) {
                    if (expired() || scanned == MAX_ROWS) { partial = true; return; }
                    scanned++;
                    Info row = it.next();
                    if (!safeChild(row) || ids.contains(row.identity) || uris.contains(row.uri)) {
                        partial = true;
                        continue;
                    }
                    remaining -= row.identity.length() + row.uri.length() + row.name.length() + row.mime.length();
                    if (remaining < 0) { partial = true; return; }
                    ids.add(row.identity);
                    uris.add(row.uri);
                    retain(root, path, row, FileNameMatch.rank(row.name, query));
                    if (!row.directory) continue;
                    if (folders == MAX_FOLDERS || path.size() + 1 >= MAX_DEPTH) {
                        partial = true;
                        continue;
                    }
                    List<Info> child = new ArrayList<>(path);
                    child.add(row);
                    queue.add(Collections.unmodifiableList(child));
                    folders++;
                }
                if (exhausted) return;
            } catch (Exception unreadable) {
                checkFailure(unreadable);
                partial = true;
            }
        }
    }

    /** Check the stored path against fresh metadata before navigation. Never resolve a display path as a URI. */
    static final class Listing {
        final Info folder;
        final List<Info> rows;

        Listing(Info folder, List<Info> rows) {
            this.folder = folder;
            this.rows = new ArrayList<>(rows);
        }
    }

    static Listing verify(Store store, Info root, Hit hit, BooleanSupplier cancelled) throws IOException {
        FileTreeSearch search = new FileTreeSearch(cancelled);
        search.check();
        if (hit == null || !same(hit.root, root, false)) throw stale();
        try {
            return search.verifyPath(store, root, hit);
        } catch (Exception error) {
            search.checkFailure(error);
            if (error instanceof IOException) throw (IOException) error;
            throw new IOException("Cannot verify search result.", error);
        }
    }

    private static IOException stale() {
        return new IOException("Search result changed. Search again.");
    }

    private void requireTime() throws IOException {
        if (expired()) throw new IOException("Search verification timed out.");
    }

    private Listing verifyPath(Store store, Info parent, Hit hit) throws Exception {
        if (!same(parent, store.info(parent.uri), false)) throw stale();
        for (int i = 0; i <= hit.parents.size(); i++) {
            boolean selected = i == hit.parents.size();
            Info expected = selected ? hit.item : hit.parents.get(i);
            requireTime();
            List<Info> rows = store.children(parent.uri);
            requireTime();
            if (rows == null) throw stale();
            boolean found = false;
            for (Iterator<Info> it = rows.iterator(); it.hasNext();) {
                requireTime();
                if (++scanned > MAX_ROWS) throw new IOException("Too many entries to verify search result.");
                Info row = it.next();
                if (row == null || !(expected.uri.equals(row.uri) || expected.identity.equals(row.identity)
                        || expected.name.equals(row.name))) continue;
                // Reject ambiguous bindings, even when one of the rows looks correct.
                if (found || !same(expected, row, selected)) throw stale();
                found = true;
            }
            requireTime();
            Info current = store.info(parent.uri);
            if (!found || !same(parent, current, false)) throw stale();
            requireTime();
            if (!same(expected, store.info(expected.uri), selected)) throw stale();
            requireTime();
            if (selected) return new Listing(current, rows);
            parent = expected;
        }
        throw stale();
    }
}
