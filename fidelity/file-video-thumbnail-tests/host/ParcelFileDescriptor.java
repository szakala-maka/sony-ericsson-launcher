package android.os;

import java.io.FileDescriptor;
import java.io.IOException;

public final class ParcelFileDescriptor implements java.io.Closeable {
    public static ParcelFileDescriptor copy;
    public boolean error, closed;
    public static ParcelFileDescriptor dup(FileDescriptor fd) {
        if (fd != FileDescriptor.in) throw new AssertionError("Unexpected dup");
        return copy = new ParcelFileDescriptor();
    }
    public FileDescriptor getFileDescriptor() { return FileDescriptor.in; }
    public void checkError() throws IOException {
        if (error) throw new IOException("Provider stream error");
    }
    public void close() {
        if (closed) throw new AssertionError("Double close");
        closed = true;
    }
}
