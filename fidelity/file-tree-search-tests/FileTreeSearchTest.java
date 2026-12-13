package dev.k770.nativeui.files;

import dev.k770.nativeui.files.FileTreeSearch.Hit;
import dev.k770.nativeui.files.FileTreeSearch.Result;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.net.SocketTimeoutException;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/** Java 8 host checks using the production matcher and opaque, independent listing/info snapshots. */
public final class FileTreeSearchTest {
    private static final BooleanSupplier RUN = () -> false;
    private static final Info ROOT = dir("0", "Phone"), A = dir("1", "Album"), B = dir("2", "Day");
    private static final Info LEAF = file("3", "cat.jpg");
    private static int checks;

    private static void check(boolean ok, String why) {
        checks++;
        if (!ok) throw new AssertionError(why);
    }

    private interface Action { void run() throws Exception; }

    private static void fails(Class<? extends Exception> type, Action action, String why) throws Exception {
        try {
            action.run();
        } catch (Exception e) {
            if (!type.isInstance(e)) throw e;
            checks++;
            return;
        }
        throw new AssertionError(why);
    }

    private static Info row(String uri, String id, String name, String mime, boolean dir, boolean regular,
                            long size, long modified) {
        return new Info(uri, id, name, mime, size, modified, dir, regular, false, false, false);
    }

    private static Info dir(String key, String name) {
        return row("tree:" + key, "provider\n" + key, name, "folder", true, false, -1, 123);
    }

    private static Info file(String key, String name) {
        return row("tree:" + key, "provider\n" + key, name, "image/jpeg", false, true, 500, 456);
    }

    private static Info changed(Info i, String field) {
        return row(field.equals("uri") ? "moved" : i.uri, field.equals("id") ? "replacement" : i.identity,
                field.equals("name") ? i.name.toUpperCase(java.util.Locale.ROOT) : i.name,
                field.equals("mime") ? "other" : i.mime,
                field.equals("kind") ? !i.directory : i.directory,
                field.equals("kind") ? !i.regular : i.regular,
                i.size + (field.equals("size") ? 1 : 0), i.modified + (field.equals("time") ? 1 : 0));
    }

    private static class Tree implements FilesTransfer.Store {
        final Map<String, Info> current = new HashMap<>();
        final Map<String, List<Info>> rows = new HashMap<>();
        final List<String> listed = new ArrayList<>(), queried = new ArrayList<>();

        Tree() { branch(ROOT); }

        void branch(Info parent, Info... children) {
            current.put(parent.uri, parent);
            rows.put(parent.uri, new LinkedList<>(Arrays.asList(children)));
            for (Info child : children) if (child != null) current.put(child.uri, child);
        }

        public Info info(String uri) throws Exception {
            queried.add(uri);
            return current.get(uri);
        }

        public List<Info> children(String uri) throws Exception {
            listed.add(uri);
            if (!rows.containsKey(uri)) throw new SecurityException("unreadable");
            return rows.get(uri);
        }

        public InputStream read(String uri) { throw new AssertionError("read"); }
        public OutputStream write(String uri) { throw new AssertionError("write"); }
        public String create(String folder, String mime, String name) { throw new AssertionError("create"); }
        public boolean delete(String uri) { throw new AssertionError("delete"); }

        Result search(String query) throws IOException { return FileTreeSearch.scan(this, ROOT, query, RUN); }
        void verify(Hit hit) throws IOException { FileTreeSearch.verify(this, ROOT, hit, RUN); }
    }

    private static Tree ordinary() {
        Tree t = new Tree();
        t.branch(ROOT, A);
        t.branch(A, B);
        t.branch(B, LEAF);
        return t;
    }

