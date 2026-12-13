package android.content.res;

import android.os.ParcelFileDescriptor;
import java.io.Closeable;
import java.io.FileDescriptor;
import java.io.IOException;

public class AssetFileDescriptor implements Closeable {
    public static final long UNKNOWN_LENGTH = -1;
    private final ParcelFileDescriptor source;
    private final long offset, length;
    public AssetFileDescriptor(ParcelFileDescriptor source, long offset, long length) {
        this.source = source;
        this.offset = offset;
        this.length = length;
    }
    public long getStartOffset() { return offset; }
    public long getDeclaredLength() { return length; }
    public FileDescriptor getFileDescriptor() { return source.getFileDescriptor(); }
    public ParcelFileDescriptor getParcelFileDescriptor() { return source; }
    public void close() throws IOException { source.close(); }
}
