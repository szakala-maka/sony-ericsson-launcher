package android.media;

public final class AudioManager {
    public static final int STREAM_RING = 2, RINGER_MODE_NORMAL = 2;
    public int mode = RINGER_MODE_NORMAL, volume = 3;
    public boolean muted;
    public int getRingerMode() { return mode; }
    public int getStreamVolume(int stream) { assert stream == STREAM_RING; return volume; }
    public boolean isStreamMute(int stream) { assert stream == STREAM_RING; return muted; }
}
