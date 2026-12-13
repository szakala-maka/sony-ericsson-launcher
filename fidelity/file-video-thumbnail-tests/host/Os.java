package android.system;

import java.io.FileDescriptor;

public final class Os {
    public static StructStat expected, actual;
    public static int opens, closes;
    public static StructStat lstat(String path) { return expected; }
    public static StructStat fstat(FileDescriptor fd) { return actual; }
    public static FileDescriptor open(String path, int flags, int mode) {
        if (!path.equals("/mounted/video.mp4") || flags != (OsConstants.O_RDONLY
                | OsConstants.O_NOFOLLOW | OsConstants.O_NONBLOCK)) throw new AssertionError("Unsafe open");
        opens++;
        return FileDescriptor.in;
    }
    public static void close(FileDescriptor fd) { closes++; }
}
