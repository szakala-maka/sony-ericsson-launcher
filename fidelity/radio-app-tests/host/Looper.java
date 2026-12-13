package android.os;

public class Looper {
    private static final Thread OWNER = Thread.currentThread();
    private static final Looper MAIN = new Looper();
    public static Looper myLooper() { return OWNER == Thread.currentThread() ? MAIN : null; }
    public static Looper getMainLooper() { return MAIN; }
}
