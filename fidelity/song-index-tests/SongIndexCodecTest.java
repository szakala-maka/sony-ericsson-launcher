package dev.k770.nativeui.media;

import android.content.Context;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;

/** Run with the production codec first on the classpath. */
public final class SongIndexCodecTest {
    public static void main(String[] args) throws Exception {
        Path dir = Files.createDirectory(Paths.get(args[0]).resolve("codec"));
        SongIndex index = new SongIndex(new Context(dir.toFile()));
        short[] pcm = new short[32000];
        for (int i = 0; i < pcm.length; i++) {
            double frequency = 250 + (i / 4000) * 125;
            pcm[i] = (short) (12000 * Math.sin(2 * Math.PI * frequency * i / 8000));
        }
        byte[] print = SongPrint.encode(pcm);
        String uri = "content://media/external/audio/media/9";
        SongIndex.Entry entry = new SongIndex.Entry(uri, "Tone", "", "", pcm.length * 2, 1, print);
        index.save(index.read(), Collections.singletonList(entry), Collections.singletonList(uri));
        SongIndex.Snapshot saved = index.read();
        assert !saved.corrupt() && saved.history().equals(Collections.singletonList(uri));
        assert Arrays.equals(saved.tracks().get(0).print(), print);
        assert Files.size(dir.resolve("song-index.bin")) == print.length + 54 + 29 + 8 + 8;

        print[print.length - 1] ^= 1;
        SongIndex.Entry invalid = new SongIndex.Entry(uri, "Tone", "", "", pcm.length * 2, 1, print);
        try {
            index.save(saved, Collections.singletonList(invalid), saved.history());
            throw new AssertionError("Corrupt fingerprint accepted");
        } catch (IOException expected) {}
        assert SongPrint.valid(index.read().tracks().get(0).print());
        System.out.println("PASS SongIndex with real SongPrint encoding and CRC rejection");
    }
}
