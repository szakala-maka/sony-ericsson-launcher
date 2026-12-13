package dev.k770.nativeui.phone;

import android.util.AtomicFile;
import dev.k770.nativeui.phone.AcceptStore.Snapshot;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static dev.k770.nativeui.phone.AcceptStore.*;

public final class AcceptStoreTest {
    private static final List<String> EMPTY = Collections.emptyList();
    private static final List<String> PAIR = Arrays.asList("5550101", "5550100");
    private final AcceptStore store, second;
    private final Path base;

    private AcceptStoreTest(Path directory) {
        store = new AcceptStore(directory.toFile());
        second = new AcceptStore(directory.toFile());
        base = directory.resolve("accept-calls.bin");
    }

    private static void check(Snapshot actual, int mode, boolean damaged, List<String> numbers) {
        assert actual.mode == mode && actual.damaged == damaged && actual.numbers.equals(numbers);
    }

    private void validation() throws Exception {
        assert ALL == 0 && LIST == 1 && NONE == 2 && MAX == 32;
        Snapshot empty = store.read();
        check(empty, ALL, false, EMPTY);
        assert number("  +1 (202) 555-0101  ").equals("+12025550101");
        assert number("(020)555.0100").equals("0205550100");
        assert number("555 0100").equals("5550100");
        assert number("01234567890123456789").equals("01234567890123456789");
        for (String invalid : new String[]{null, "", " ", "+", "123456", "+123456", "123456789012345678901",
                "++5550100", "555+0100", "(+1)5550100", "-5550100", "5550100.", "555--0100",
                "555(0100", "555)0100", "555()0100", "((555))0100", "*315550100", "5550100#",
                "5550100x12", "5550100 ext 12", "5550100,12", "5550100;12", "5550100/12",
                "tel:5550100", "5550100@host", "5550100\n", "555\t0100", "5550100\u0661", "\uff115550100"}) {
            assert number(invalid).isEmpty() : invalid;
            assert !store.save(empty, LIST, Arrays.asList("5550101", invalid));
        }
        assert !store.save(null, ALL, EMPTY);
        assert !store.save(empty, ALL, null);
        assert !store.save(empty, LIST, EMPTY);
        assert !store.save(empty, -1, PAIR) && !store.save(empty, 3, PAIR);
        assert !store.save(empty, NONE, Arrays.asList("5550100", "555-0100"));
        assert !store.save(empty, ALL, Arrays.asList("+15550100", "+1 (555) 0100"));
        assert !Files.exists(base) && AtomicFile.starts == 0;
        List<String> input = new ArrayList<>(Arrays.asList("555.0101", "(555) 0100"));
        assert store.save(empty, LIST, input);
        input.clear();
        Snapshot list = second.read();
        check(list, LIST, false, PAIR);
        try {
            list.numbers.set(0, "5550102");
            throw new AssertionError("Mutable snapshot");
        } catch (UnsupportedOperationException expected) {}
        assert second.save(list, NONE, list.numbers);
        check(store.read(), NONE, false, PAIR);
        assert store.save(store.read(), ALL, PAIR);
        check(second.read(), ALL, false, PAIR);
        assert store.save(second.read(), NONE, EMPTY);
        check(store.read(), NONE, false, EMPTY);
        assert store.save(store.read(), ALL, EMPTY);
        assert !store.save(empty, LIST, PAIR);
    }

    private void capacity() throws Exception {
        List<String> full = new ArrayList<>();
        for (int i = 0; i < MAX; i++) full.add("+123456789012345678" + (10 + i));
        assert store.save(store.read(), LIST, full);
        check(second.read(), LIST, false, full);
        assert Files.size(base) == 758;
        full.add("5550100");
        assert !store.save(second.read(), ALL, full);
        check(store.read(), LIST, false, full.subList(0, MAX));
    }

    private void contention(Path other) throws Exception {
        Snapshot before = store.read();
        Files.copy(base, other.resolve(base.getFileName()));
        assert !new AcceptStore(other.toFile()).save(before, NONE, EMPTY);
        assert second.save(before, before.mode, before.numbers);
        assert !store.save(before, ALL, EMPTY);
        for (int i = 0; i < 10; i++) {
            Snapshot left = store.read(), right = second.read();
            CountDownLatch start = new CountDownLatch(1);
            FutureTask<Boolean> a = new FutureTask<>(() -> { start.await(); return store.save(left, LIST, PAIR); });
            FutureTask<Boolean> b = new FutureTask<>(() -> { start.await(); return second.save(right, NONE, EMPTY); });
            int writes = AtomicFile.starts;
            new Thread(a).start();
            new Thread(b).start();
            start.countDown();
            boolean won = a.get(10, TimeUnit.SECONDS);
            assert won != b.get(10, TimeUnit.SECONDS);
            check(store.read(), won ? LIST : NONE, false, won ? PAIR : EMPTY);
            assert !store.save(left, ALL, EMPTY) && !second.save(right, ALL, EMPTY);
            assert AtomicFile.starts == writes + 1;
        }
    }

