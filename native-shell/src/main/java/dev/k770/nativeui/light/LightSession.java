package dev.k770.nativeui.light;

import dev.k770.nativeui.light.LightBackend.State;

/** Cursor position, requested mode and confirmed torch state are independent. */
final class LightSession {
    static final int TIMED = 0, STEADY = 1, OFF = 2;
    static final long MINUTE = 60_000L;
    interface Timer {
        void schedule(Runnable action, long millis);
        void cancel(Runnable action);
    }

    private final LightBackend backend;
    private final Timer timer;
    private final long duration;
    private final Runnable redraw;
    private final Runnable expire = this::expire;
    private LightBackend.Listener request;
    private int mode = OFF;
    private State state;

    LightSession(LightBackend backend, Timer timer, long duration, Runnable redraw) {
        if (duration <= 0) throw new IllegalArgumentException("Positive duration required");
        this.backend = backend;
        this.timer = timer;
        this.duration = duration;
        this.redraw = redraw;
    }

    private void expire() { stop(); redraw.run(); }
    int checked() { return state == State.ON ? mode : OFF; }
    boolean pending() { return request != null && state == null; }
    State state() { return state; }

    void permissionResult(boolean granted) {
        if (request != null) return;
        state = granted ? null : State.DENIED;
        redraw.run();
    }

    void select(int row) {
        if (row == OFF) { stop(); return; }
        mode = row;
        if (request != null) {
            if (state == State.ON) updateTimer();
            return;
        }
        state = null;
        request = new LightBackend.Listener() {
            @Override public void onState(State result) {
                if (request != this) return;
                state = result;
                if (result == State.ON) updateTimer();
                else {
                    request = null;
                    timer.cancel(expire);
                }
                redraw.run();
            }
        };
        backend.start(request);
    }

    private void updateTimer() {
        timer.cancel(expire);
        if (mode == TIMED) timer.schedule(expire, duration);
    }

    void stop() {
        timer.cancel(expire);
        state = null;
        mode = OFF;
        if (request != null) {
            request = null;
            try { backend.stop(); }
            catch (IllegalStateException lost) { state = State.UNAVAILABLE; }
        }
    }
}
