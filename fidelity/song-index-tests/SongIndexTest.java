package dev.k770.nativeui.media;

import android.content.Context;
import android.util.AtomicFile;
import dev.k770.nativeui.media.SongIndex.Entry;
import dev.k770.nativeui.media.SongIndex.Snapshot;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class SongIndexTest {
    private static final String PREFIX = "content://media/external/audio/media/";
    private static final byte[] PRINT = {42, 0, -1};
    private final SongIndex first, second;
    private final Path base;

    private SongIndexTest(Path dir) {
        first = new SongIndex(new Context(dir.toFile()));
        second = new SongIndex(new Context(dir.toFile()));
        base = dir.resolve("song-index.bin");
    }

    private interface Action { void run() throws IOException; }

    private static void reject(Action action) {
        try {
            action.run();
            throw new AssertionError("Expected IOException");
        } catch (IOException expected) {}
    }

    private static void blank(Snapshot snapshot, boolean corrupt) {
        assert snapshot.corrupt() == corrupt && snapshot.tracks().isEmpty() && snapshot.history().isEmpty();
    }

    private static Entry track(long id) {
        return new Entry(PREFIX + id, "Ia\u0219i \ud83c\udfb5", "", "Album", Long.MAX_VALUE, id, PRINT);
    }

    private static Snapshot save(SongIndex index, Snapshot before) throws IOException {
        return index.save(before, Arrays.asList(track(1), track(Long.MAX_VALUE)),
                Arrays.asList(PREFIX + Long.MAX_VALUE, PREFIX + 1));
    }

    private static void check(Snapshot saved) {
        assert !saved.corrupt() && saved.tracks().size() == 2;
        assert saved.history().equals(Arrays.asList(PREFIX + Long.MAX_VALUE, PREFIX + 1));
        assert saved.tracks().get(0).uri.equals(PREFIX + 1);
        Entry e = saved.tracks().get(1);
        assert e.uri.equals(PREFIX + Long.MAX_VALUE) && e.size == Long.MAX_VALUE && e.modified == Long.MAX_VALUE;
        assert e.title.equals(track(1).title) && e.artist.isEmpty() && e.album.equals("Album");
        assert Arrays.equals(e.print(), PRINT);
    }

    private void roundTrip(Path other) throws Exception {
        Snapshot empty = first.read();
        blank(empty, false);
        assert !Files.exists(base);
        reject(() -> first.clear(null));
        reject(() -> save(first, null));
        byte[] source = PRINT.clone();
        Entry e = track(Long.MAX_VALUE);
        Entry copy = new Entry(e.uri, e.title, e.artist, e.album, e.size, e.modified, source);
        source[0] = 0;
        copy.print()[0] = 0;
        List<Entry> tracks = new ArrayList<>(Arrays.asList(track(1), copy));
        List<String> history = new ArrayList<>(Arrays.asList(copy.uri, PREFIX + 1));
        Snapshot saved = second.save(empty, tracks, history);
        tracks.clear();
        history.clear();
        saved.tracks().get(1).print()[2] = 0;
        try { saved.tracks().clear(); throw new AssertionError(); } catch (UnsupportedOperationException ok) {}
        try { saved.history().clear(); throw new AssertionError(); } catch (UnsupportedOperationException ok) {}
        check(saved);
        check(first.read());
        Files.copy(base, other.resolve(base.getFileName()));
        reject(() -> new SongIndex(new Context(other.toFile())).clear(saved));
        Snapshot same = save(first, saved);
        reject(() -> second.clear(saved));
        reject(() -> save(second, saved));
        Snapshot cleared = second.clear(same);
        blank(cleared, false);
        blank(first.read(), false);
        reject(() -> save(first, empty));
        reject(() -> first.clear(same));
        blank(first.clear(cleared), false);
        reject(() -> save(second, cleared));
    }

    private void limits() throws Exception {
        char[] chars = new char[254];
        Arrays.fill(chars, '\u4e2d');
        String max = new String(chars);
        byte[] print = new byte[49152];
        print[0] = 42;
        print[49151] = 37;
        List<Entry> tracks = new ArrayList<>();
        List<String> history = new ArrayList<>();
        for (int i = 1; i <= 128; i++) {
            tracks.add(new Entry(PREFIX + i, max, max, max, 0, 0, print));
            if (i <= 20) history.add(0, PREFIX + i);
        }
        Snapshot full = first.save(first.read(), tracks, history);
        Snapshot read = second.read();
        assert read.history().equals(history) && read.tracks().size() == 128;
        Entry last = read.tracks().get(127);
        assert last.uri.equals(PREFIX + 128) && last.title.equals(max) && last.artist.equals(max);
        assert last.album.equals(max) && Arrays.equals(last.print(), print);
        history.add(PREFIX + 21);
        reject(() -> first.save(full, tracks, history));
        tracks.add(track(129));
        reject(() -> first.save(full, tracks, Collections.emptyList()));
        Snapshot updated = second.save(full, full.tracks(), Collections.singletonList(last.uri));
        assert updated.tracks().size() == 128 && updated.history().equals(Collections.singletonList(last.uri));
        blank(second.clear(updated), false);
    }

    private void invalid() throws Exception {
        Snapshot before = save(first, first.read());
        List<Entry> tracks = before.tracks();
        List<String> history = before.history();
        int starts = AtomicFile.starts;
        reject(() -> first.save(before, null, history));
        reject(() -> first.save(before, tracks, null));
        reject(() -> first.save(before, Arrays.asList(track(1), null), history));
        reject(() -> first.save(before, Arrays.asList(track(1), track(1)), Collections.emptyList()));
        reject(() -> first.save(before, tracks, Arrays.asList(PREFIX + 1, PREFIX + 1)));
        reject(() -> first.save(before, tracks, Arrays.asList(PREFIX + 1, null)));
        reject(() -> first.save(before, tracks, Collections.singletonList(PREFIX + 2)));
        for (String id : new String[]{"", "0", "01", "-1", "+1", "1/", "1?x", "1#x", "1%20", "%31",
                "1\n", "\u0661", "9223372036854775808"}) badEntry(before, PREFIX + id, "", "", "", 0, 0, PRINT);
        for (String uri : new String[]{null, "file:///1", "content://media/internal/audio/media/1",
                "content://media/external/video/media/1", "CONTENT://media/external/audio/media/1"})
            badEntry(before, uri, "", "", "", 0, 0, PRINT);
        String uri = PREFIX + 1;
        for (String text : new String[]{null, new String(new char[255])}) {
            badEntry(before, uri, text, "", "", 0, 0, PRINT);
            badEntry(before, uri, "", text, "", 0, 0, PRINT);
            badEntry(before, uri, "", "", text, 0, 0, PRINT);
        }
        badEntry(before, uri, "", "", "", -1, 0, PRINT);
        badEntry(before, uri, "", "", "", 0, -1, PRINT);
        byte[] large = new byte[49153];
        large[0] = 42;
        for (byte[] bytes : new byte[][]{null, {}, {41}, large})
            badEntry(before, uri, "", "", "", 0, 0, bytes);
        assert starts == AtomicFile.starts;
        check(first.read());
    }

    private void badEntry(Snapshot before, String uri, String title, String artist, String album,
                          long size, long modified, byte[] print) {
        Entry bad = new Entry(uri, title, artist, album, size, modified, print);
        reject(() -> second.save(before, Collections.singletonList(bad), Collections.emptyList()));
    }

    private void failures() throws Exception {
        reject(() -> new SongIndex(new Context(null)).read());
        Snapshot before = save(first, first.read());
        byte[] original = Files.readAllBytes(base);
        AtomicFile.failRead = true;
        reject(second::read);
        reject(() -> first.clear(before));
        AtomicFile.failRead = false;
        AtomicFile.failWrite = true;
        reject(() -> second.clear(before));
        AtomicFile.failWrite = false;
        assert AtomicFile.rollbacks == 1 && !Files.exists(Paths.get(base + ".new"));
        AtomicFile.dropCommit = true;
        reject(() -> save(first, before));
        AtomicFile.dropCommit = false;
        assert Arrays.equals(original, Files.readAllBytes(base));
        Files.move(base, Paths.get(base + ".bak"));
        Files.write(Paths.get(base + ".new"), new byte[]{1});
        check(second.read());
        assert !Files.exists(Paths.get(base + ".new"));
        Files.delete(base);
        reject(() -> save(second, before));
        Files.createDirectory(base);
        reject(first::read);
        Files.delete(base);
    }

    private void damaged(byte[] data) throws Exception {
        Files.write(base, data);
        Snapshot bad = first.read();
        blank(bad, true);
        int starts = AtomicFile.starts;
        reject(() -> save(first, bad));
        reject(() -> first.save(bad, Collections.emptyList(), Collections.emptyList()));
        assert starts == AtomicFile.starts && Arrays.equals(data, Files.readAllBytes(base));
        blank(second.clear(bad), false);
        blank(first.read(), false);
        reject(() -> first.clear(bad));
    }

    private void malformed(ByteBuffer bytes) throws Exception {
        byte[] body = bytes.array();
        byte[] image = Arrays.copyOf(body, body.length + 32);
        System.arraycopy(MessageDigest.getInstance("SHA-256").digest(body), 0, image, body.length, 32);
        damaged(image);
    }

    private void corruption() throws Exception {
        Entry a = new Entry(PREFIX + 1, "", "", "", 1, 2, PRINT);
        Entry b = new Entry(PREFIX + 2, "", "", "", 3, 4, PRINT);
        Snapshot good = first.save(first.read(), Arrays.asList(a, b), Arrays.asList(b.uri, a.uri));
        byte[] original = Files.readAllBytes(base);
        Files.write(base, new byte[]{1});
        Snapshot bad = second.read();
        Files.write(base, new byte[]{2});
        reject(() -> first.clear(bad));
        reject(() -> second.clear(good));
        damaged(new byte[0]);
        damaged(Arrays.copyOf(original, original.length - 1));
        byte[] flipped = original.clone();
        flipped[4] ^= 1;
        damaged(flipped);
        // Re-sign malformed v1 data to reach structural and semantic checks.
        byte[] body = Arrays.copyOf(original, original.length - 32);
        int firstId = 21, secondId = firstId + 29 + PRINT.length, history = secondId + 29 + PRINT.length;
        malformed(ByteBuffer.wrap(body.clone()).put(3, (byte) 2));
        malformed(ByteBuffer.wrap(body.clone()).put(20, (byte) 129));
        malformed(ByteBuffer.wrap(body.clone()).putLong(firstId, 0));
        malformed(ByteBuffer.wrap(body.clone()).putLong(firstId + 8, -1));
        malformed(ByteBuffer.wrap(body.clone()).putLong(secondId, 1));
        malformed(ByteBuffer.wrap(body.clone()).put(firstId + 24, (byte) 255));
        malformed(ByteBuffer.wrap(body.clone()).putShort(firstId + 27, (short) 49153));
        malformed(ByteBuffer.wrap(body.clone()).put(secondId + 29, (byte) 0));
        malformed(ByteBuffer.wrap(body.clone()).put(history, (byte) 21));
        malformed(ByteBuffer.wrap(body.clone()).putLong(history + 1, 1));
        malformed(ByteBuffer.wrap(body.clone()).putLong(history + 1, 3));
        malformed(ByteBuffer.wrap(Arrays.copyOf(body, body.length + 1)));
        for (int length : new int[]{22, firstId + 28, secondId - 1, history, body.length - 1})
            malformed(ByteBuffer.wrap(Arrays.copyOf(body, length)));
        try (RandomAccessFile huge = new RandomAccessFile(base.toFile(), "rw")) {
            huge.setLength(128L * 1024 * 1024);
            Snapshot oversized = first.read();
            blank(oversized, true);
            reject(() -> save(second, oversized));
            huge.setLength(huge.length() + 1);
            reject(() -> second.clear(oversized));
        }
        Snapshot previous = first.read();
        FileTime modified = Files.getLastModifiedTime(base);
        try (RandomAccessFile huge = new RandomAccessFile(base.toFile(), "rw")) {
            huge.seek(huge.length() - 1);
            huge.write(1);
        }
        Files.setLastModifiedTime(base, modified);
        reject(() -> second.clear(previous));
        blank(second.clear(first.read()), false);
    }

    private void contention() throws Exception {
        Snapshot left = first.read(), right = second.read();
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> save = new FutureTask<>(() -> {
            start.await();
            try { save(first, left); return true; }
            catch (IOException stale) { return false; }
        });
        FutureTask<Boolean> clear = new FutureTask<>(() -> {
            start.await();
            try { second.clear(right); return true; }
            catch (IOException stale) { return false; }
        });
        int starts = AtomicFile.starts;
        new Thread(save).start();
        new Thread(clear).start();
        start.countDown();
        boolean saved = save.get(10, TimeUnit.SECONDS);
        assert saved != clear.get(10, TimeUnit.SECONDS);
        assert AtomicFile.starts == starts + 1;
        if (saved) check(second.read());
        else blank(first.read(), false);
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        SongIndexTest test = new SongIndexTest(Files.createDirectory(root.resolve("private")));
        test.roundTrip(Files.createDirectory(root.resolve("other")));
        test.limits();
        test.invalid();
        test.failures();
        test.corruption();
        test.contention();
        System.out.println("PASS SongIndex round trips, limits, stale writes, atomic recovery and corruption");
    }
}
