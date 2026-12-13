package android.os;

import java.io.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class ParcelFileDescriptor implements Closeable {
    private static final ConcurrentHashMap<FileDescriptor, PipedOutputStream> sinks = new ConcurrentHashMap<>();
    public static final AtomicInteger errors = new AtomicInteger();
    private final FileDescriptor fd = new FileDescriptor();
    private final PipedInputStream input;

    private ParcelFileDescriptor(PipedInputStream input) { this.input = input; }

    public static ParcelFileDescriptor[] createReliablePipe() throws IOException {
        PipedInputStream input = new PipedInputStream(8192);
        ParcelFileDescriptor write = new ParcelFileDescriptor(null);
        sinks.put(write.fd, new PipedOutputStream(input));
        return new ParcelFileDescriptor[]{new ParcelFileDescriptor(input), write};
    }

    public FileDescriptor getFileDescriptor() { return fd; }
    public InputStream stream() { return input; }
    public static int activeWriters() { return sinks.size(); }
    public static OutputStream sink(FileDescriptor fd) { return sinks.get(fd); }
    public void closeWithError(String message) throws IOException {
        errors.incrementAndGet();
        close();
    }
    public void close() throws IOException {
        if (input != null) input.close();
        OutputStream sink = sinks.remove(fd);
        if (sink != null) sink.close();
    }
}
