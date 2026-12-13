package dev.k770.nativeui.phone;

import android.Manifest;
import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.os.CancellationSignal;
import android.provider.SimPhonebookContract.ElementaryFiles;
import android.provider.SimPhonebookContract.SimRecords;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Passive SIM phonebook snapshots. Call on the phone worker with contacts access. */
final class SimBook {
    private SimBook() {}

    static final class Entry {
        final int slot;
        final String name, number;
        Entry(int slot, String name, String number) {
            this.slot = slot;
            this.name = name;
            this.number = number;
        }
    }

    private static final int MAX_FILES = 32, MAX_ROWS = 4096;
    // A provider can ignore CancellationSignal. Bound both the caller's wait and
    // the number of outstanding provider calls even when the user retries.
    private static final ThreadPoolExecutor PROVIDER = new ThreadPoolExecutor(
            1, 1, 15, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), work -> {
                Thread thread = new Thread(work, "SIM phonebook");
                thread.setDaemon(true);
                return thread;
            });
    static { PROVIDER.allowCoreThreadTimeOut(true); }

    static List<Entry> read(Context context, boolean service) throws IOException {
        if (Build.VERSION.SDK_INT < 31) throw new IOException("SIM phonebook unsupported");
        if (Thread.currentThread().isInterrupted()) throw new IOException("SIM read cancelled");
        try {
            if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                    != PackageManager.PERMISSION_GRANTED) throw new IOException("Contacts access required");
            ContentResolver resolver = context.getContentResolver();
            CancellationSignal signal = new CancellationSignal();
            FutureTask<List<Entry>> task = new FutureTask<>(() -> query(resolver, service, signal));
            PROVIDER.execute(task);
            try {
                return task.get(10, TimeUnit.SECONDS);
            } catch (InterruptedException | TimeoutException stopped) {
                if (stopped instanceof InterruptedException) Thread.currentThread().interrupt();
                task.cancel(true);
                PROVIDER.remove(task);
                signal.cancel();
                throw new IOException("SIM read cancelled or timed out");
            }
        } catch (RuntimeException | ExecutionException failure) {
            // Provider exceptions can contain subscription URIs or contact details.
            throw new IOException("SIM phonebook unavailable");
        }
    }

    @TargetApi(31)
    private static List<Entry> query(ContentResolver resolver, boolean service,
                                     CancellationSignal signal) throws IOException {
        int wanted = service ? ElementaryFiles.EF_SDN : ElementaryFiles.EF_ADN;
        Map<Integer, Integer> subscriptions = new TreeMap<>();
        String[] files = {ElementaryFiles.SLOT_INDEX, ElementaryFiles.SUBSCRIPTION_ID, ElementaryFiles.EF_TYPE};
        try (Cursor cursor = resolver.query(ElementaryFiles.CONTENT_URI, files, null, null, null, signal)) {
            int count = size(cursor, MAX_FILES);
            int slotColumn = cursor.getColumnIndexOrThrow(ElementaryFiles.SLOT_INDEX);
            int idColumn = cursor.getColumnIndexOrThrow(ElementaryFiles.SUBSCRIPTION_ID);
            int typeColumn = cursor.getColumnIndexOrThrow(ElementaryFiles.EF_TYPE);
            for (int i = 0; i < count; i++) {
                next(cursor, signal);
                if (integer(cursor, typeColumn) != wanted) continue;
                int slot = integer(cursor, slotColumn) + 1;
                int id = integer(cursor, idColumn);
                if (slot > MAX_FILES || subscriptions.containsKey(slot) || subscriptions.containsValue(id))
                    throw new IOException("Invalid SIM mapping");
                subscriptions.put(slot, id);
            }
        }

        List<Entry> entries = new ArrayList<>();
        int remaining = MAX_ROWS;
        for (Map.Entry<Integer, Integer> sim : subscriptions.entrySet()) {
            signal.throwIfCanceled();
            String[] columns = {SimRecords.NAME, SimRecords.PHONE_NUMBER};
            try (Cursor cursor = resolver.query(SimRecords.getContentUri(sim.getValue(), wanted),
                    columns, null, null, null, signal)) {
                int count = size(cursor, remaining);
                remaining -= count;
                int nameColumn = cursor.getColumnIndexOrThrow(SimRecords.NAME);
                int numberColumn = cursor.getColumnIndexOrThrow(SimRecords.PHONE_NUMBER);
                for (int i = 0; i < count; i++) {
                    next(cursor, signal);
                    String name = line(cursor, nameColumn, 256);
                    String number = line(cursor, numberColumn, 128);
                    if (!name.isEmpty() || !number.isEmpty())
                        entries.add(new Entry(sim.getKey(), name, number));
                }
            }
        }
        signal.throwIfCanceled();
        return entries;
    }

    private static int size(Cursor cursor, int limit) throws IOException {
        if (cursor == null) throw new IOException("SIM query failed");
        int count = cursor.getCount();
        if (count < 0 || count > limit) throw new IOException("Invalid SIM row count");
        return count;
    }

    private static void next(Cursor cursor, CancellationSignal signal) throws IOException {
        signal.throwIfCanceled();
        if (!cursor.moveToNext()) throw new IOException("Incomplete SIM cursor");
    }

    private static int integer(Cursor cursor, int column) throws IOException {
        if (cursor.getType(column) != Cursor.FIELD_TYPE_INTEGER) throw new IOException("Invalid SIM field");
        long value = cursor.getLong(column);
        if (value < 0 || value >= Integer.MAX_VALUE) throw new IOException("Invalid SIM value");
        return (int) value;
    }

    private static String line(Cursor cursor, int column, int limit) throws IOException {
        int type = cursor.getType(column);
        if (type == Cursor.FIELD_TYPE_NULL) return "";
        if (type != Cursor.FIELD_TYPE_STRING) throw new IOException("Invalid SIM text");
        String text = cursor.getString(column);
        if (text == null || text.length() > limit) throw new IOException("Invalid SIM text length");
        for (int i = 0; i < text.length(); ) {
            int ch = text.codePointAt(i);
            if (Character.isISOControl(ch) || Character.getType(ch) == Character.SURROGATE
                    || ch == 0x061c || ch == 0x200e || ch == 0x200f
                    || ch >= 0x2028 && ch <= 0x202e || ch >= 0x2066 && ch <= 0x2069)
                throw new IOException("Invalid SIM text character");
            i += Character.charCount(ch);
        }
        return text.trim();
    }
}
