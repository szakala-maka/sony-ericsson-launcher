package dev.k770.nativeui.idle;

/** Only monotonic foreground time counts. No callbacks survive a change of screen. */
final class IdleStandby {
    enum Screen { HOME, STARTUP, SAVER }
    private long since = -1;
    private Screen screen = Screen.HOME;
    private boolean pendingStartup;
    private int wakeKey = -1;

    IdleStandby(boolean startup) { pendingStartup = startup; }

    Screen update(boolean standby, long now, long greetingMs, long delayMs) {
        if (!standby) {
            reset();
            return screen;
        }
        if (since < 0) {
            since = now;
            if (pendingStartup) screen = Screen.STARTUP;
            pendingStartup = false;
        }
        if (screen == Screen.STARTUP && elapsed(now) >= greetingMs) {
            screen = Screen.HOME;
            since = now;
        }
        if (screen == Screen.HOME && delayMs > 0 && elapsed(now) >= delayMs) {
            screen = Screen.SAVER;
            since = now;
        }
        return screen;
    }

    long elapsed(long now) { return Math.max(0, now - since); }

    void reset() {
        since = -1;
        screen = Screen.HOME;
    }

    boolean dismiss() {
        boolean visible = screen != Screen.HOME;
        pendingStartup = false;
        reset();
        return visible;
    }

    // Back and Menu act on release. Swallow their releases and all wake-key repeats.
    boolean key(int code, boolean down, boolean repeat) {
        if (code == wakeKey) {
            if (!down) wakeKey = -1;
            if (!down || repeat) {
                reset();
                return true;
            }
            wakeKey = -1; // Lost UP (e.g. window focus change). A fresh press is independent.
        }
        if (!dismiss()) return false;
        if (down) wakeKey = code;
        return true;
    }
}
