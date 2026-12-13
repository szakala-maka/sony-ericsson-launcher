package android.media;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;

public final class MediaRecorder {
    public interface OnInfoListener { void onInfo(MediaRecorder source, int what, int extra); }
    public interface OnErrorListener { void onError(MediaRecorder source, int what, int extra); }
    public static MediaRecorder last;
    public static String fail = "";
    public static byte[] payload;
    public static Runnable preparing;
    public final Context context;
    public FileDescriptor fd;
    public long cap;
    public int duration, samples;
    public boolean started, released, stopped;
    private OnInfoListener info;
    private OnErrorListener error;
    private int settings;
    private FileOutputStream stream;

    public MediaRecorder() { this(null); }
    public MediaRecorder(Context context) {
        Looper.requireWorker();
        expect(last == null || last.released);
        last = this;
        this.context = context;
    }
    public void setAudioSource(int v) { expect(v == 1); settings |= 1; }
    public void setOutputFormat(int v) { expect(v == 3); settings |= 2; }
    public void setAudioEncoder(int v) { expect(v == 1); settings |= 4; }
    public void setAudioChannels(int v) { expect(v == 1); settings |= 8; }
    public void setAudioSamplingRate(int v) { expect(v == 8000); settings |= 16; }
    public void setAudioEncodingBitRate(int v) { expect(v == 12200); settings |= 32; }
    public void setMaxDuration(int v) { duration = v; }
    public void setMaxFileSize(long v) { cap = v; }
    public void setOutputFile(FileDescriptor v) { fd = v; }
    public void setOnInfoListener(OnInfoListener v) { info = v; }
    public void setOnErrorListener(OnErrorListener v) { error = v; }
    public void prepare() throws IOException {
        Looper.requireWorker();
        expect(fd.valid() && settings == 63 && duration == 60000 && cap > 6 && cap <= 96006);
        if ("prepare".equals(fail)) throw new IOException("private detail");
        if (preparing != null) preparing.run();
    }
    public void start() {
        Looper.requireWorker();
        if ("start".equals(fail)) throw new SecurityException("private detail");
        started = true;
        stream = new FileOutputStream(fd);
        try { stream.write(payload); } catch (IOException e) { throw new AssertionError(e); }
    }
    public int getMaxAmplitude() {
        Looper.requireWorker();
        expect(started && !released);
        samples++;
        if ("meter".equals(fail)) throw new IllegalStateException();
        return 2345;
    }
    public void info(int what) { new Handler(Looper.worker).post(() -> info.onInfo(this, what, 0)); }
    public void error() { new Handler(Looper.worker).post(() -> error.onError(this, 1, 0)); }
    public void stop() {
        Looper.requireWorker();
        expect(started && !released && !stopped);
        stopped = true;
        if ("stop".equals(fail)) throw new IllegalStateException();
    }
    public void release() {
        Looper.requireWorker();
        expect(!released);
        released = true;
        if ("release".equals(fail)) throw new IllegalStateException();
    }
    private static void expect(boolean ok) {
        if (!ok) throw new AssertionError("Unexpected MediaRecorder state or settings");
    }
}
