package android.os;

import java.util.ArrayList;
import java.util.List;

public final class Handler {
    public static final List<Runnable> pending = new ArrayList<>();
    public Handler(Looper looper) {}
    public boolean postDelayed(Runnable task, long delay) {
        assert delay == 600_000;
        return pending.add(task);
    }
    public void removeCallbacks(Runnable task) { pending.remove(task); }
}
