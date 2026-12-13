package android.media;

import android.content.Context;
import android.view.Surface;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;

public final class MediaRecorder {
    public interface OnInfoListener { void onInfo(MediaRecorder source, int what, int extra); }
    public interface OnErrorListener { void onError(MediaRecorder source, int what, int extra); }
    public static final byte[] PAYLOAD = new byte[100_001];
    static { PAYLOAD[PAYLOAD.length - 1] = 42; }
    public static MediaRecorder last;
    public static String fail = "";
    public final Surface surface = new Surface();
    public final Context context;
    public File file;
    public OnInfoListener info;
    public OnErrorListener error;
    public int width, height, fps, bitrate, rotation, duration, audioCalls;
    public int videoSource, videoEncoder, format;
    public long maxBytes;
    public boolean prepared, started, stopped, released;

    public MediaRecorder() { this(null); }
    public MediaRecorder(Context context) { last = this; this.context = context; }
    public void setAudioSource(int value) { expect(value == 1); audioCalls++; }
    public void setAudioEncoder(int value) { expect(value == 3); audioCalls++; }
    public void setAudioEncodingBitRate(int value) { expect(value > 0); audioCalls++; }
    public void setAudioSamplingRate(int value) { expect(value > 0); audioCalls++; }
    public void setVideoSource(int value) { videoSource = value; }
    public void setVideoEncoder(int value) { videoEncoder = value; }
    public void setOutputFormat(int value) { format = value; }
    public void setVideoSize(int w, int h) { width = w; height = h; }
    public void setVideoFrameRate(int value) { fps = value; }
    public void setVideoEncodingBitRate(int value) { bitrate = value; }
    public void setOrientationHint(int value) { rotation = value; }
    public void setMaxDuration(int value) { duration = value; }
    public void setMaxFileSize(long value) { maxBytes = value; }
    public void setOutputFile(String path) { file = new File(path); }
    public void setOnInfoListener(OnInfoListener value) { info = value; }
    public void setOnErrorListener(OnErrorListener value) { error = value; }

    public void prepare() throws IOException {
        expect(videoSource == 2 && videoEncoder == 2 && format == 2); // SURFACE, H264, MPEG_4
        if ("prepare".equals(fail)) throw new IOException("Cannot prepare");
        prepared = true;
    }
    public Surface getSurface() { expect(prepared); return surface; }
    public void start() {
        expect(prepared && !started);
        if ("start".equals(fail)) throw new IllegalStateException();
        started = true;
    }
    public void stop() {
        expect(started && !stopped && !released);
        stopped = true;
        if (!"empty".equals(fail)) {
            try { Files.write(file.toPath(), PAYLOAD); }
            catch (IOException e) { throw new AssertionError(e); }
        }
        if ("stop".equals(fail)) throw new IllegalStateException();
    }
    public void release() { expect(!released); released = true; }
    private static void expect(boolean ok) {
        if (!ok) throw new AssertionError("Unexpected recorder call");
    }
}
