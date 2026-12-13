package dev.k770.nativeui.phone;

import android.util.AtomicFile;
import dev.k770.nativeui.phone.CommandStore.Snapshot;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;

public final class CommandStoreTest {
    private static final byte[] A = {42, 1}, B = {42, 2};
    private final CommandStore store, second;
    private final Path base;

    private CommandStoreTest(Path directory) {
        store = new CommandStore(directory.toFile());
        second = new CommandStore(directory.toFile());
        base = directory.resolve("voice-commands.bin");
    }

    private void keysAndOptions() {
        Snapshot empty = store.read();
        assert !empty.damaged && !empty.answer && !empty.magic && empty.tags.isEmpty();
        assert !store.put(null, "123", A);
        for (String invalid : new String[]{null, "", "+", "12", "+12", "++123", " 123", "123\n",
                "+12 3", "12-3", "123456789012345678901", "１２３", "١٢٣", "Answer", "name"})
            assert !store.put(empty, invalid, A);
        for (byte[] invalid : new byte[][]{null, {}, {0}, new byte[8193]}) {
            if (invalid != null && invalid.length > 8192) invalid[0] = 42;
            assert !store.put(empty, "123", invalid);
        }
        assert !store.enable(empty, "busy", false);
        assert !store.enable(empty, "123", true);
        assert !store.enable(empty, "answer", true);
        assert !store.enable(empty, "magic", true);
        assert !store.remove(empty, "123");
        assert AtomicFile.starts == 0;
        byte[] source = A.clone();
        assert store.put(empty, "+12345678901234567890", source);
        source[1]++;
        Snapshot loaded = second.read();
        assert Arrays.equals(A, loaded.tags.get("+12345678901234567890"));
        try {
            loaded.tags.clear();
            throw new AssertionError("Mutable map");
        } catch (UnsupportedOperationException expected) {}
        loaded.tags.get("+12345678901234567890")[1]++;
        assert !store.put(loaded, "123", A);
        assert Arrays.equals(A, store.read().tags.get("+12345678901234567890"));
        assert store.put(store.read(), "answer", A);
        assert !store.enable(store.read(), "answer", true);
        assert store.put(store.read(), "busy", B);
        assert store.enable(store.read(), "answer", true);
        assert store.put(store.read(), "magic", A);
        assert store.enable(store.read(), "magic", true);
        assert store.put(store.read(), "answer", B);
        Snapshot active = second.read();
        assert active.answer && active.magic && Arrays.equals(B, active.tags.get("answer"));
        assert new ArrayList<>(active.tags.keySet()).equals(
                Arrays.asList("+12345678901234567890", "answer", "busy", "magic"));
        assert store.remove(active, "busy");
        assert !store.read().answer && store.read().magic;
        assert store.put(store.read(), "busy", A);
        assert !store.read().answer;
        assert store.enable(store.read(), "answer", true);
        assert store.remove(store.read(), "answer");
        assert !store.read().answer && store.read().magic;
        assert store.enable(store.read(), "magic", false);
        assert !store.read().magic;
        assert store.enable(store.read(), "magic", true);
        assert store.remove(store.read(), "magic");
        assert !store.read().magic;
        assert store.erase(store.read());
        assert !store.put(empty, "123", A);
        assert store.read().tags.isEmpty();
    }

    private void capacity() throws Exception {
        byte[] full = new byte[8192];
        full[0] = 42;
        for (int i = 0; i < 29; i++)
            assert store.put(store.read(), "+123456789012345678" + (10 + i), full);
        for (String command : Arrays.asList("answer", "busy", "magic"))
            assert store.put(store.read(), command, full);
        assert store.read().tags.size() == 32;
        assert Files.size(base) < 264000;
        assert !store.put(store.read(), "000", full);
        assert store.put(store.read(), "+12345678901234567810", A);
        assert store.remove(store.read(), "+12345678901234567810");
        assert store.put(store.read(), "000", B);
        assert store.erase(store.read());
    }

