package dev.k770.nativeui.media;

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

/** Main-thread owner of one foreground TrackID sample. Cancel on any interruption. */
class SongMic {
    interface Listener {
        void level(int elapsedMs, int peak);
        /** The recipient owns the buffer and must wipe it after recognition. */
        void done(short[] pcm);
        void failed(String reason);
    }

    private static final int RATE = 8000, LIMIT_MS = 6000, METER_MS = 100;
    private static final int MONO = AudioFormat.CHANNEL_IN_MONO;
    private static final int PCM = AudioFormat.ENCODING_PCM_16BIT;
    private static final int[] INPUT_RATES = { RATE, 16000, 48000, 44100 };
    // Serialize replacements behind stop/release. A blocked read cannot delay the timer.
    private static final Executor CONTROL = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "SongMicControl");
        thread.setDaemon(true);
        return thread;
    });

    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Capture current;

    SongMic(Activity activity) {
        this.activity = activity;
    }

    void start(Listener listener) {
        cancel();
        Capture capture = new Capture();
        current = capture;
        if (allowed()) CONTROL.execute(() -> run(capture, listener));
        else complete(capture, listener);
    }

    void cancel() {
        if (current != null) current.discard();
        current = null;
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

    private void run(Capture capture, Listener listener) {
        try {
            if (capture.active()) new Thread(capture::read, "SongMicRead").start();
            int next = METER_MS;
            while (true) {
                int ms, peak;
                synchronized (capture) {
                    ms = capture.elapsed();
                    if (capture.stopped || ms >= LIMIT_MS) break;
                    if (ms < next) {
                        capture.wait(next - ms);
                        continue;
                    }
                    peak = capture.peak;
                    capture.peak = 0;
                }
                main.post(() -> {
                    if (current != capture) return;
                    if (allowed()) listener.level(ms, peak);
                    else capture.discard();
                });
                next = Math.min(LIMIT_MS, ms + METER_MS);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            capture.discard();
        } finally {
            capture.stop();
            if (capture.recorder != null) release(capture.recorder);
        }
        complete(capture, listener);
    }

    private void complete(Capture capture, Listener listener) {
        // Keep PCM in the capture until delivery so cancel can erase even a queued result.
        if (!main.post(() -> {
            if (current != capture) return;
            current = null;
            short[] pcm = allowed() ? capture.take() : null;
            if (pcm == null) {
                capture.discard();
                listener.failed("Recording failed");
            } else listener.done(pcm);
        })) capture.discard();
    }

    private static void release(AudioRecord input) {
        try { input.stop(); } catch (RuntimeException ignored) {}
        try { input.release(); } catch (RuntimeException ignored) {}
    }

    // No Activity or listener on the potentially stalled reader. Never hold the
    // capture lock during an audio call, including construction and cleanup.
    private static final class Capture {
        final long start = System.nanoTime();
        short[] samples = new short[RATE * LIMIT_MS / 1000];
        AudioRecord recorder;
        boolean stopped;
        int count, peak, weight, sum;

        int elapsed() {
            return (int) TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        }

        synchronized boolean active() {
            return !stopped && elapsed() < LIMIT_MS;
        }

        synchronized boolean attach(AudioRecord input) {
            if (!active()) return false;
            recorder = input;
            return true;
        }

        synchronized void stop() {
            stopped = true;
            weight = sum = 0;
            notifyAll();
        }

        synchronized void discard() {
            stop();
            if (samples != null) Arrays.fill(samples, (short) 0);
            count = 0;
        }

        synchronized short[] take() {
            if (count == 0) return null;
            short[] result = samples;
            if (count < samples.length) {
                result = Arrays.copyOf(samples, count);
                Arrays.fill(samples, (short) 0);
            }
            samples = null;
            return result;
        }

        @android.annotation.SuppressLint("MissingPermission") // Checked on the main thread.
        private AudioRecord open(int rate) {
            int min = AudioRecord.getMinBufferSize(rate, MONO, PCM);
            if (min <= 0 || !active()) return null;
            AudioRecord input;
            try {
                input = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, MONO, PCM,
                        Math.max(min, rate / 5));
            } catch (IllegalArgumentException unsupported) {
                return null;
            }
            boolean attached = false;
            try {
                attached = input.getState() == AudioRecord.STATE_INITIALIZED && attach(input);
                return attached ? input : null;
            } finally {
                if (!attached) release(input);
            }
        }

        void read() {
            short[] block = null;
            try {
                for (int rate : INPUT_RATES) {
                    if (!active()) return;
                    AudioRecord input = open(rate);
                    if (input == null) continue;
                    if (!active()) return;
                    input.startRecording();
                    if (input.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) break;
                    block = new short[rate / 50];
                    while (active()) {
                        int n = input.read(block, 0, block.length);
                        if (n < 0 || n > block.length) throw new IllegalStateException();
                        if (n == 0) Thread.sleep(10);
                        else {
                            append(block, n, rate);
                            Arrays.fill(block, (short) 0);
                        }
                    }
                    return;
                }
                discard();
            } catch (RuntimeException | InterruptedException error) {
                // A stop at the deadline can itself make the pending read fail.
                synchronized (this) {
                    if (!stopped) discard();
                }
            } finally {
                if (block != null) Arrays.fill(block, (short) 0);
            }
        }

        synchronized void append(short[] block, int n, int rate) {
            if (!active()) return;
            for (int i = 0; i < n; i++) {
                int value = block[i];
                peak = Math.max(peak, Math.abs(value));
                // Average each 8 kHz interval, carrying fractional input samples
                // across reads at 44.1 kHz. At 8 kHz this preserves every bit.
                int used = Math.min(RATE, rate - weight);
                sum += value * used;
                weight += used;
                if (weight == rate) {
                    samples[count++] = (short) (sum / rate);
                    if (count == samples.length) {
                        stop();
                        return;
                    }
                    weight = RATE - used;
                    sum = value * weight;
                }
            }
        }
    }
}
