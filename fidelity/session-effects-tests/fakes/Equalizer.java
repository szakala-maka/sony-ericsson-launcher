package android.media.audiofx;

public final class Equalizer extends AudioEffect {
    public static Equalizer last;
    public static int count = 5;
    public static short[] range = {-900, 600};
    public static boolean denied;
    public final short[] levels = new short[count];
    public int writes, failBand = -1;

    public Equalizer(int priority, int session) {
        super(priority, session);
        if (denied) throw new SecurityException();
        last = this;
    }

    public short getNumberOfBands() { return (short) levels.length; }
    public short[] getBandLevelRange() { return range; }

    public void setBandLevel(short band, short level) {
        if (!hasControl()) throw new AssertionError("Changed unowned band");
        if (band == failBand) throw new IllegalStateException();
        if (level < range[0] || level > range[1]) throw new AssertionError("Unclamped level");
        levels[band] = level;
        writes++;
    }
}
