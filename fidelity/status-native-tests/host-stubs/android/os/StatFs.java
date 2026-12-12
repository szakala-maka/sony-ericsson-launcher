package android.os;
public final class StatFs {
    public static long free = 15_000_000;
    public StatFs(String path) {}
    public long getAvailableBytes() {
        if (free < 0) throw new IllegalArgumentException();
        return free;
    }
}
