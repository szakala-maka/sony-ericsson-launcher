package dev.k770.nativeui.mms;

import android.content.res.AssetManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

public final class VoiceClipTest {
    private interface Checked { void run() throws IOException; }

    private static void reject(Checked action) {
        try {
            action.run();
            throw new AssertionError("Expected IOException");
        } catch (IOException expected) {}
    }

    private static byte[] clip(int count, int... modes) throws IOException {
        int[] bits = {95, 103, 118, 134, 148, 159, 204, 244};
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write("#!AMR\n".getBytes(StandardCharsets.US_ASCII));
        for (int i = 0; i < count; i++) {
            int mode = modes[i % modes.length];
            out.write((mode << 3) | 4);
            out.write(new byte[(bits[mode] + 7) / 8]);
        }
        return out.toByteArray();
    }

    private static void frames() throws IOException {
        assert VoiceClip.duration(clip(1, 0)) == 20;
        assert VoiceClip.duration(clip(8, 0, 1, 2, 3, 4, 5, 6, 7)) == 160;
        reject(() -> VoiceClip.duration(null));
        reject(() -> VoiceClip.duration(new byte[0]));
        reject(() -> VoiceClip.duration(clip(0, 7)));
        byte[] bad = clip(1, 7);
        bad[5] = '-';
        reject(() -> VoiceClip.duration(bad));
        bad[5] = '\n';
        for (int header : new int[]{0x3c | 0x80, 0x3d, 0x3e, 0x38, 0x44, 0x64, 0x7c}) {
            bad[6] = (byte) header;
            reject(() -> VoiceClip.duration(bad));
        }
        byte[] pair = clip(2, 0, 7);
        reject(() -> VoiceClip.duration(Arrays.copyOf(pair, pair.length - 1)));
        reject(() -> VoiceClip.duration(Arrays.copyOf(pair, pair.length + 1)));
        reject(() -> VoiceClip.duration(clip(3001, 0)));
        reject(() -> VoiceClip.duration(clip(3001, 7)));
    }

    private static MmsMessage roundTrip(MmsMessage draft) throws IOException {
        MmsMessage restored = new MmsMessage();
        MmsPdu.presentation(MmsPdu.decode(MmsPdu.send(draft, "local")), restored);
        return restored;
    }

    private static void limits() throws IOException {
        MmsMessage base = new MmsMessage();
        base.recipient = "+15550000000";
        MmsMessage.Slide slide = new MmsMessage.Slide();
        base.slides.add(slide);
        reject(() -> VoiceClip.capacity(null, 0, 100));
        reject(() -> VoiceClip.capacity(base, -1, 100));
        reject(() -> VoiceClip.attach(base, 1, clip(1, 7), 100));
        reject(() -> VoiceClip.attach(base, 0, null, 100));
        reject(() -> VoiceClip.attach(base, 0, new byte[40], 100));
        byte[] full = clip(3000, 7);
        assert full.length == 96006 && VoiceClip.capacity(base, 0, Integer.MAX_VALUE) == full.length;
        MmsMessage max = VoiceClip.attach(base, 0, full, full.length);
        MmsMessage standalone = roundTrip(max);
        MmsMessage.Slide legacy = standalone.slides.get(0);
        assert legacy.durationMs() == 60000 && Arrays.equals(MmsPicture.sound(legacy), full);
        assert legacy.mime.equals("audio/amr") && legacy.audio.length == 0;
        legacy.text = "\u20ac";
        assert VoiceClip.capacity(standalone, 0, 22) == 19;
        assert VoiceClip.capacity(standalone, 0, Integer.MIN_VALUE) == 0;
        MmsMessage.Slide shortClip = VoiceClip.attach(standalone, 0, clip(1, 0), 22).slides.get(0);
        assert shortClip.durationMs() == 1000 && shortClip.media.length == 0;
        assert shortClip.audio.length == 19 && shortClip.text.equals(legacy.text);
        assert legacy.media.length == full.length && legacy.durationMs() == 60000;
        slide.media = new byte[MmsMessage.MAX_BYTES - 18];
        slide.mime = "image/jpeg";
        assert VoiceClip.capacity(base, 0, Integer.MAX_VALUE) == 18;
        reject(() -> VoiceClip.attach(base, 0, clip(1, 0), Integer.MAX_VALUE));
        slide.seconds = 61;
        reject(() -> VoiceClip.capacity(base, 0, 100));
    }

    private static void template(AssetManager assets, int index, byte[] recording) throws IOException {
        MmsMessage base = StockMms.load(assets, index);
        base.recipient = "+15550000000";
        base.raw = new byte[]{1, 2};
        base.voice = index == 1;
        MmsMessage.Slide first = base.slides.get(0), second = base.slides.get(1);
        assert VoiceClip.duration(first.audio) == 8000;
        int limit = base.payloadBytes() - first.audio.length + recording.length;
        assert VoiceClip.capacity(base, 0, limit) == recording.length;
        assert VoiceClip.capacity(base, 1, limit) == 0;
        reject(() -> VoiceClip.attach(base, 0, recording, limit - 1));
        MmsMessage draft = VoiceClip.attach(base, 0, recording, limit);
        MmsMessage.Slide edited = draft.slides.get(0), other = draft.slides.get(1);
        assert draft != base && draft.id.equals(base.id) && draft.subject.equals(base.subject);
        assert draft.raw != base.raw && Arrays.equals(draft.raw, base.raw) && draft.voice == base.voice;
        assert draft.payloadBytes() == limit && first.audioName.equals("Slide1.amr") && first.durationMs() == 4000;
        assert edited.audioName.equals("Voice.amr") && edited.audioMime.equals("audio/amr");
        assert edited.audio != recording && Arrays.equals(edited.audio, recording) && edited.durationMs() == 1120;
        assert edited.media != first.media && Arrays.equals(edited.media, first.media) && edited.name.equals(first.name);
        assert edited.text.equals(first.text) && edited.background == first.background;
        assert edited.textTop == first.textTop && edited.foreground == first.foreground;
        assert other != second && other.media != second.media && Arrays.equals(other.media, second.media);
        assert other.durationMs() == second.durationMs() && other.text.equals(second.text);
        MmsMessage restored = roundTrip(draft);
        MmsMessage.Slide wire = restored.slides.get(0);
        assert wire.durationMs() == 1120 && wire.audioMime.equals("audio/amr") && Arrays.equals(wire.audio, recording);
        assert Arrays.equals(wire.media, first.media) && wire.text.equals(first.text);
        assert restored.slides.get(1).durationMs() == second.durationMs();
        MmsMessage appended = VoiceClip.attach(base, 1, first.audio, MmsMessage.MAX_BYTES);
        assert appended.slides.get(1).durationMs() == 8000 && second.audio.length == 0;
        assert Arrays.equals(roundTrip(appended).slides.get(1).audio, first.audio);
    }

    public static void main(String[] args) throws IOException {
        Path root = Paths.get(args[0]);
        AssetManager assets = new AssetManager() {
            @Override public InputStream open(String path) throws IOException {
                return Files.newInputStream(root.resolve(path));
            }
        };
        frames();
        limits();
        byte[] recording = Files.readAllBytes(root.resolve("sony/sounds/retrysuccess.amr"));
        template(assets, 0, recording);
        template(assets, 1, recording);
        System.out.println("PASS VoiceClip AMR frames, limits, stock templates, draft copies and MMS round trips");
    }
}
