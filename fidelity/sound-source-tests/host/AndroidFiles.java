package dev.k770.nativeui.files;

import android.content.Context;
import android.os.CancellationSignal;
import java.io.Closeable;
import java.io.IOException;

final class AndroidFiles implements Closeable {
    static FilesTransfer.Info before, after;
    static int queries;
    static boolean failClose;

    AndroidFiles(Context context, CancellationSignal cancellation) {
        if (context.getContentResolver().signal != cancellation) throw new AssertionError("query signal");
    }
    static boolean direct(String value) { return value.startsWith("/"); }
    FilesTransfer.Info info(String uri) {
        FilesTransfer.Info item = ++queries == 1 ? before : after;
        if (!uri.equals(item.uri)) throw new AssertionError("wrong handle");
        return item;
    }
    public void close() throws IOException {
        if (failClose) throw new IOException("store close failed");
    }
}
