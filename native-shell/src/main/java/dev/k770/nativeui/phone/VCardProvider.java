package dev.k770.nativeui.phone;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Process-local snapshots for the non-exported, read-grant-only contact provider. */
public final class VCardProvider extends ContentProvider {
    private static final String NAME = "Contact.vcf";
    private static final int MAX_GRANTS = 8;
    private static final long LIFETIME_MS = 10 * 60_000L;
    private static final LinkedHashMap<Uri, Card> CARDS = new LinkedHashMap<>();
    private static final Handler CLEANUP = new Handler(Looper.getMainLooper());
    // No queue of payloads behind stalled recipients.
    private static final ThreadPoolExecutor WRITERS = new ThreadPoolExecutor(
            0, MAX_GRANTS, 10, TimeUnit.SECONDS, new SynchronousQueue<>(), task -> {
                Thread thread = new Thread(task, "vcard-pipe");
                thread.setDaemon(true);
                return thread;
            });

    private static final class Card {
        final byte[] bytes;
        final long expires = SystemClock.elapsedRealtime() + LIFETIME_MS;
        final Runnable cleanup;

        Card(Uri uri, byte[] payload) {
            bytes = payload.clone();
            cleanup = () -> cancel(uri);
        }
    }

    static synchronized Uri grant(Context context, byte[] payload) throws IOException {
        if (context == null || payload == null || payload.length == 0 || payload.length > 1024 * 1024)
            throw new IOException("Invalid contact attachment.");
        Uri uri = new Uri.Builder().scheme("content").authority(context.getPackageName() + ".vcards")
                .appendPath(UUID.randomUUID().toString()).appendPath(NAME).build();
        Card card = new Card(uri, payload);
        if (!CLEANUP.postDelayed(card.cleanup, LIFETIME_MS)) throw new IOException("Sharing unavailable.");
        if (CARDS.size() >= MAX_GRANTS) cancel(CARDS.keySet().iterator().next());
        CARDS.put(uri, card);
        return uri;
    }

    static synchronized void cancel(Uri uri) {
        Card card = CARDS.remove(uri);
        if (card != null) CLEANUP.removeCallbacks(card.cleanup);
    }

    private static synchronized Card lookup(Uri uri) {
        Card card = CARDS.get(uri);
        // Handler delays use uptime. Enforce expiry across sleep even before cleanup runs.
        if (card != null && SystemClock.elapsedRealtime() >= card.expires) {
            cancel(uri);
            return null;
        }
        return card;
    }

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        return lookup(uri) == null ? null : "text/x-vcard";
    }

    @Override public Cursor query(Uri uri, String[] columns, String selection, String[] args, String order) {
        Card card = lookup(uri);
        if (columns == null) columns = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        if (card != null) {
            MatrixCursor.RowBuilder row = cursor.newRow();
            for (String column : columns) {
                if (OpenableColumns.DISPLAY_NAME.equals(column)) row.add(NAME);
                else if (OpenableColumns.SIZE.equals(column)) row.add((long) card.bytes.length);
                else row.add(null);
            }
        }
        return cursor;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Card card = lookup(uri);
        if (card == null || !"r".equals(mode)) throw new FileNotFoundException("No read grant.");
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createReliablePipe();
            try {
                ParcelFileDescriptor output = pipe[1];
                WRITERS.execute(() -> write(output, card));
                return pipe[0];
            } catch (RuntimeException rejected) {
                try { pipe[1].close(); } finally { pipe[0].close(); }
                throw rejected;
            }
        } catch (IOException | RuntimeException unavailable) {
            throw new FileNotFoundException("Contact unavailable.");
        }
    }

    private static void write(ParcelFileDescriptor output, Card card) {
        try (ParcelFileDescriptor owned = output) {
            try {
                StructPollfd target = new StructPollfd();
                target.fd = owned.getFileDescriptor();
                target.events = (short) OsConstants.POLLOUT;
                StructPollfd[] targets = {target};
                int offset = 0;
                while (offset < card.bytes.length) {
                    // Bound idle time even for a recipient that never drains the pipe.
                    long remaining = Math.min(30_000L, card.expires - SystemClock.elapsedRealtime());
                    if (remaining <= 0 || Os.poll(targets, (int) remaining) == 0
                            || (target.revents & OsConstants.POLLOUT) == 0)
                        throw new IOException("Reader unavailable.");
                    // This is the only writer. After POLLOUT, keep the write within
                    // Linux PIPE_BUF so it cannot block waiting for more capacity.
                    int count = Os.write(target.fd, card.bytes, offset,
                            Math.min(4096, card.bytes.length - offset));
                    if (count <= 0) throw new IOException("No progress.");
                    offset += count;
                }
            } catch (ErrnoException | IOException failure) {
                owned.closeWithError("Contact transfer interrupted.");
            }
        } catch (IOException ignored) {
            // The recipient may have closed its end early.
        }
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String where, String[] args) {
        throw new UnsupportedOperationException();
    }
    @Override public int delete(Uri uri, String where, String[] args) { throw new UnsupportedOperationException(); }
}
