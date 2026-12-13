package dev.k770.nativeui.files;

import android.content.Context;
import android.os.CancellationSignal;

/** Simulate the worker's existing mount and its version check on a Windows host. */
final class AndroidFiles implements java.io.Closeable {
    static FilesTransfer.Info current;
    AndroidFiles(Context context, CancellationSignal signal) {}
    static boolean direct(String value) { return value.startsWith("/"); }
    FilesTransfer.Info info(String path) {
        if (!current.uri.equals(path)) throw new AssertionError("Wrong path");
        return current;
    }
    public void close() {}
}
