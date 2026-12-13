package dev.k770.nativeui.light;

/** Main-thread torch session. A fake may report ON synchronously from start(). */
public interface LightBackend {
    enum State { ON, IN_USE, UNAVAILABLE, DENIED }
    interface Listener { void onState(State state); }

    /** Report ON once when acquired. Any other state ends the session, including loss of ownership. */
    void start(Listener listener);

    /** Cancel a pending start or release only our torch. Throw IllegalStateException on release failure. */
    void stop();
}
