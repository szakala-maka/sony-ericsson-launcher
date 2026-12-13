package android.os;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class Handler {
    public static final BlockingQueue<Runnable> queue = new LinkedBlockingQueue<>();
    public Handler(Looper looper) {
        if (looper != Looper.getMainLooper()) throw new AssertionError("Wrong looper");
    }
    public boolean post(Runnable action) { return queue.add(action); }
}
