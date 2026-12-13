package android.os;

public final class SystemClock {
    public static volatile long offset;
    public static long elapsedRealtime() { return System.nanoTime() / 1000000 + offset; }
}
