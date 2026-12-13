package dev.k770.nativeui.media;

import static android.media.AudioFormat.*;
import dev.k770.nativeui.media.SongDecoder.Resampler;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public final class SongDecoderTest {
    private static long deadline() { return System.nanoTime() + 10_000_000_000L; }
    private static ByteBuffer buffer(int bytes) {
        return ByteBuffer.allocate(bytes).order(ByteOrder.nativeOrder());
    }

    private static short[] tone(int rate, int hz, int chunk) throws IOException {
        Resampler pcm = new Resampler(rate, 2, ENCODING_PCM_16BIT, 1);
        ByteBuffer data = buffer(chunk * 4 + 8);
        for (int i = 0; i < rate + 7 && !pcm.full();) {
            data.clear();
            data.position(4); // Decoder padding outside the valid range.
            int end = Math.min(rate + 7, i + chunk);
            for (; i < end; i++) {
                short value = (short) Math.round(16000 * Math.sin(2 * Math.PI * hz * i / rate));
                data.putShort(value).putShort((short) 0);
            }
            data.limit(data.position());
            data.position(4);
            pcm.accept(data, deadline());
        }
        assert pcm.full();
        if (chunk > rate) assert data.remaining() == 28;
        short[] output = pcm.finish();
        assert output.length == 8000;
        return output;
    }

    private static void longestClip() throws IOException {
        Resampler pcm = new Resampler(44100, 2, ENCODING_PCM_16BIT, 180);
        ByteBuffer packet = ByteBuffer.allocateDirect(4096).order(ByteOrder.nativeOrder());
        while (packet.hasRemaining()) packet.putShort((short) 1000).putShort((short) 5000);
        long end = deadline();
        int consumed = 0;
        while (!pcm.full()) {
            packet.rewind();
            pcm.accept(packet, end);
            consumed += packet.position() / 4;
        }
        assert consumed == 44100 * 180;
        short[] output = pcm.finish();
        assert output.length == 8000 * 180;
        for (short sample : output) assert sample == 3000;
    }

    private static void filtering() throws IOException {
        for (int rate : new int[]{22050, 44100, 48000, 96000, 192000}) {
            short[] pass = tone(rate, 1000, rate + 7);
            assert Arrays.equals(pass, tone(rate, 1000, 509));
            short[] stop = tone(rate, 5000, rate + 7);
            double error = 0, alias = 0;
            for (int i = 16; i < pass.length - 16; i++) {
                double expected = 8000 * Math.sin(2 * Math.PI * 1000 * i / 8000);
                error = Math.max(error, Math.abs(pass[i] - expected));
                alias = Math.max(alias, Math.abs(stop[i]));
            }
            assert error < 50 : rate + " Hz passband error " + error;
            assert alias < 40 : rate + " Hz alias " + alias;
        }
    }

    private static void samples() throws IOException {
        Resampler stereo = new Resampler(8000, 2, ENCODING_PCM_16BIT, 1);
        ByteBuffer data = buffer(12);
        for (short sample : new short[]{32767, 32767, -32768, -32768, -1234, 1234})
            data.putShort(sample);
        data.flip();
        stereo.accept(data, deadline());
        assert Arrays.equals(stereo.finish(), new short[]{32767, -32768, 0});

        Resampler floats = new Resampler(8000, 1, ENCODING_PCM_FLOAT, 1);
        data = buffer(16).putFloat(1.5f).putFloat(-2).putFloat(0.5f).putFloat(-0.25f);
        data.flip();
        floats.accept(data, deadline());
        assert Arrays.equals(floats.finish(), new short[]{32767, -32768, 16384, -8192});

        Resampler bytes = new Resampler(8000, 1, ENCODING_PCM_8BIT, 1);
        bytes.accept(ByteBuffer.wrap(new byte[]{0, -128, -1}), deadline());
        assert Arrays.equals(bytes.finish(), new short[]{-32768, 0, 32512});

        for (int length : new int[]{1, 7, 37, 22049, 22050, 22051}) {
            Resampler shortClip = new Resampler(22050, 1, ENCODING_PCM_16BIT, 180);
            data = buffer(length * 2);
            while (data.hasRemaining()) data.putShort((short) -19000);
            data.flip();
            shortClip.accept(data, deadline());
            short[] samples = shortClip.finish();
            assert samples.length == (length * 8000 + 22049) / 22050;
            for (short sample : samples) assert sample == -19000;
        }
    }

    private interface Operation { void run() throws IOException; }
    private static void reject(Operation operation) {
        try {
            operation.run();
            throw new AssertionError("Expected IOException");
        } catch (IOException expected) { }
    }

    private static void failures() throws IOException {
        for (int duration : new int[]{-1, 0, 181, Integer.MAX_VALUE})
            reject(() -> new Resampler(44100, 2, ENCODING_PCM_16BIT, duration));
        reject(() -> new Resampler(0, 2, ENCODING_PCM_16BIT, 1));
        reject(() -> new Resampler(Integer.MAX_VALUE, 2, ENCODING_PCM_16BIT, 1));
        reject(() -> new Resampler(8000, 9, ENCODING_PCM_16BIT, 1));
        reject(() -> new Resampler(8000, 1, 999, 1));
        Resampler pcm = new Resampler(44100, 2, ENCODING_PCM_16BIT, 1);
        reject(pcm::finish);
        reject(() -> pcm.accept(buffer(3), deadline()));
        reject(() -> pcm.accept(buffer(4), System.nanoTime() - 1));
        reject(() -> new Resampler(8000, 1, ENCODING_PCM_FLOAT, 1)
                .accept(buffer(4).putFloat(0, Float.NaN), deadline()));
        Thread.currentThread().interrupt();
        try {
            pcm.accept(buffer(4), deadline());
            throw new AssertionError("Expected interruption");
        } catch (InterruptedIOException expected) {
            assert Thread.interrupted();
        }
    }

    public static void main(String[] args) throws IOException {
        filtering();
        samples();
        longestClip();
        failures();
        System.out.println("SongDecoder PCM tests passed");
    }
}
