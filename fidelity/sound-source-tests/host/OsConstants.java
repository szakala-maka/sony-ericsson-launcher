package android.system;
public final class OsConstants {
    public static final int O_RDONLY = 0, O_ACCMODE = 3, O_NOFOLLOW = 4, O_NONBLOCK = 8;
    public static final int F_GETFL = 3, SEEK_CUR = 1;
    public static boolean S_ISREG(int mode) { return mode == 1; }
}