    private static void basic() throws Exception {
        Tree t = ordinary();
        check(t.search("").hits.isEmpty() && t.search(null).scanned == 0 && t.search("  ").hits.isEmpty()
                && t.queried.isEmpty(), "empty query does no work");
        fails(IOException.class, () -> FileTreeSearch.scan(t, LEAF, "cat", RUN), "file root");
        check(t.search("Phone").hits.isEmpty(), "root excluded");
        check(t.search("Album").hits.size() == 1, "match component alone, not full path");
        Hit folder = t.search("day").hits.get(0);
        check(folder.item == B && folder.parents.equals(Collections.singletonList(A))
                && folder.relative.equals("Album/Day"), "folder path");
        t.verify(folder);
        Result r = t.search(".jpg");
        Hit h = r.hits.get(0);
        check(!r.partial && r.scanned == 3 && r.hits.size() == 1, "ordinary counters");
        check(h.item == LEAF && h.parents.equals(Arrays.asList(A, B))
                && h.relative.equals("Album/Day/cat.jpg"), "file path");
        fails(UnsupportedOperationException.class, r.hits::clear, "mutable hits");
        fails(UnsupportedOperationException.class, h.parents::clear, "mutable parents");
        t.queried.clear();
        t.listed.clear();
        FileTreeSearch.Listing listing = FileTreeSearch.verify(t, ROOT, h, RUN);
        check(listing.folder == B && listing.rows.equals(Collections.singletonList(LEAF)), "verified parent listing");
        listing.rows.clear();
        check(t.rows.get(B.uri).size() == 1, "sorting the verified copy leaves provider rows alone");
        check(t.listed.equals(Arrays.asList(ROOT.uri, A.uri, B.uri)), "verify fresh child bindings");
        check(t.queried.containsAll(Arrays.asList(ROOT.uri, A.uri, B.uri, LEAF.uri)), "verify all metadata");
        t.rows.get(B.uri).clear();
        check(r.hits.get(0).item == LEAF, "hit retained after listing mutation");
        fails(IOException.class, () -> t.verify(h), "detached file");
    }

    private static void order() throws Exception {
        Tree t = new Tree();
        Info other = dir("4", "Other"), exact = file("5", "cat"), first = file("6", "cat-z");
        Info second = file("7", "cat-a"), third = file("8", "cat-x"), infix = file("9", "bobcat");
        t.branch(ROOT, infix, A, first, other, second);
        t.branch(A, B, third);
        t.branch(other, LEAF);
        t.branch(B, exact);
        Result r = t.search("cat");
        check(t.listed.equals(Arrays.asList(ROOT.uri, A.uri, other.uri, B.uri)), "breadth-first expansion");
        check(t.queried.equals(t.listed), "no per-file metadata requests during scan");
        check(!r.partial && r.scanned == 9 && r.hits.size() == 6, "all matching rows");
        int at = 0;
        for (Info i : Arrays.asList(exact, first, second, third, LEAF, infix))
            check(r.hits.get(at++).item == i, "rank or discovery order for " + i.name);
        check(r.hits.get(1).parents.isEmpty() && r.hits.get(1).relative.equals("cat-z"), "direct hit");

        Info[] weak = new Info[FileTreeSearch.MAX_HITS];
        for (int i = 0; i < weak.length; i++) weak[i] = file("weak" + i, "bobcat" + i);
        t.branch(ROOT, weak);
        check(!t.search("cat").partial, "exact hit capacity");
        t.rows.get(ROOT.uri).add(file("late", "bobcat-late"));
        t.rows.get(ROOT.uri).add(A);
        r = t.search("cat");
        check(r.partial && r.hits.size() == weak.length && r.hits.get(0).item == exact
                && r.hits.get(1).item == third && r.hits.get(weak.length - 1).item == weak[weak.length - 3],
                "late best hits displace latest weak ties");
    }

    private static void hostile() throws Exception {
        Info timeout = dir("slow", "Slow");
        Tree t = new Tree() {
            public List<Info> children(String uri) throws Exception {
                if (uri.equals(timeout.uri)) throw new SocketTimeoutException("slow provider");
                return super.children(uri);
            }
        };
        Info denied = dir("x", "Denied"), missing = dir("y", "Missing"), stale = dir("z", "Stale");
        t.branch(ROOT, A, denied, missing, stale, timeout, B);
        t.rows.put(missing.uri, null);
        t.current.put(stale.uri, changed(stale, "id"));
        t.branch(A, ROOT, changed(ROOT, "uri"), changed(ROOT, "id"), A, null,
                file("e", "../cat"), file("f", "cat\\bad"), file("g", "cat\nbad"), file("h", " cat"),
                dir("i", ".."), file("j", null), file("k", "cat" + repeat('x', 178)),
                row(null, "q", "cat", "image/jpeg", false, true, 0, 0),
                row("empty", " ", "cat", "image/jpeg", false, true, 0, 0),
                row("virtual", "v", "cat", "Unavailable", false, false, -1, -1),
                row("bad", "bad", "cat", "file", true, true, 0, 0),
                row("nomime", "a", "cat", null, false, true, 0, 0),
                file(repeat('x', 4097), "cat"));
        t.current.put(ROOT.uri, ROOT);
        t.branch(B, LEAF, LEAF, changed(LEAF, "uri"), changed(LEAF, "id"));
        Result r = t.search("cat");
        check(r.partial && r.hits.size() == 1 && r.hits.get(0).item == LEAF, "unsafe rows and aliases");
        check(t.listed.equals(Arrays.asList(ROOT.uri, A.uri, denied.uri, missing.uri, B.uri)),
                "skip stale directories, survive failures and cycles");
        check(t.queried.contains(timeout.uri) && t.queried.contains(B.uri), "continue after provider timeout");
        check(r.scanned == 6 + t.rows.get(A.uri).size() + 4, "count invalid and alias rows");
        t.current.put(ROOT.uri, changed(ROOT, "id"));
        t.listed.clear();
        r = t.search("cat");
        check(r.partial && r.hits.isEmpty() && t.listed.isEmpty(), "stale root not expanded");
    }

