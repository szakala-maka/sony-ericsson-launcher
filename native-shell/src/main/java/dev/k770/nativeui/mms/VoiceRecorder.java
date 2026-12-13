package dev.k770.nativeui.mms;

import android.content.Context;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Main-thread owner. Each capture owns its recorder and cache descriptor on the worker. */
final class VoiceRecorder implements VoiceCapture {
    private static final int MAX_MS = 60_000;
    private static final int MAX_BYTES = 96_006; // AMR header + 3,000 frames at 12.2 kbps
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private volatile Capture current;
    private boolean closed;

    VoiceRecorder(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override public void start(int maxBytes, Listener listener) {
        if (closed) return;
        cancel();
        if (worker == null) {
            thread = new HandlerThread("MmsVoice");
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        Capture capture = new Capture(Math.min(maxBytes, MAX_BYTES), listener);
        current = capture;
        worker.post(capture::begin);
    }

    @Override public void stop() {
        Capture capture = current;
        if (capture != null) worker.post(capture::stop);
    }

    @Override public void cancel() {
        Capture capture = current;
        current = null;
        if (capture != null) worker.post(capture::discard);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        cancel();
        if (thread != null) thread.quitSafely();
    }

    private final class Capture {
        final int cap;
        final Listener listener;
        final Runnable meter = this::sample;
        final Runnable timeout = () -> finish(true);
        MediaRecorder recorder;
        File file;
        RandomAccessFile output;

        Capture(int cap, Listener listener) {
            this.cap = cap;
            this.listener = listener;
        }

        @SuppressWarnings("deprecation") // Context constructor added in API 31.
        void begin() {
            if (current != this) return;
            try {
                if (cap <= 6) throw new IOException();
                File cache = context.getCacheDir();
                if (cache == null) throw new IOException();
                file = File.createTempFile("mms-voice-", ".amr", cache);
                output = new RandomAccessFile(file, "rw");
                // Android can unlink the open file before any voice data is written.
                if (file.delete()) file = null;
                recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(context) : new MediaRecorder();
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                recorder.setOutputFormat(MediaRecorder.OutputFormat.AMR_NB);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB);
                recorder.setAudioChannels(1);
                recorder.setAudioSamplingRate(8000);
                recorder.setAudioEncodingBitRate(12200);
                recorder.setMaxDuration(MAX_MS);
                recorder.setMaxFileSize(cap);
                recorder.setOutputFile(output.getFD());
                // MediaRecorder delivers events on the constructing thread's Looper.
                recorder.setOnInfoListener((source, what, extra) -> {
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED
                            || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
                        finish(true);
                    }
                });
                recorder.setOnErrorListener((source, what, extra) -> {
                    if (recorder != null) complete(null);
                });
                recorder.prepare();
                if (current != this) return; // discard is already queued
                recorder.start();
                worker.postDelayed(timeout, MAX_MS);
                worker.postDelayed(meter, 100);
                main.post(() -> { if (current == this) listener.started(); });
            } catch (IOException | RuntimeException failure) {
                complete(null);
            }
        }

        void sample() {
            if (current != this || recorder == null) return;
            try {
                int amplitude = recorder.getMaxAmplitude();
                main.post(() -> { if (current == this) listener.level(amplitude); });
                worker.postDelayed(meter, 100);
            } catch (RuntimeException unavailable) {
                // Metering is optional. Leave the recording and deadline intact.
            }
        }

        void stop() { finish(false); }

        void finish(boolean limitReached) {
            if (current != this || recorder == null) return;
            try {
                try {
                    recorder.stop();
                } catch (RuntimeException failure) {
                    // Some devices have already stopped by the time the limit event arrives.
                    if (!limitReached) throw failure;
                }
                release();
                long size = output.length();
                if (size <= 6 || size > cap) throw new IOException();
                byte[] amr = new byte[(int) size];
                output.seek(0);
                output.readFully(amr);
                complete(amr); // The composer checks the AMR header and frame boundaries.
            } catch (IOException | RuntimeException failure) {
                complete(null);
            }
        }

        void complete(byte[] amr) {
            discard();
            main.post(() -> {
                if (current != this) return;
                current = null;
                if (amr == null) listener.failed("Recording failed");
                else listener.ready(amr);
            });
        }

        void release() {
            if (recorder != null) {
                try { recorder.release(); } catch (RuntimeException ignored) {}
                recorder = null;
            }
        }

        void discard() {
            worker.removeCallbacks(timeout);
            worker.removeCallbacks(meter);
            release();
            if (output != null) {
                // If unlinking an open file failed, clear it before the final delete attempt.
                if (file != null) {
                    try { output.setLength(0); } catch (IOException ignored) {}
                }
                try { output.close(); } catch (IOException ignored) {}
                output = null;
            }
            if (file != null) {
                try { file.delete(); } catch (SecurityException ignored) {}
                file = null;
            }
        }
    }
}
