package android.os;
public final class Handler {
    private static final java.util.concurrent.ConcurrentLinkedQueue<Runnable> main = new java.util.concurrent.ConcurrentLinkedQueue<>();
    public Handler(Looper looper) {}
    public boolean post(Runnable work) { main.add(work); return true; }
    public static void drain() { Runnable next; while ((next = main.poll()) != null) next.run(); }
}
