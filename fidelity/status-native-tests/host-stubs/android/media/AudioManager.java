package android.media;
public final class AudioManager {
    public static final int RINGER_MODE_NORMAL = 2, RINGER_MODE_VIBRATE = 1, RINGER_MODE_SILENT = 0;
    public int mode = RINGER_MODE_NORMAL;
    public int getRingerMode() { return mode; }
}
