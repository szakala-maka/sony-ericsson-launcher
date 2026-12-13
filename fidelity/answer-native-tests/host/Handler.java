package android.os;

public final class Handler {
    public static Runnable timer;
    public Handler(Looper main) {}
    public boolean post(Runnable action) { action.run(); return true; }
    public boolean postDelayed(Runnable action, long delay) {
        assert timer == null;
        timer = action;
        return true;
    }
    public void removeCallbacks(Runnable action) { if (timer == action) timer = null; }
    public static void tick() {
        Runnable action = timer;
        timer = null;
        action.run();
    }
}
