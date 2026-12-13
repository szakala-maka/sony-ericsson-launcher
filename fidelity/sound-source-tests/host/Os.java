package android.system;

import java.io.FileDescriptor;
import java.io.IOException;

public final class Os {
    public static StructStat expected, actual;
    public static int opens, closes, flags;
    public static boolean unseekable, failClose;
    public static StructStat lstat(String path) { return expected; }
    public static StructStat fstat(FileDescriptor fd) { return actual; }
    public static FileDescriptor open(String path, int flags, int mode) {
        if (!path.equals("/mounted/song.mp3") || flags != (OsConstants.O_RDONLY
                | OsConstants.O_NOFOLLOW | OsConstants.O_NONBLOCK) || mode != 0)
            throw new AssertionError("unsafe path open");
        opens++;
        return FileDescriptor.in;
    }
    public static void close(FileDescriptor fd) throws IOException {
        if (fd != FileDescriptor.in) throw new AssertionError("wrong close");
        closes++;
        if (failClose) throw new IOException("raw close failed");
    }
    public static int fcntlInt(FileDescriptor fd, int cmd, int arg) {
        if (cmd != OsConstants.F_GETFL || arg != 0) throw new AssertionError("wrong flags request");
        return flags;
    }
    public static long lseek(FileDescriptor fd, long offset, int whence) throws IOException {
        if (offset != 0 || whence != OsConstants.SEEK_CUR) throw new AssertionError("cursor moved");
        if (unseekable) throw new IOException("not seekable");
        return 0;
    }
}
