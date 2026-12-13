package android.os;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class Handler {
    private static final Queue<Runnable> main = new ConcurrentLinkedQueue<>();
    public Handler(Looper looper) {}
    public boolean post(Runnable work) { return main.add(work); }
    public static void drain() {
        for (Runnable work; (work = main.poll()) != null;) work.run();
    }
}
