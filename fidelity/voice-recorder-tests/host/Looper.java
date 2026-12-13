package android.os;

import java.util.ArrayList;
import java.util.List;

/** Virtual time and independent queues so tests can cancel between post and delivery. */
public final class Looper {
    private static final Looper MAIN = new Looper();
    private static Looper active = MAIN;
    public static Looper worker;
    boolean quitting;
    private long now;
    private final List<Task> tasks = new ArrayList<>();

    private static final class Task {
        final Runnable action;
        final long due;
        Task(Runnable action, long due) { this.action = action; this.due = due; }
    }

    public static Looper getMainLooper() { return MAIN; }
    public static void requireWorker() {
        if (active != worker) throw new AssertionError("Expected worker looper");
    }
    public static void requireMain() {
        if (active != MAIN) throw new AssertionError("Expected main looper");
    }
    boolean post(Runnable action, long delay) {
        if (quitting) return false;
        tasks.add(new Task(action, now + delay));
        return true;
    }
    void remove(Runnable action) { tasks.removeIf(t -> t.action == action); }
    public boolean idle() { return tasks.isEmpty(); }
    public boolean closed() { return quitting && idle(); }
    public void drain() { advance(0); }
    public void advance(long ms) {
        long end = now + ms;
        while (true) {
            Task next = null;
            for (Task t : tasks) {
                if (t.due <= end && (next == null || t.due < next.due)) next = t;
            }
            if (next == null) break;
            tasks.remove(next);
            now = next.due;
            Looper previous = active;
            active = this;
            try { next.action.run(); } finally { active = previous; }
        }
        now = end;
    }
}
