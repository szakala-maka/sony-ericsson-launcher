package dev.k770.nativeui.phone;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.system.Os;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.*;

public final class VCardProviderTest {
    private static final VCardProvider PROVIDER = new VCardProvider();
    private static final Context CONTEXT = new Context(PROVIDER);
    private static final ContentResolver RESOLVER = CONTEXT.getContentResolver();
    private static final byte[] CARD = ("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Test \u00c9\r\nEND:VCARD\r\n")
            .getBytes(StandardCharsets.UTF_8);

    private interface Action { void run() throws Exception; }

    private static void expect(Class<? extends Exception> type, Action action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Expected " + type);
        } catch (Exception failure) {
            if (!type.isInstance(failure)) throw failure;
        }
    }

    private static void denied(Uri uri) throws Exception {
        assert RESOLVER.getType(uri) == null;
        try (Cursor cursor = RESOLVER.query(uri, null, null, null, null)) {
            assert cursor.getCount() == 0;
        }
        expect(FileNotFoundException.class, () -> RESOLVER.openInputStream(uri));
    }

    private static void read(Uri uri, byte[] expected) throws IOException {
        try (InputStream input = RESOLVER.openInputStream(uri)) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[1637];
            int length;
            while ((length = input.read(buffer)) != -1) data.write(buffer, 0, length);
            assert Arrays.equals(expected, data.toByteArray());
        }
    }

    private static void sharing() throws Exception {
        expect(IOException.class, () -> VCardProvider.grant(null, CARD));
        for (byte[] invalid : new byte[][]{null, new byte[0], new byte[1024 * 1024 + 1]})
            expect(IOException.class, () -> VCardProvider.grant(CONTEXT, invalid));
        assert Handler.pending.isEmpty();

        byte[] source = CARD.clone();
        Uri grant = VCardProvider.grant(CONTEXT, source);
        Arrays.fill(source, (byte) 0);
        String raw = grant.toString();
        assert raw.matches("content://test\\.contacts\\.vcards/[a-f0-9-]{36}/Contact\\.vcf");
        Uri copy = Uri.parse(raw);
        assert "text/x-vcard".equals(RESOLVER.getType(copy));
        try (Cursor cursor = RESOLVER.query(copy, null, null, null, null)) {
            assert Arrays.equals(cursor.getColumnNames(), new String[]{"_display_name", "_size"});
            assert cursor.getCount() == 1 && cursor.moveToFirst();
            assert "Contact.vcf".equals(cursor.getString(0)) && cursor.getLong(1) == CARD.length;
        }
        String[] columns = {"_size", "_data", "_display_name"};
        try (Cursor cursor = RESOLVER.query(copy, columns, null, null, null)) {
            assert cursor.moveToFirst() && Arrays.equals(cursor.getColumnNames(), columns);
            assert cursor.getLong(0) == CARD.length && cursor.isNull(1);
            assert "Contact.vcf".equals(cursor.getString(2));
        }
        for (String mode : new String[]{null, "", "R", "w", "wt", "wa", "rw", "rwt", "rt"})
            expect(FileNotFoundException.class, () -> RESOLVER.openFileDescriptor(copy, mode));
        expect(UnsupportedOperationException.class, () -> PROVIDER.insert(copy, null));
        expect(UnsupportedOperationException.class, () -> PROVIDER.delete(copy, null, null));
        expect(UnsupportedOperationException.class, () -> PROVIDER.update(copy, null, null, null));

        denied(null);
        for (String altered : new String[]{raw + "?x", raw + "#part", raw + "/", raw + "/child",
                raw.replace("Contact", "%43ontact"), raw.replace("Contact", "Other"),
                raw.replace("test.contacts", "foreign"), raw.replace("content:", "file:"),
                raw.replace("/Contact", "/../Contact"), raw.replace(".vcards/", ".vcards//")}) {
            Uri other = Uri.parse(altered);
            denied(other);
            VCardProvider.cancel(other);
        }
        read(copy, CARD);
        read(grant, CARD);
        VCardProvider.cancel(copy);
        VCardProvider.cancel(grant);
        VCardProvider.cancel(null);
        denied(grant);
        assert Handler.pending.isEmpty();
    }

    private static void lifetime() throws Exception {
        Uri[] cards = new Uri[9];
        for (int i = 0; i < 9; i++) cards[i] = VCardProvider.grant(CONTEXT, CARD);
        assert Handler.pending.size() == 8;
        denied(cards[0]);
        for (int i = 1; i < 9; i++) {
            assert RESOLVER.getType(cards[i]) != null;
            VCardProvider.cancel(cards[i]);
        }
        assert Handler.pending.isEmpty();

        Uri older = VCardProvider.grant(CONTEXT, CARD);
        SystemClock.now += 599_999;
        read(older, CARD);
        Uri newer = VCardProvider.grant(CONTEXT, CARD);
        SystemClock.now++;
        denied(older); // elapsed time advanced while handler callbacks were paused
        assert Handler.pending.size() == 1;
        read(newer, CARD);
        SystemClock.now += 599_999;
        Handler.pending.get(0).run();
        assert Handler.pending.isEmpty();
        denied(newer);
    }

    private static void parallelReads() throws Exception {
        byte[] large = new byte[1024 * 1024];
        new Random(20).nextBytes(large);
        Uri full = VCardProvider.grant(CONTEXT, large);
        Uri small = VCardProvider.grant(CONTEXT, CARD);
        ExecutorService workers = Executors.newFixedThreadPool(4);
        try {
            Callable<Void> big = () -> { read(full, large); return null; };
            Callable<Void> tiny = () -> { read(small, CARD); return null; };
            for (Future<Void> task : workers.invokeAll(Arrays.asList(big, tiny, big, tiny))) task.get();
        } finally {
            workers.shutdownNow();
            VCardProvider.cancel(full);
            VCardProvider.cancel(small);
        }
        denied(full);
        denied(small);
    }

    private static void stalledReaders() throws Exception {
        Uri uri = VCardProvider.grant(CONTEXT, CARD);
        InputStream[] inputs = new InputStream[8];
        Os.stalled = true;
        try {
            for (int i = 0; i < inputs.length; i++) inputs[i] = RESOLVER.openInputStream(uri);
            assert Os.waiting.await(5, TimeUnit.SECONDS);
            expect(FileNotFoundException.class, () -> RESOLVER.openInputStream(uri));
            assert ParcelFileDescriptor.activeWriters() == inputs.length;
        } finally {
            Os.stalled = false;
            Os.release.countDown();
        }
        for (InputStream input : inputs) {
            try (InputStream reader = input) { assert reader.read() == -1; }
        }
        assert ParcelFileDescriptor.errors.get() == inputs.length;
        assert ParcelFileDescriptor.activeWriters() == 0;
        read(uri, CARD);
        VCardProvider.cancel(uri);
    }

    public static void main(String[] args) throws Exception {
        sharing();
        lifetime();
        parallelReads();
        stalledReaders();
        assert Handler.pending.isEmpty() && ParcelFileDescriptor.activeWriters() == 0;
        System.out.println("PASS VCardProvider sharing, exact grants, limits, expiry and concurrent readback");
    }
}
