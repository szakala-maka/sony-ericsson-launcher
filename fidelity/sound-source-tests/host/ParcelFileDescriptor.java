package android.os;

import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.IOException;

public class ParcelFileDescriptor implements Closeable {
    public static int live;
    public static boolean error, failDup, failProviderClose;
    public static CancellationSignal cancelOnDup;
    private final FileDescriptor fd;
    private boolean closed;
    public ParcelFileDescriptor() { this(FileDescriptor.in); }
    private ParcelFileDescriptor(FileDescriptor fd) { this.fd = fd; live++; }
    public static ParcelFileDescriptor dup(FileDescriptor fd) throws IOException {
        if (fd != FileDescriptor.in) throw new AssertionError("wrong dup");
        if (failDup) throw new IOException("dup failed");
        if (cancelOnDup != null) cancelOnDup.cancel();
        return new ParcelFileDescriptor(FileDescriptor.out);
    }
    public FileDescriptor getFileDescriptor() {
        if (closed) throw new AssertionError("already closed");
        return fd;
    }
    // Force the legacy fdinfo path to be unavailable on every host.
    public int getFd() { return Integer.MAX_VALUE; }
    public void checkError() throws IOException {
        if (error) throw new IOException("provider error");
    }
    public void close() throws IOException {
        if (closed) throw new AssertionError("double close");
        closed = true;
        live--;
        if (failProviderClose && fd == FileDescriptor.in) throw new IOException("provider close failed");
    }
}
