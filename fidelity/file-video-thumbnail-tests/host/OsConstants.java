package android.system;
public final class OsConstants {
    public static final int O_RDONLY = 0, O_NOFOLLOW = 2, O_NONBLOCK = 4;
    public static boolean S_ISREG(int mode) { return mode == 1; }
}
