package dev.k770.nativeui.mms;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** AMR-NB recordings for the private MMS composer. */
final class VoiceClip {
    private static final byte[] HEADER = "#!AMR\n".getBytes(StandardCharsets.US_ASCII);
    // Octets including the frame header for the eight AMR-NB speech modes.
    private static final int[] FRAME_BYTES = {13, 14, 16, 18, 20, 21, 27, 32};
    private static final int MAX_BYTES = 96_006;

    private VoiceClip() {}

    static int duration(byte[] amr) throws IOException {
        if (amr == null || amr.length <= HEADER.length || amr.length > MAX_BYTES)
            throw new IOException("Invalid voice recording size");
        for (int i = 0; i < HEADER.length; i++) {
            if (amr[i] != HEADER[i]) throw new IOException("Expected mono AMR-NB recording");
        }
        int ms = 0;
        for (int pos = HEADER.length; pos < amr.length; ) {
            int header = amr[pos] & 0xff;
            int type = header >> 3;
            // Only good speech frames (Q=1), with the storage header padding clear.
            if (type >= FRAME_BYTES.length || (header & 7) != 4)
                throw new IOException("Invalid AMR speech frame");
            pos += FRAME_BYTES[type];
            if (pos > amr.length) throw new IOException("Incomplete AMR speech frame");
            ms += 20;
            if (ms > 60_000) throw new IOException("Voice recording exceeds 60 seconds");
        }
        return ms;
    }

    static int capacity(MmsMessage base, int index, int maximum) throws IOException {
        if (base == null || index < 0 || index >= base.slides.size())
            throw new IOException("Missing MMS slide");
        base.validateSlides();
        int retained = base.payloadBytes() - MmsPicture.sound(base.slides.get(index)).length;
        int limit = Math.max(0, Math.min(maximum, MmsMessage.MAX_BYTES));
        return Math.max(0, Math.min(MAX_BYTES, limit - retained));
    }

    static MmsMessage attach(MmsMessage base, int index, byte[] amr, int maximum) throws IOException {
        if (amr == null || amr.length > capacity(base, index, maximum))
            throw new IOException("Voice recording missing or too large");
        byte[] recording = amr.clone();
        int ms = Math.max(1000, duration(recording));
        MmsMessage next = MmsPicture.attach(base, index, "audio/amr", recording, maximum);
        MmsMessage.Slide slide = next.slides.get(index);
        slide.audioName = "Voice.amr";
        slide.seconds = ms / 1000;
        slide.extraMillis = ms % 1000;
        next.validateSlides();
        return next;
    }
}
