package android.media.audiofx;

public final class Virtualizer extends AudioEffect {
    public static Virtualizer last;
    public static boolean unsupported, adjustable = true, rejectEnable, ignoreEnable;
    public static int mode = 2; // Binaural
    public int writes;

    public Virtualizer(int priority, int session) {
        super(priority, session);
        if (unsupported) throw new UnsupportedOperationException();
        last = this;
    }

    public boolean getStrengthSupported() { return adjustable; }
    public void setStrength(short strength) {
        if (!hasControl() || !adjustable || strength <= 0 || strength > 1000)
            throw new AssertionError("Bad strength");
        writes++;
    }

    @Override public int setEnabled(boolean value) {
        if (value && rejectEnable) return -1;
        if (value && ignoreEnable) return 0;
        return super.setEnabled(value);
    }

    public int getVirtualizationMode() { return enabled ? mode : 0; }
}
