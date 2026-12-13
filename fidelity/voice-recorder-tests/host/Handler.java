package android.os;

public final class Handler {
    private final Looper queue;
    public Handler(Looper queue) { this.queue = queue; }
    public boolean post(Runnable action) { return postDelayed(action, 0); }
    public boolean postDelayed(Runnable action, long delay) { return queue.post(action, delay); }
    public void removeCallbacks(Runnable action) { queue.remove(action); }
}
