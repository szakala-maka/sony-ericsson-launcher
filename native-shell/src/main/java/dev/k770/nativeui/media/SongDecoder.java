package dev.k770.nativeui.media;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Looper;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/** Blocking, read-only decoding for the recognition worker. */
final class SongDecoder {
    private static final int RATE = 8000;
    private static final long STALL_NS = 5_000_000_000L;

    private SongDecoder() {}

    static short[] read(Context context, Uri uri, int seconds) throws IOException {
        checkDuration(seconds);
        if (context == null || uri == null || uri.getAuthority() == null ||
                !("content".equals(uri.getScheme()) || "android.resource".equals(uri.getScheme())))
            throw new IOException("Expected a local audio URI");
        if (Looper.getMainLooper().isCurrentThread()) throw new IOException("Audio requires a worker");
        long deadline = System.nanoTime() + 60_000_000_000L;
        check(deadline);
        try (AssetFileDescriptor asset = context.getContentResolver().openAssetFileDescriptor(uri, "r")) {
            check(deadline);
            if (asset == null) throw new IOException("Missing audio descriptor");
            StructStat stat = Os.fstat(asset.getFileDescriptor());
            long start = asset.getStartOffset(), length = asset.getDeclaredLength();
            if (length == AssetFileDescriptor.UNKNOWN_LENGTH) length = stat.st_size - start;
            // APK resources are slices of the APK. Never fall back to reading the whole file.
            if (!OsConstants.S_ISREG(stat.st_mode) || start < 0 || length <= 0 ||
                    start > stat.st_size - length) throw new IOException("Invalid local audio file");
            MediaExtractor extractor = new MediaExtractor();
            try {
                extractor.setDataSource(asset.getFileDescriptor(), start, length);
                int tracks = extractor.getTrackCount();
                for (int i = 0; i < tracks; i++) {
                    check(deadline);
                    MediaFormat format = extractor.getTrackFormat(i);
                    String mime = format.getString(MediaFormat.KEY_MIME);
                    if (mime == null || !mime.startsWith("audio/")) continue;
                    checkLayout(format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                            format.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE) &&
                            format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) > 1024 * 1024)
                        throw new IOException("Excessive audio packet size");
                    extractor.selectTrack(i);
                    MediaCodec codec = MediaCodec.createDecoderByType(mime);
                    try {
                        codec.configure(format, null, null, 0);
                        codec.start();
                        return decode(extractor, codec, seconds, deadline);
                    } finally {
                        codec.release();
                    }
                }
                throw new IOException("No audio track");
            } finally {
                extractor.release();
            }
        } catch (ErrnoException | RuntimeException failure) {
            throw new IOException("Audio unavailable", failure);
        }
    }

    private static short[] decode(MediaExtractor extractor, MediaCodec codec, int seconds,
                                  long deadline) throws IOException {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        Resampler pcm = null;
        boolean inputEnded = false, formatChanged = true;
        long stall = System.nanoTime() + STALL_NS;
        while (true) {
            check(deadline);
            if (System.nanoTime() - stall >= 0) throw new IOException("Audio decoder stalled");
            int in = inputEnded ? -1 : codec.dequeueInputBuffer(0);
            if (in >= 0) {
                if (extractor.getSampleTrackIndex() < 0) {
                    codec.queueInputBuffer(in, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    inputEnded = true;
                } else {
                    if ((extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                        throw new IOException("Encrypted audio");
                    ByteBuffer packet = codec.getInputBuffer(in);
                    if (packet == null) throw new IOException("Missing decoder input");
                    int size = extractor.readSampleData(packet, 0);
                    if (size <= 0 || size > packet.capacity()) throw new IOException("Invalid audio packet");
                    codec.queueInputBuffer(in, 0, size, extractor.getSampleTime(), 0);
                    extractor.advance();
                }
            }
            int out = codec.dequeueOutputBuffer(info, in >= 0 ? 0 : 10_000);
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) formatChanged = true;
            if (out < 0) continue;
            try {
                if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    if (formatChanged) {
                        MediaFormat format = codec.getOutputFormat(out);
                        int rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                        int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                        int encoding = format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                                ? format.getInteger(MediaFormat.KEY_PCM_ENCODING) : AudioFormat.ENCODING_PCM_16BIT;
                        if (pcm == null) pcm = new Resampler(rate, channels, encoding, seconds);
                        else if (pcm.rate != rate || pcm.channels != channels || pcm.encoding != encoding)
                            throw new IOException("Audio format changed");
                        formatChanged = false;
                    }
                    ByteBuffer data = codec.getOutputBuffer(out);
                    if (data == null || info.offset < 0 || info.offset > data.capacity() - info.size)
                        throw new IOException("Invalid decoder output");
                    data.limit(info.offset + info.size);
                    data.position(info.offset);
                    pcm.accept(data, deadline);
                    stall = System.nanoTime() + STALL_NS;
                }
            } finally {
                codec.releaseOutputBuffer(out, false);
            }
            if ((pcm != null && pcm.full()) || (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                check(deadline);
                if (pcm == null) throw new IOException("No decoded audio");
                return pcm.finish();
            }
        }
    }

    private static void check(long deadline) throws IOException {
        if (Thread.interrupted()) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Audio decoding interrupted");
        }
        if (System.nanoTime() - deadline >= 0) throw new IOException("Audio decoding timed out");
    }

    private static void checkDuration(int seconds) throws IOException {
        if (seconds < 1 || seconds > 180) throw new IOException("Invalid audio duration");
    }

    private static void checkLayout(int rate, int channels) throws IOException {
        if (rate < RATE || rate > 192000 || channels < 1 || channels > 8)
            throw new IOException("Unsupported audio layout");
    }

    /** One rolling FIR window plus the bounded result. Phase is continuous across codec buffers. */
    static final class Resampler {
        private static final int PHASES = 64;
        private final int rate, channels, encoding, frameBytes, frameLimit, radius;
        private final short[] result;
        private final float[] window;
        private final float[][] filters;
        private int frames, count, head;
        private float last;

        Resampler(int rate, int channels, int encoding, int seconds) throws IOException {
            checkDuration(seconds);
            checkLayout(rate, channels);
            this.rate = rate;
            this.channels = channels;
            this.encoding = encoding;
            switch (encoding) {
                case AudioFormat.ENCODING_PCM_16BIT: frameBytes = 2 * channels; break;
                case AudioFormat.ENCODING_PCM_FLOAT: frameBytes = 4 * channels; break;
                case AudioFormat.ENCODING_PCM_8BIT: frameBytes = channels; break;
                default: throw new IOException("Unsupported PCM encoding");
            }
            frameLimit = rate * seconds;
            result = new short[RATE * seconds];
            radius = rate == RATE ? 0 : (rate + 999) / 1000;
            window = new float[2 * radius + 1];
            filters = new float[PHASES][window.length];
            // Hann-windowed sinc, 3.3 kHz cutoff. Normalize each fractional delay for unity DC gain.
            for (int p = 0; p < PHASES && radius > 0; p++) {
                double sum = 0;
                for (int i = 0; i < window.length; i++) {
                    double x = i - radius - (double) p / PHASES;
                    if (Math.abs(x) >= radius) continue;
                    double a = Math.PI * 6600 * x / rate;
                    double gain = (a == 0 ? 1 : Math.sin(a) / a) * (1 + Math.cos(Math.PI * x / radius));
                    filters[p][i] = (float) gain;
                    sum += gain;
                }
                for (int i = 0; i < window.length; i++) filters[p][i] /= sum;
            }
        }

        boolean full() { return frames >= frameLimit; }

        void accept(ByteBuffer data, long deadline) throws IOException {
            if (data.remaining() % frameBytes != 0) throw new IOException("Truncated PCM frame");
            data.order(ByteOrder.nativeOrder());
            while (data.hasRemaining() && !full()) {
                if ((frames & 4095) == 0) check(deadline);
                float sum = 0;
                for (int c = 0; c < channels; c++) {
                    if (encoding == AudioFormat.ENCODING_PCM_16BIT) sum += data.getShort();
                    else if (encoding == AudioFormat.ENCODING_PCM_8BIT) sum += ((data.get() & 255) - 128) * 256;
                    else {
                        float value = data.getFloat();
                        if (!Float.isFinite(value)) throw new IOException("Invalid PCM sample");
                        sum += Math.max(-1f, Math.min(1f, value)) * 32768;
                    }
                }
                last = sum / channels;
                if (frames == 0) Arrays.fill(window, last);
                push(last);
            }
        }

        private void push(float sample) {
            window[head++] = sample;
            if (head == window.length) head = 0;
            // Use an integer clock so e.g. 44.1 kHz never accumulates rounding error.
            long time = (long) count * rate;
            if (frames++ < time / RATE + radius) return;
            if (radius > 0) {
                float[] filter = filters[(int) (time % RATE) * PHASES / RATE];
                sample = 0;
                int j = head;
                for (float coefficient : filter) {
                    sample += window[j++] * coefficient;
                    if (j == window.length) j = 0;
                }
            }
            result[count++] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sample)));
        }

        short[] finish() throws IOException {
            if (frames == 0) throw new IOException("Empty audio");
            // Repeat edge samples for filter lookahead without extending the clip.
            for (int i = 0; i < radius; i++) push(last);
            return count == result.length ? result : Arrays.copyOf(result, count);
        }
    }
}
