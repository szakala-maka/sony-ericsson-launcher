package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import java.util.Arrays;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Main-thread owner of one in-memory command. The caller cancels on interruptions. */
class CommandMic {
    interface Listener {
        void level(int elapsedMs, int peak);
        void done(short[] pcm);
        void failed(String reason);
    }

    private static final int RATE = 16000, LIMIT_MS = 4000, METER_MS = 100;
    private static final int MONO = AudioFormat.CHANNEL_IN_MONO;
    private static final int PCM = AudioFormat.ENCODING_PCM_16BIT;
    // Serialize replacement captures behind release of the previous microphone.
    private static final Executor CONTROL = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "CommandMicControl");
        thread.setDaemon(true);
        return thread;
    });

    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Capture current;

    CommandMic(Activity activity) {
        this.activity = activity;
    }

    void start(Listener listener) {
        cancel();
        Capture capture = new Capture();
        current = capture;
        if (!allowed()) {
            complete(capture, listener, null);
            return;
        }
        CONTROL.execute(() -> run(capture, listener));
    }

    private boolean allowed() {
        try {
            if (activity == null || activity.isFinishing() || activity.isDestroyed()
                    || !activity.hasWindowFocus() || activity.checkSelfPermission(
                    Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return false;
            KeyguardManager lock = activity.getSystemService(KeyguardManager.class);
            return lock != null && !lock.isKeyguardLocked() && !lock.isDeviceLocked();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    void finish() {
        if (current != null) current.stop(false);
    }

    void cancel() {
        finish();
        current = null;
    }

    private void run(Capture capture, Listener listener) {
        try {
            if (capture.active()) new Thread(capture::read, "CommandMicRead").start();
            int next = METER_MS;
            while (true) {
                int ms, level;
                synchronized (capture) {
                    ms = capture.elapsed();
                    if (capture.stopped || ms >= LIMIT_MS) break;
                    if (ms < next) {
                        capture.wait(next - ms);
                        continue;
                    }
                    level = capture.peak;
                    capture.peak = 0;
                }
                main.post(() -> {
                    if (current == capture) listener.level(ms, level);
                });
                next = Math.min(LIMIT_MS, ms + METER_MS);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            capture.stop(true);
        } finally {
            // A blocked read must not own the deadline or prevent release.
            capture.stop(false);
            if (capture.recorder != null) release(capture.recorder);
        }
        short[] pcm = capture.failed || capture.count == 0 ? null
                : Arrays.copyOf(capture.samples, capture.count);
        Arrays.fill(capture.samples, (short) 0);
        complete(capture, listener, pcm);
    }

    private void complete(Capture capture, Listener listener, short[] pcm) {
        main.post(() -> {
            if (current != capture) return;
            current = null;
            if (pcm == null || !allowed()) listener.failed("Recording failed");
            else listener.done(pcm);
        });
    }

    private static void release(AudioRecord input) {
        try { input.stop(); } catch (RuntimeException ignored) {}
        try { input.release(); } catch (RuntimeException ignored) {}
    }

    // Keep the Activity and listener out of a potentially stalled audio call.
    private static final class Capture {
        final long start = System.nanoTime();
        final short[] samples = new short[RATE * LIMIT_MS / 1000];
        // Guarded by this capture. Never hold the monitor across an audio call.
        AudioRecord recorder;
        boolean stopped, failed;
        int count, peak;

        synchronized boolean active() {
            return !stopped && elapsed() < LIMIT_MS;
        }

        synchronized boolean attach(AudioRecord input) {
            if (!active()) return false;
            recorder = input;
            return true;
        }

        synchronized void stop(boolean error) {
            if (stopped) return;
            stopped = true;
            failed = error;
            notifyAll();
        }

        int elapsed() {
            return (int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        }

        @android.annotation.SuppressLint("MissingPermission") // Checked on main before dispatch.
        void read() {
            try {
                int min = AudioRecord.getMinBufferSize(RATE, MONO, PCM);
                if (min <= 0) throw new IllegalStateException();
                if (!active()) return;
                AudioRecord input = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,
                        RATE, MONO, PCM, Math.max(min, RATE / 5));
                if (!attach(input)) {
                    release(input); // Cancelled during construction.
                    return;
                }
                if (input.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException();
                if (!active()) return;
                input.startRecording();
                if (input.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                    throw new IllegalStateException();
                short[] block = new short[RATE / 50];
                while (active()) {
                    int n = input.read(block, 0, block.length);
                    if (n < 0) throw new IllegalStateException();
                    synchronized (this) {
                        if (stopped) return;
                        n = Math.min(n, samples.length - count);
                        for (int i = 0; i < n; i++) peak = Math.max(peak, Math.abs((int) block[i]));
                        System.arraycopy(block, 0, samples, count, n);
                        count += n;
                        if (count == samples.length) {
                            stop(false);
                            return;
                        }
                    }
                    if (n == 0) Thread.sleep(10);
                }
            } catch (RuntimeException | InterruptedException error) {
                stop(true);
            }
        }
    }
}
