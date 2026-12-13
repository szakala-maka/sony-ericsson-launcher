package android.media.audiofx;

public class AudioEffect {
    public static boolean initialControl = true, initialEnabled;
    public static int instances;
    public final int session;
    public boolean control = initialControl, enabled = initialEnabled, failDisable, failRelease;
    public int enables, disables, releases;

    AudioEffect(int priority, int session) {
        if (session <= 0 || priority != 0) throw new AssertionError("Invalid effect scope");
        this.session = session;
        instances++;
    }

    public boolean hasControl() {
        if (releases != 0) throw new AssertionError("Used after release");
        return control;
    }

    public boolean getEnabled() { return enabled; }

    public int setEnabled(boolean value) {
        if (!hasControl()) throw new AssertionError("Changed another owner's effect");
        if (value) enables++;
        else {
            disables++;
            if (failDisable) throw new IllegalStateException();
        }
        enabled = value;
        return 0;
    }

    public void release() {
        if (++releases > 1) throw new AssertionError("Double release");
        if (failRelease) throw new IllegalStateException();
    }
}
