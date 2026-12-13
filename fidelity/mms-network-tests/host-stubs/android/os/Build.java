package android.os;

public final class Build {
    public static final class VERSION {
        public static int SDK_INT = 35;
    }

    public static void require(int api) {
        if (VERSION.SDK_INT < api) throw new AssertionError("API " + api + " used on " + VERSION.SDK_INT);
    }
}