    private static void stale() throws Exception {
        Hit h = ordinary().search("cat").hits.get(0);
        for (Info i : Arrays.asList(ROOT, A, B, LEAF)) {
            for (String field : Arrays.asList("uri", "id", "name", "mime", "kind", "size", "time")) {
                if (i.directory && (field.equals("size") || field.equals("time"))) continue;
                Tree t = ordinary();
                t.current.put(i.uri, changed(i, field));
                fails(IOException.class, () -> t.verify(h), "stale metadata " + i.name + " " + field);
                if (i == ROOT) continue;
                Tree u = ordinary();
                Info parent = i == A ? ROOT : i == B ? A : B;
                u.rows.put(parent.uri, Collections.singletonList(changed(i, field)));
                fails(IOException.class, () -> u.verify(h), "stale binding " + i.name + " " + field);
            }
        }
        Tree t = ordinary();
        fails(IOException.class, () -> FileTreeSearch.verify(t, changed(ROOT, "id"), h, RUN), "other root");
        check(t.queried.isEmpty(), "reject substituted root before I/O");
        t.current.put(A.uri, changed(A, "time"));
        t.verify(h);
        Hit selected = t.search("Album").hits.get(0);
        fails(IOException.class, () -> t.verify(selected), "selected directory timestamp");
        t.rows.put(A.uri, null);
        fails(IOException.class, () -> t.verify(h), "missing ancestor listing");
        t.rows.remove(A.uri);
        fails(IOException.class, () -> t.verify(h), "inaccessible ancestor listing");
        t.branch(A, B);
        t.rows.get(B.uri).add(LEAF);
        fails(IOException.class, () -> t.verify(h), "duplicate binding");
        t.branch(B, LEAF, file("different", LEAF.name));
        fails(IOException.class, () -> t.verify(h), "conflicting name binding");
        Tree race = new Tree() {
            public List<Info> children(String uri) throws Exception {
                current.put(uri, changed(ROOT, "id"));
                return super.children(uri);
            }
        };
        race.branch(ROOT, A);
        fails(IOException.class, () -> race.verify(h), "parent replaced during listing");
        check(race.listed.size() == 1 && !race.queried.contains(A.uri), "stop at changed parent");
    }

