package dev.k770.nativeui.mms;

import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.os.SystemClock;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

/** Worker-thread AMR-NB round trip. No recording, audio focus or playback. */
final class VoiceCodecChecks {
    private static final String MIME = MediaFormat.MIMETYPE_AUDIO_AMR_NB;
    private static final byte[] MAGIC = "#!AMR\n".getBytes(StandardCharsets.US_ASCII);
    private static final int RATE = 8000, FRAMES = 100, FRAME_US = 20000;
    private static final int PCM_BYTES = 160 * 2, AMR_BYTES = 1 + 31;

    private VoiceCodecChecks() {}

    static byte[] run(StringBuilder log) throws Exception {
        boolean encode = hasEncoder();
        ByteBuffer file = ByteBuffer.allocate(MAGIC.length + (FRAMES + 1) * AMR_BYTES);
        file.put(MAGIC);
        if (encode) {
            convert(true, signal(), file);
        } else {
            fallback(file);
        }

        // Android supplies the storage header with each frame. Keep it for the decoder.
        byte[] attachment = Arrays.copyOf(file.array(), file.position());
        int bytes = attachment.length - MAGIC.length;
        int frames = bytes / AMR_BYTES;
        // Some encoders flush one extra 20 ms frame.
        if (bytes % AMR_BYTES != 0 || frames < FRAMES || frames > FRAMES + 1)
            throw new AssertionError("AMR-NB payload bytes " + bytes);
        for (int i = 0; i < frames; i++) {
            int header = attachment[MAGIC.length + i * AMR_BYTES] & 0xff;
            if (header != 0x3c) // FT=7 (12.2 kbps), Q=1, padding clear
                throw new AssertionError("AMR-NB frame " + i + " header " + header);
        }

        ByteBuffer pcm = ByteBuffer.allocate(frames * PCM_BYTES).order(ByteOrder.nativeOrder());
        convert(false, ByteBuffer.wrap(attachment, MAGIC.length, bytes), pcm);
        if (pcm.position() != frames * PCM_BYTES)
            throw new AssertionError("AMR-NB decoded " + pcm.position() + " bytes for " + frames + " frames");

        // Leave 100 ms around each transition for codec delay and filter decay.
        int lead = rms(pcm, 0, 400), active = rms(pcm, 600, 1400), tail = rms(pcm, 1600, 2000);
        String levels = lead + "/" + active + "/" + tail;
        if (active < 500 || Math.max(lead, tail) > 200 || Math.max(lead, tail) * 10 > active)
            throw new AssertionError("AMR-NB quiet/signal/quiet RMS " + levels);
        log.append("PASS AMR-NB ").append(encode ? "encode/decode" : "fixture decode (no encoder)")
                .append(" 8 kHz mono 12200 bps ").append(frames * 20).append(" ms ")
                .append(attachment.length).append(" bytes RMS ").append(levels).append('\n');
        return attachment;
    }

    private static ByteBuffer signal() {
        ByteBuffer pcm = ByteBuffer.allocate(FRAMES * PCM_BYTES).order(ByteOrder.nativeOrder());
        for (int i = RATE / 2; i < 3 * RATE / 2; i++)
            pcm.putShort(2 * i, (short) (10000 * Math.sin(2 * Math.PI * 440 * i / RATE)));
        return pcm;
    }

    private static int rms(ByteBuffer pcm, int startMs, int endMs) {
        int start = startMs * RATE / 1000, end = endMs * RATE / 1000;
        long energy = 0;
        for (int i = start; i < end; i++) {
            int sample = pcm.getShort(2 * i);
            energy += sample * sample;
        }
        return (int) Math.sqrt((double) energy / (end - start));
    }

    private static void convert(boolean encode, ByteBuffer input, ByteBuffer output) throws Exception {
        MediaFormat format = MediaFormat.createAudioFormat(MIME, RATE, 1);
        if (encode) format.setInteger(MediaFormat.KEY_BIT_RATE, 12200);
        int step = encode ? PCM_BYTES : AMR_BYTES;
        MediaCodec codec = encode ? MediaCodec.createEncoderByType(MIME) : MediaCodec.createDecoderByType(MIME);
        try {
            codec.configure(format, null, null, encode ? MediaCodec.CONFIGURE_FLAG_ENCODE : 0);
            codec.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long deadline = SystemClock.elapsedRealtime() + 10000;
            long pts = 0;
            while (SystemClock.elapsedRealtime() < deadline) {
                int in = input.hasRemaining() ? codec.dequeueInputBuffer(1000) : -1;
                if (in >= 0) {
                    codec.getInputBuffer(in).put(input.array(), input.position(), step);
                    input.position(input.position() + step);
                    codec.queueInputBuffer(in, 0, step, pts,
                            input.hasRemaining() ? 0 : MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    pts += FRAME_US;
                }
                int out = codec.dequeueOutputBuffer(info, in >= 0 ? 0 : 10000);
                if (out < 0) continue;
                try {
                    if (info.size > 0 && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        ByteBuffer data = codec.getOutputBuffer(out);
                        data.limit(info.offset + info.size);
                        data.position(info.offset);
                        output.put(data);
                    }
                } finally {
                    codec.releaseOutputBuffer(out, false);
                }
                if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    if (input.hasRemaining()) throw new AssertionError("Early EOS from " + codec.getName());
                    if (!encode) checkPcm(codec.getOutputFormat());
                    return;
                }
            }
            throw new AssertionError("AMR-NB timeout in " + codec.getName());
        } finally {
            codec.release();
        }
    }

    private static void checkPcm(MediaFormat format) {
        if (format.getInteger(MediaFormat.KEY_SAMPLE_RATE) != RATE
                || format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) != 1
                || (format.containsKey(MediaFormat.KEY_PCM_ENCODING)
                && format.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT))
            throw new AssertionError("Unexpected AMR-NB decoder format " + format);
    }

    private static boolean hasEncoder() {
        for (MediaCodecInfo codec : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (!codec.isEncoder()) continue;
            for (String type : codec.getSupportedTypes()) if (MIME.equalsIgnoreCase(type)) return true;
        }
        return false;
    }

    // Only for devices without an advertised AMR-NB encoder. Encoder errors must fail.
    // OpenCORE AMR-NB at 12200 bps on signal() above, frame 0 and frames 30-34.
    private static void fallback(ByteBuffer file) {
        byte[] quiet = Base64.getDecoder().decode("PJEXFr5meeHgAeev8AAAAIAAAAAAAAAAAAAAAAAAAAA=");
        byte[] tone = Base64.getDecoder().decode(
                "PC2A34gAN/mByANaiQ3qH+dGhNkWlIJsmqy7pTk2TOA8JAbiQAAf4QFOBnpNuAc01ySog6zn"
                + "xqX6nmbWaMD/UDwtgN/wAGW9wZwGGuEWn1fOUmS620RxuAwAkkEWkAgAPCQG4pAANdohigNa"
                + "Gzfk4P8FR5WaP0enHq6CZ61Mm/A8LYDfSABh27CKBjrTCT99xoIMOMm69bmLYpNKtgU2cA==");
        for (int i = 0; i < 25; i++) file.put(quiet);
        for (int i = 0; i < 10; i++) file.put(tone);
        for (int i = 0; i < 25; i++) file.put(quiet);
    }
}