    private void staleAndConcurrent(Path other) throws Exception {
        Snapshot first = store.read();
        assert !new CommandStore(other.toFile()).erase(first);
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> left = new FutureTask<>(() -> { start.await(); return store.put(first, "123", A); });
        FutureTask<Boolean> right = new FutureTask<>(() -> { start.await(); return second.put(first, "456", B); });
        new Thread(left).start();
        new Thread(right).start();
        start.countDown();
        assert left.get() ^ right.get();
        Snapshot single = store.read();
        assert single.tags.size() == 1;
        String key = single.tags.keySet().iterator().next();
        assert second.put(single, key, single.tags.get(key));
        int writes = AtomicFile.starts;
        assert !store.erase(single);
        assert !store.remove(single, key);
        assert !store.enable(single, "magic", false);
        assert !store.put(single, "789", B);
        assert AtomicFile.starts == writes;
        assert store.erase(store.read());
    }

    private void failures() throws Exception {
        CommandStore unavailableDirectory = new CommandStore((File) null);
        Snapshot missing = unavailableDirectory.read();
        assert missing.damaged && !unavailableDirectory.erase(missing);
        Snapshot previous = store.read();
        Files.delete(base);
        assert !store.put(previous, "123", A) && !Files.exists(base);
        assert store.put(store.read(), "123", A);
        Snapshot before = store.read();
        byte[] original = Files.readAllBytes(base);
        AtomicFile.failRead = true;
        Snapshot unavailable = store.read();
        assert unavailable.damaged && unavailable.tags.isEmpty();
        assert !store.erase(unavailable) && !store.erase(before);
        AtomicFile.failRead = false;
        assert !store.erase(unavailable);
        AtomicFile.failWrite = true;
        assert !store.put(before, "123", B);
        assert AtomicFile.rollbacks == 1 && !Files.exists(Paths.get(base + ".new"));
        AtomicFile.failWrite = false;
        AtomicFile.dropCommit = true;
        assert !store.erase(before);
        AtomicFile.dropCommit = false;
        assert Arrays.equals(original, Files.readAllBytes(base));
        Files.move(base, Paths.get(base + ".bak"));
        assert Arrays.equals(A, second.read().tags.get("123"));
        assert store.put(before, "456", B);
    }

    // Recompute the checksum so malformed records actually reach the binary decoder.
    private static byte[] signed(byte[] bytes) throws Exception {
        int end = bytes.length - 32;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(bytes, 0, end);
        System.arraycopy(sha.digest(), 0, bytes, end, 32);
        return bytes;
    }

    private void damaged(byte[] data) throws Exception {
        Files.write(base, data);
        int writes = AtomicFile.starts;
        Snapshot bad = store.read();
        assert bad.damaged && bad.tags.isEmpty() && !bad.answer && !bad.magic;
        assert !store.put(bad, "123", B) && !store.remove(bad, "123") && !store.enable(bad, "magic", false);
        assert writes == AtomicFile.starts && Arrays.equals(data, Files.readAllBytes(base));
        assert store.erase(bad);
        assert !store.read().damaged && store.read().tags.isEmpty();
    }

    private void corruption() throws Exception {
        Snapshot good = store.read();
        byte[] original = Files.readAllBytes(base); // Header, 123/A, 456/B, SHA-256
        Files.write(base, new byte[]{1});
        Snapshot bad = store.read();
        Files.write(base, new byte[]{2});
        assert !store.erase(bad) && !store.erase(good);
        Files.write(base, original);
        assert !store.erase(bad);
        damaged(new byte[0]);
        damaged(new byte[300000]);
        damaged(Arrays.copyOf(original, original.length - 1));
        byte[] flipped = original.clone();
        flipped[29] ^= 1;
        damaged(flipped);
        for (int offset : new int[]{3, 20, 21, 22, 23, 26, 28}) {
            byte[] malformed = original.clone();
            malformed[offset] = (byte) 255;
            damaged(signed(malformed));
        }
        byte[] duplicate = original.clone();
        System.arraycopy(original, 23, duplicate, 31, 3);
        damaged(signed(duplicate));
        byte[] impossible = original.clone();
        impossible[20] = 3;
        damaged(signed(impossible));
        damaged(signed(Arrays.copyOf(original, original.length + 1)));
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        CommandStoreTest test = new CommandStoreTest(Files.createDirectory(root.resolve("private")));
        test.keysAndOptions();
        test.capacity();
        test.staleAndConcurrent(Files.createDirectory(root.resolve("other")));
        test.failures();
        test.corruption();
        System.out.println("PASS CommandStore keys, options, capacity, concurrency, stale edits, I/O and corruption");
    }
}
