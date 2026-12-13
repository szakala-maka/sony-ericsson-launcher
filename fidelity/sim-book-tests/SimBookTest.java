package dev.k770.nativeui.phone;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.provider.SimPhonebookContract.ElementaryFiles;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class SimBookTest {
    private static final String[] FILES = {"ef_type", "subscription_id", "slot_index"};
    private static final String[] RECORDS = {"phone_number", "name"};
    private static final int ADN = 1, FDN = 2, SDN = 3;

    private static Object[] row(Object... fields) { return fields; }

    private static class Rows implements Cursor {
        final String[] columns;
        final Object[][] data;
        int position = -1;
        boolean closed;
        Rows(String[] columns, Object[]... data) { this.columns = columns; this.data = data; }
        public int getCount() { return data.length; }
        public int getColumnIndexOrThrow(String column) {
            int index = Arrays.asList(columns).indexOf(column);
            if (index < 0) throw new IllegalArgumentException("missing column");
            return index;
        }
        public boolean moveToNext() { return ++position < data.length; }
        public int getType(int column) {
            Object value = data[position][column];
            return value == null ? 0 : value instanceof Number ? 1 : 3;
        }
        public long getLong(int column) { return ((Number) data[position][column]).longValue(); }
        public String getString(int column) { return (String) data[position][column]; }
        public void close() { assert !closed; closed = true; }
    }

    private interface Reply { Rows query(Uri uri, CancellationSignal signal); }

    private static final class Phone extends Context {
        boolean granted = true;
        AssertionError providerAssertion;
        final ArrayDeque<Reply> replies = new ArrayDeque<>();
        Rows last;
        final ContentResolver resolver = new ContentResolver() {
            public Cursor query(Uri uri, String[] projection, String selection, String[] args,
                                String order, CancellationSignal signal) {
                try {
                    assert last == null || last.closed;
                    assert selection == null && args == null && order == null && signal != null;
                    String[] expected = uri == ElementaryFiles.CONTENT_URI ? FILES : RECORDS;
                    assert projection.length == expected.length;
                    assert Arrays.asList(projection).containsAll(Arrays.asList(expected));
                    if (replies.isEmpty()) throw new AssertionError("Unexpected provider query");
                    last = replies.remove().query(uri, signal);
                    return last;
                } catch (AssertionError failure) {
                    providerAssertion = failure;
                    throw failure;
                }
            }
        };
        public int checkSelfPermission(String permission) {
            assert permission.equals("android.permission.READ_CONTACTS");
            return granted ? 0 : -1;
        }
        public ContentResolver getContentResolver() {
            assert granted && Build.VERSION.SDK_INT >= 31;
            return resolver;
        }
        Phone files(Object[]... data) {
            replies.add((uri, signal) -> {
                assert uri == ElementaryFiles.CONTENT_URI;
                return new Rows(FILES, data);
            });
            return this;
        }
        Phone records(int subscription, int type, Object[]... data) {
            replies.add((uri, signal) -> {
                assert uri.subscription == subscription && uri.type == type;
                return new Rows(RECORDS, data);
            });
            return this;
        }
        Phone then(Reply reply) { replies.add(reply); return this; }
        void done() {
            if (providerAssertion != null) throw providerAssertion;
            assert replies.isEmpty();
            assert last == null || last.closed;
        }
    }

    private static void unavailable(Phone phone) throws Exception {
        try {
            SimBook.read(phone, false);
            throw new AssertionError("Unexpected success");
        } catch (IOException expected) {
            assert !expected.getMessage().contains("private");
            assert expected.getCause() == null && expected.getSuppressed().length == 0;
        }
        phone.done();
    }

    private static void access() throws Exception {
        Build.VERSION.SDK_INT = 26;
        unavailable(new Phone());
        Build.VERSION.SDK_INT = 31;
        Phone denied = new Phone();
        denied.granted = false;
        unavailable(denied);
        assert SimBook.read(new Phone().files(), false).isEmpty();
        assert SimBook.read(new Phone().files(row(ADN, 70, 0), row(FDN, 70, 0)), true).isEmpty();
        assert SimBook.read(new Phone().files(row(ADN, 70, 0)).records(70, ADN), false).isEmpty();
    }

    private static void books() throws Exception {
        Object[][] files = {row(ADN, 67, 1), row(FDN, 91, 0), row(SDN, 67, 1),
                row(ADN, 91, 0), row(SDN, 91, 0)};
        Phone phone = new Phone().files(files)
                .records(91, ADN, row(" +001 ", "  Zoë \ud83c\udf10 "), row(null, "Name"), row("", null))
                .records(67, ADN, row("001", null), row("001", null));
        List<SimBook.Entry> entries = SimBook.read(phone, false);
        phone.done();
        assert entries.size() == 4;
        assert entries.get(0).slot == 1 && entries.get(0).name.equals("Zoë \ud83c\udf10");
        assert entries.get(0).number.equals("+001");
        assert entries.get(1).number.isEmpty() && entries.get(1).name.equals("Name");
        assert entries.get(2).slot == 2 && entries.get(2).name.isEmpty();
        assert entries.get(2).number.equals("001") && entries.get(3).number.equals("001");
        Build.VERSION.SDK_INT = 35;
        phone = new Phone().files(files).records(91, SDN).records(67, SDN, row("*123#", "Service"));
        entries = SimBook.read(phone, true);
        phone.done();
        assert entries.size() == 1 && entries.get(0).number.equals("*123#") && entries.get(0).slot == 2;
    }

    private static Phone single() { return new Phone().files(row(ADN, 70, 0)); }

    private static void failures() throws Exception {
        unavailable(new Phone().then((uri, signal) -> null));
        unavailable(new Phone().then((uri, signal) -> { throw new SecurityException("private"); }));
        unavailable(single().then((uri, signal) -> new Rows(new String[]{"name"})));
        unavailable(single().then((uri, signal) -> new Rows(RECORDS, row("+100", "private")) {
            public String getString(int column) {
                if (column == 0) throw new IllegalStateException("private");
                return super.getString(column);
            }
        }));
        unavailable(single().then((uri, signal) -> new Rows(RECORDS) {
            public int getCount() { return 1; }
        }));
        unavailable(single().then((uri, signal) -> new Rows(RECORDS) {
            public void close() { super.close(); throw new SecurityException("private"); }
        }));
        unavailable(new Phone().files(row(ADN, 70, 0), row(ADN, 71, 1))
                .records(70, ADN, row("+100", "private")).then((uri, signal) -> null));
        unavailable(single().then((uri, signal) -> { signal.cancel(); return new Rows(RECORDS); }));
        unavailable(new Phone().files(row(ADN, 70, 0), row(ADN, 70, 1)));
        unavailable(new Phone().files(row(ADN, 70, 0), row(ADN, 71, 0)));
        for (Object bad : new Object[]{null, -1, "7", Integer.MAX_VALUE, 1L << 32}) {
            unavailable(new Phone().files(row(ADN, bad, 0)));
            unavailable(new Phone().files(row(ADN, 70, bad)));
        }
        for (Object bad : new Object[]{123, "a\nb", "a\u202eb", "\ud800", new String(new char[257]).replace('\0', 'a')}) {
            unavailable(single().records(70, ADN, row("1", bad)));
            unavailable(single().records(70, ADN, row(bad, "name")));
        }
        unavailable(new Phone().files(new Object[33][]));
        Object[][] full = new Object[4096][];
        Arrays.fill(full, row("1", "Name"));
        assert SimBook.read(single().records(70, ADN, full), false).size() == full.length;
        unavailable(new Phone().files(row(ADN, 70, 0), row(ADN, 71, 1))
                .records(70, ADN, full).records(71, ADN, row("2", "Name")));
    }

    private static void blocked(boolean interrupt) throws Exception {
        CountDownLatch started = new CountDownLatch(1), release = new CountDownLatch(1), cleaned = new CountDownLatch(1);
        AtomicReference<CancellationSignal> active = new AtomicReference<>();
        Phone phone = single().then((uri, signal) -> {
            active.set(signal);
            started.countDown();
            while (true) {
                try { release.await(); break; }
                catch (InterruptedException ignored) { /* simulate an uncooperative provider */ }
            }
            return new Rows(RECORDS, row("1", "Name")) {
                public void close() { super.close(); cleaned.countDown(); }
            };
        });
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread caller = new Thread(() -> {
            try {
                SimBook.read(phone, false);
                failed.set(new AssertionError("Read unexpectedly finished"));
            } catch (IOException expected) {
                if (Thread.currentThread().isInterrupted() != interrupt)
                    failed.set(new AssertionError("Incorrect interruption flag"));
            } catch (Throwable failure) { failed.set(failure); }
        });
        caller.start();
        try {
            assert started.await(3, TimeUnit.SECONDS);
            if (interrupt) caller.interrupt();
            caller.join(interrupt ? 3000 : 15000);
            assert !caller.isAlive() && failed.get() == null;
            assert active.get().cancelled;
        } finally {
            release.countDown();
        }
        assert cleaned.await(3, TimeUnit.SECONDS);
        phone.done();
    }

    public static void main(String[] args) throws Exception {
        access();
        books();
        failures();
        blocked(true);
        blocked(false);
        books();
        System.out.println("PASS SimBook synthetic SIMs, access, validation, failure, cancellation and timeout");
    }
}