    private void failures() throws Exception {
        AcceptStore unavailable = new AcceptStore((File) null);
        check(unavailable.read(), ALL, true, EMPTY);
        assert !unavailable.save(unavailable.read(), ALL, EMPTY);
        Snapshot deleted = store.read();
        Files.delete(base);
        assert !store.save(deleted, NONE, EMPTY);
        assert store.save(store.read(), LIST, PAIR);
        Snapshot before = store.read();
        byte[] image = Files.readAllBytes(base);
        AtomicFile.failRead = true;
        Snapshot unreadable = second.read();
        check(unreadable, ALL, true, EMPTY);
        assert !store.save(before, NONE, EMPTY) && !store.save(unreadable, ALL, EMPTY);
        AtomicFile.failRead = false;
        assert !store.save(unreadable, ALL, EMPTY);
        AtomicFile.failWrite = true;
        assert !store.save(before, NONE, EMPTY);
        AtomicFile.failWrite = false;
        assert AtomicFile.rollbacks == 1 && !Files.exists(Paths.get(base + ".new"));
        AtomicFile.dropCommit = true;
        assert !store.save(before, LIST, PAIR);
        AtomicFile.dropCommit = false;
        assert Arrays.equals(image, Files.readAllBytes(base));
        Files.move(base, Paths.get(base + ".bak"));
        Files.write(Paths.get(base + ".new"), new byte[]{1});
        check(second.read(), LIST, false, PAIR);
        assert store.save(before, LIST, PAIR);
    }

    // Recompute the checksum to exercise record validation independently of bit flips.
    private static byte[] signed(byte[] bytes) throws Exception {
        int end = bytes.length - 32;
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(bytes, 0, end);
        System.arraycopy(sha.digest(), 0, bytes, end, 32);
        return bytes;
    }

    private void damaged(byte[] data) throws Exception {
        Files.write(base, data);
        Snapshot bad = store.read();
        check(bad, ALL, true, EMPTY);
        int writes = AtomicFile.starts;
        assert !store.save(bad, LIST, PAIR) && !store.save(bad, NONE, EMPTY);
        assert !store.save(bad, ALL, PAIR);
        assert writes == AtomicFile.starts && Arrays.equals(data, Files.readAllBytes(base));
        assert second.save(bad, ALL, EMPTY);
        check(store.read(), ALL, false, EMPTY);
        assert !store.save(bad, ALL, EMPTY);
    }

    private void corruption() throws Exception {
        Snapshot good = store.read();
        byte[] original = Files.readAllBytes(base); // Header, two length-prefixed 7-digit numbers, SHA-256
        Files.write(base, new byte[]{1});
        Snapshot bad = store.read();
        Files.write(base, new byte[]{2});
        assert !store.save(bad, ALL, EMPTY) && !store.save(good, NONE, EMPTY);
        Files.write(base, original);
        assert !store.save(bad, ALL, EMPTY);
        damaged(new byte[0]);
        damaged(new byte[1000000]);
        damaged(Arrays.copyOf(original, original.length - 1));
        byte[] flipped = original.clone();
        flipped[20] = NONE;
        damaged(flipped);
        for (int offset : new int[]{3, 20, 21, 22, 23, 30, 31}) {
            byte[] malformed = original.clone();
            malformed[offset] = (byte) 255;
            damaged(signed(malformed));
        }
        byte[] duplicate = original.clone();
        System.arraycopy(original, 23, duplicate, 31, 7);
        damaged(signed(duplicate));
        byte[] noEntries = Arrays.copyOf(original, 22 + 32);
        noEntries[21] = 0;
        damaged(signed(noEntries));
        damaged(signed(Arrays.copyOf(original, original.length + 1)));
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        AcceptStoreTest test = new AcceptStoreTest(Files.createDirectory(root.resolve("private")));
        test.validation();
        test.capacity();
        test.contention(Files.createDirectory(root.resolve("other")));
        test.failures();
        test.corruption();
        System.out.println("PASS AcceptStore numbers, modes, capacity, stale saves, contention, atomic I/O and corruption");
    }
}
