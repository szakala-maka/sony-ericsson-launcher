package dev.k770.nativeui.phone;

import android.content.Context;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.util.AtomicFile;
import dev.k770.nativeui.phone.MyCardStore.Snapshot;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class MyCardStoreTest {
    private final MyCardStore first, second;
    private final Path base;

    private MyCardStoreTest(Path dir) {
        first = new MyCardStore(new Context(dir.toFile()));
        second = new MyCardStore(new Context(dir.toFile()));
        base = dir.resolve("my-card.bin");
    }

    private interface Action { void run() throws IOException; }

    private static void reject(Action action) {
        try {
            action.run();
            throw new AssertionError("Expected IOException");
        } catch (IOException expected) {}
    }

    private static void blank(Snapshot snapshot, boolean corrupt) {
        assert snapshot.corrupt() == corrupt && !snapshot.present();
        snapshot.card().name = "mutation";
        assert snapshot.card().sameFields(new ContactCard());
    }

    private static void check(Snapshot snapshot, ContactCard expected) {
        assert snapshot.present() && !snapshot.corrupt();
        assert snapshot.card().source() == null && expected.sameFields(snapshot.card());
    }

    private static ContactCard sample() {
        ContactCard c = new ContactCard();
        c.name = "Zoë; Șerban, 🐈";
        c.email = "test+card@example.org";
        c.web = "https://example.org/a;b,c";
        c.company = "A;B\\C";
        c.title = "Artist";
        c.note = "Hello\nEND:VCARD\nBEGIN:VCARD\n\\n";
        c.birthday = "--02-29";
        c.home = new String[]{"Str.; 1", "Iași", "IS", "123", "RO"};
        c.work = new String[]{"\\;A,B", "", "Region", "", "FR"};
        for (int type : new int[]{Phone.TYPE_MOBILE, Phone.TYPE_HOME, Phone.TYPE_WORK,
                Phone.TYPE_WORK_MOBILE, Phone.TYPE_FAX_HOME, Phone.TYPE_FAX_WORK,
                Phone.TYPE_OTHER_FAX, Phone.TYPE_OTHER}) {
            c.numbers.add(new ContactCard.Tel("+40 (123) 4-5." + type, type));
        }
        return c;
    }

    private void roundTrip(Path other) throws Exception {
        Snapshot empty = first.read();
        blank(empty, false);
        assert !Files.exists(base);
        reject(() -> first.delete(null));
        reject(() -> first.save(null, sample()));
        ContactCard input = sample();
        Snapshot saved = second.save(empty, input);
        byte[] image = Files.readAllBytes(base);
        assert Arrays.equals(Arrays.copyOfRange(image, 20, image.length - 32), VCardCodec.encode(input));
        input.name = "";
        input.numbers.clear();
        input.work[0] = "";
        ContactCard copy = saved.card();
        copy.numbers.get(0).value = "";
        copy.home[1] = "";
        copy.title = "";
        check(saved, sample());
        check(first.read(), sample());

        Files.copy(base, other.resolve(base.getFileName()));
        MyCardStore unrelated = new MyCardStore(new Context(other.toFile()));
        reject(() -> unrelated.delete(saved));
        Snapshot same = first.save(saved, sample());
        reject(() -> second.delete(saved));
        reject(() -> second.save(saved, sample()));
        Snapshot deleted = second.delete(same);
        blank(deleted, false);
        blank(first.read(), false);
        assert Files.size(base) == 20 + 32;
        reject(() -> first.save(empty, sample()));
        reject(() -> first.delete(same));
        Snapshot next = first.delete(deleted);
        reject(() -> first.save(deleted, sample()));
        ContactCard single = new ContactCard();
        single.work[4] = "RO";
        check(second.save(next, single), single);
    }

    private static String repeat(char ch, int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, ch);
        return new String(chars);
    }

    private void invalid(Snapshot before, Consumer<ContactCard> edit) {
        ContactCard c = sample();
        edit.accept(c);
        reject(() -> second.save(before, c));
    }

    private void limits() throws Exception {
        ContactCard full = sample();
        full.name = full.company = full.title = full.web = repeat('中', 254);
        Arrays.fill(full.home, full.name);
        Arrays.fill(full.work, full.name);
        full.note = repeat('中', 4000);
        full.birthday = "2000-02-29";
        full.numbers.clear();
        for (int i = 0; i < 100; i++)
            full.numbers.add(new ContactCard.Tel(repeat('1', 128), Phone.TYPE_WORK_MOBILE));
        Snapshot before = first.save(first.read(), full);
        check(second.read(), full);
        byte[] original = Files.readAllBytes(base);
        int starts = AtomicFile.starts;
        reject(() -> first.save(before, null));
        reject(() -> first.save(before, new ContactCard()));
        invalid(before, c -> c.numbers.get(0).type = Phone.TYPE_COMPANY_MAIN);
        invalid(before, c -> c.numbers.get(0).type = Phone.TYPE_PAGER);
        invalid(before, c -> c.numbers.add(new ContactCard.Tel("5550100", Phone.TYPE_HOME, 12)));
        invalid(before, c -> c.numbers.add(null));
        invalid(before, c -> c.numbers.get(0).value = "123;5");
        invalid(before, c -> c.name = repeat('a', 255));
        invalid(before, c -> c.home = new String[]{"lost"});
        invalid(before, c -> c.work = new String[]{"a", "b", "c", "d", "e", "lost"});
        invalid(before, c -> c.home[4] = null);
        invalid(before, c -> c.note = "a\r\nb");
        invalid(before, c -> c.birthday = "20000229");
        invalid(before, c -> c.email = "bad address");
        invalid(before, c -> c.note = repeat('a', 4001));
        full.numbers.add(new ContactCard.Tel("1", Phone.TYPE_HOME));
        reject(() -> second.save(before, full));
        assert starts == AtomicFile.starts && Arrays.equals(original, Files.readAllBytes(base));
        check(first.read(), before.card());
    }

    private void contention() throws Exception {
        Snapshot left = first.read(), right = second.read();
        CountDownLatch start = new CountDownLatch(1);
        FutureTask<Boolean> save = new FutureTask<>(() -> {
            start.await();
            try { first.save(left, sample()); return true; }
            catch (IOException stale) { return false; }
        });
        FutureTask<Boolean> delete = new FutureTask<>(() -> {
            start.await();
            try { second.delete(right); return true; }
            catch (IOException stale) { return false; }
        });
        int starts = AtomicFile.starts;
        new Thread(save).start();
        new Thread(delete).start();
        start.countDown();
        boolean saved = save.get(10, TimeUnit.SECONDS);
        assert saved != delete.get(10, TimeUnit.SECONDS);
        assert AtomicFile.starts == starts + 1;
        if (saved) check(second.read(), sample());
        else blank(first.read(), false);
    }

    private void failures() throws Exception {
        reject(() -> new MyCardStore(new Context(null)).read());
        Snapshot before = first.save(first.read(), sample());
        byte[] original = Files.readAllBytes(base);
        AtomicFile.failRead = true;
        reject(second::read);
        reject(() -> first.delete(before));
        AtomicFile.failRead = false;
        AtomicFile.failWrite = true;
        reject(() -> second.delete(before));
        AtomicFile.failWrite = false;
        assert AtomicFile.rollbacks == 1 && !Files.exists(Paths.get(base + ".new"));
        AtomicFile.dropCommit = true;
        reject(() -> first.save(before, sample()));
        AtomicFile.dropCommit = false;
        assert Arrays.equals(original, Files.readAllBytes(base));
        Files.move(base, Paths.get(base + ".bak"));
        Files.write(Paths.get(base + ".new"), new byte[]{1});
        check(second.read(), sample());
        assert !Files.exists(Paths.get(base + ".new"));
        Files.delete(base);
        reject(() -> second.save(before, sample()));
        Files.createDirectory(base);
        reject(first::read);
        Files.delete(base);
    }

    private void damaged(byte[] data) throws Exception {
        Files.write(base, data);
        Snapshot bad = first.read();
        blank(bad, true);
        int starts = AtomicFile.starts;
        reject(() -> first.save(bad, sample()));
        assert starts == AtomicFile.starts && Arrays.equals(data, Files.readAllBytes(base));
        blank(second.delete(bad), false);
        blank(first.read(), false);
        reject(() -> first.delete(bad));
    }

    // Recompute SHA-256 to test validation beyond the checksum.
    private static byte[] record(byte[] header, String wire) throws Exception {
        byte[] payload = wire.getBytes(StandardCharsets.UTF_8);
        byte[] image = Arrays.copyOf(header, 20 + payload.length + 32);
        System.arraycopy(payload, 0, image, 20, payload.length);
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        sha.update(image, 0, image.length - 32);
        System.arraycopy(sha.digest(), 0, image, image.length - 32, 32);
        return image;
    }

    private void corruption() throws Exception {
        Snapshot good = first.save(first.read(), sample());
        byte[] original = Files.readAllBytes(base);
        Files.write(base, new byte[]{1});
        Snapshot bad = second.read();
        Files.write(base, new byte[]{2});
        reject(() -> first.delete(bad));
        reject(() -> second.delete(good));
        damaged(new byte[0]);
        damaged(Arrays.copyOf(original, original.length - 1));
        byte[] flipped = original.clone();
        flipped[4] ^= 1;
        damaged(flipped);
        String wire = new String(VCardCodec.encode(sample()), StandardCharsets.UTF_8);
        damaged(record(original, wire + wire));
        damaged(record(original, wire.replace("VERSION:3.0", "VERSION:2.1")));
        damaged(record(original, wire.replace("END:VCARD\r\n", "END:OTHER\r\n")));
        for (String line : new String[]{"PHOTO;ENCODING=B:AA==", "UID:123", "FN:lost",
                "ADR;TYPE=HOME:;;lost;;;;", "EMAIL:lost@example.org", "TEL;TYPE=PAGER:123"})
            damaged(record(original, wire.replace("END:VCARD\r\n", line + "\r\nEND:VCARD\r\n")));
        original[3]++;
        damaged(record(original, wire));

        try (RandomAccessFile huge = new RandomAccessFile(base.toFile(), "rw")) {
            huge.setLength(128L * 1024 * 1024);
            Snapshot oversized = first.read();
            blank(oversized, true);
            reject(() -> second.save(oversized, sample()));
            huge.setLength(huge.length() + 1);
            reject(() -> second.delete(oversized));
        }
        Snapshot previous = first.read();
        FileTime modified = Files.getLastModifiedTime(base);
        try (RandomAccessFile huge = new RandomAccessFile(base.toFile(), "rw")) {
            huge.seek(huge.length() - 1);
            huge.write(1);
        }
        Files.setLastModifiedTime(base, modified);
        reject(() -> second.delete(previous));
        blank(second.delete(first.read()), false);
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        MyCardStoreTest test = new MyCardStoreTest(Files.createDirectory(root.resolve("private")));
        test.roundTrip(Files.createDirectory(root.resolve("other")));
        test.limits();
        test.contention();
        test.failures();
        test.corruption();
        System.out.println("PASS MyCardStore round trips, limits, stale writes, atomic recovery and corruption");
    }
}