    private static String repeat(char c, int n) {
        char[] chars = new char[n];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    private static void limits() throws Exception {
        Tree t = new Tree();
        Hit h = ordinary().search("cat").hits.get(0);
        t.rows.put(ROOT.uri, new AbstractList<Info>() {
            public int size() { return Integer.MAX_VALUE; }
            public Info get(int index) {
                if (index >= FileTreeSearch.MAX_ROWS) throw new AssertionError("read beyond row budget");
                return index == 0 ? A : null;
            }
        });
        Result r = t.search("cat");
        check(r.partial && r.scanned == FileTreeSearch.MAX_ROWS && t.listed.size() == 1, "row cap");
        Tree huge = t;
        fails(IOException.class, () -> huge.verify(h), "verification row cap");
        t.rows.put(ROOT.uri, new AbstractList<Info>() {
            public int size() { return Integer.MAX_VALUE; }
            public Info get(int index) { return file(repeat('x', 3000) + index, "cat" + index); }
        });
        r = t.search("cat");
        check(r.partial && r.scanned > 100 && r.scanned <= FileTreeSearch.MAX_CHARS / 6000 + 1,
                "cumulative character budget");
        t = new Tree();
        Info parent = ROOT;
        for (int i = 1; i <= FileTreeSearch.MAX_DEPTH + 1; i++) {
            Info child = dir("deep" + i, "cat" + i);
            t.branch(parent, child);
            parent = child;
        }
        r = t.search("cat");
        check(r.partial && r.scanned == FileTreeSearch.MAX_DEPTH
                && t.listed.size() == FileTreeSearch.MAX_DEPTH, "depth cap");
        t.verify(r.hits.get(r.hits.size() - 1));
        t = new Tree();
        for (int i = 0; i <= FileTreeSearch.MAX_FOLDERS; i++) {
            Info child = dir("wide" + i, "Folder" + i);
            t.rows.get(ROOT.uri).add(child);
            t.branch(child);
        }
        t.rows.get(ROOT.uri).add(LEAF);
        r = t.search("cat");
        check(r.partial && t.listed.size() == FileTreeSearch.MAX_FOLDERS && r.hits.size() == 1,
                "folder cap preserves remaining sibling matches");
    }

    private static void cancellation() throws Exception {
        Tree t = ordinary();
        Hit hit = t.search("cat").hits.get(0);
        t.queried.clear();
        fails(InterruptedIOException.class, () -> FileTreeSearch.scan(t, ROOT, "cat", () -> true), "cancel");
        fails(InterruptedIOException.class, () -> FileTreeSearch.verify(t, ROOT, hit, () -> true), "cancel verify");
        check(t.queried.isEmpty(), "no I/O after cancellation");
        Thread.currentThread().interrupt();
        try {
            fails(InterruptedIOException.class, () -> t.search("cat"), "thread interruption");
            check(Thread.currentThread().isInterrupted(), "interrupt flag preserved");
        } finally {
            Thread.interrupted();
        }
        AtomicBoolean stop = new AtomicBoolean();
        Tree cancel = new Tree() {
            public List<Info> children(String uri) throws Exception {
                stop.set(true);
                throw new IOException("provider stopped");
            }
        };
        fails(InterruptedIOException.class, () -> FileTreeSearch.scan(cancel, ROOT, "cat", stop::get),
                "cancellation during failed listing");
        Tree interrupted = new Tree() {
            public Info info(String uri) throws InterruptedException { throw new InterruptedException(); }
        };
        try {
            fails(InterruptedIOException.class, () -> interrupted.search("cat"), "provider interruption");
            check(Thread.currentThread().isInterrupted(), "restore interrupted status");
        } finally {
            Thread.interrupted();
        }
        stop.set(false);
        t.rows.put(ROOT.uri, new AbstractList<Info>() {
            public int size() { return 10000; }
            public Info get(int index) {
                if (index > 5) throw new AssertionError("ignored cancellation");
                if (index == 5) stop.set(true);
                return index == 0 ? A : null;
            }
        });
        fails(InterruptedIOException.class, () -> FileTreeSearch.scan(t, ROOT, "cat", stop::get), "row cancel");
        stop.set(false);
        fails(InterruptedIOException.class, () -> FileTreeSearch.verify(t, ROOT, hit, stop::get), "verify row cancel");
    }

    private static void deadline() throws Exception {
        Tree t = new Tree() {
            public List<Info> children(String uri) throws Exception {
                Thread.sleep(FileTreeSearch.TIME_MS + 20);
                return Collections.singletonList(LEAF);
            }
        };
        Result r = t.search("cat");
        check(r.partial && r.scanned == 0 && r.hits.isEmpty(), "discard late provider response");
    }

    public static void main(String[] args) throws Exception {
        basic();
        order();
        hostile();
        stale();
        limits();
        cancellation();
        FileTreeSearch.Budget small = new FileTreeSearch.Budget();
        for (int i = 0; i < FileTreeSearch.MAX_ROWS; i++) small.check(Collections.singletonList(LEAF));
        fails(IOException.class, () -> small.check(Collections.singletonList(LEAF)), "reject oversized directory during enumeration");
        FileTreeSearch.Budget large = new FileTreeSearch.Budget();
        Info padded = file("9", new String(new char[4096]));
        fails(IOException.class, () -> {
            for (int i = 0; i < 513; i++) large.check(Collections.singletonList(padded));
        }, "bound strings before retaining a huge directory");
        Tree limited = new Tree() {
            public List<Info> children(String uri) throws IOException {
                listed.add(uri);
                FileTreeSearch.Budget budget = new FileTreeSearch.Budget();
                List<Info> rows = new ArrayList<>(Arrays.asList(A, LEAF));
                for (int i = 0; i < 513; i++) {
                    rows.add(padded);
                    budget.check(rows);
                }
                throw new AssertionError("budget ignored");
            }
        };
        limited.branch(ROOT, A, LEAF);
        Result partial = limited.search("cat");
        check(partial.partial && partial.hits.size() == 1 && limited.listed.size() == 1,
                "keep early matches and stop opening folders after exhaustion");
        fails(IOException.class, () -> limited.verify(partial.hits.get(0)), "never reveal a partial listing");
        deadline();
        System.out.println("FileTreeSearch passed " + checks + " checks.");
    }
}
