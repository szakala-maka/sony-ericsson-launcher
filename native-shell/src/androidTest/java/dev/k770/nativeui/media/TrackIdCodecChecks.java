package dev.k770.nativeui.media;

import android.content.Context;
import android.content.ContextWrapper;
import android.net.Uri;
import android.os.Looper;

import java.io.File;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Worker-only TrackID checks using packaged audio and a disposable private index. */
public final class TrackIdCodecChecks {
    private static final int RATE = 8000;
    private int assertions;

    private TrackIdCodecChecks() {}

    public static int run(Context context) throws Exception {
        TrackIdCodecChecks checks = new TrackIdCodecChecks();
        checks.check(!Looper.getMainLooper().isCurrentThread(), "TrackID needs a worker");
        checks.exercise(context);
        return checks.assertions;
    }

    private void exercise(Context context) throws Exception {
        Uri alarm = Uri.parse("android.resource://dev.k770.launcher/raw/alarm_wonderful");
        short[] pcm = SongDecoder.read(context, alarm, 18);
        // The 16.25 s AAC may include encoder delay and trailing padding.
        check(Math.abs(pcm.length - 16.25 * RATE) < RATE / 4, "Alarm length " + pcm.length);
        byte[] reference = SongPrint.encode(pcm);
        byte[] query = SongPrint.encode(Arrays.copyOfRange(pcm, 17291, 17291 + 6 * RATE));
        check(SongPrint.valid(reference) && SongPrint.valid(query), "Alarm fingerprints");
        check(SongPrint.match(query, Collections.singletonList(reference)) == 0, "Alarm excerpt");
        MediaItem example = new SongLibrary(context).example();
        check(alarm.equals(example.uri) && "Wonderful alarm".equals(example.title), "Example identity");

        checkSynthetic(reference);
        checkInterruptions(context, alarm, pcm, query, reference);
        checkIndex(context, reference, query);
    }

    private void checkSynthetic(byte[] alarm) throws Exception {
        short[] song = melody(42);
        byte[] reference = SongPrint.encode(song);
        byte[] other = SongPrint.encode(melody(123));
        List<byte[]> library = Arrays.asList(other, reference, alarm);
        // Start between analysis frames. Attenuate, add an echo, DC offset and seeded noise.
        int start = 2 * RATE + 117;
        short[] clip = Arrays.copyOfRange(song, start, start + 6 * RATE);
        check(SongPrint.match(SongPrint.encode(clip), library) == 1, "Clean synthetic excerpt");
        Random noise = new Random(17);
        for (int i = 0; i < clip.length; i++) {
            clip[i] = (short) (clip[i] / 3 + song[start + i - 133] / 20
                    + 150 + noise.nextInt(1001) - 500);
        }
        byte[] distorted = SongPrint.encode(clip);
        check(SongPrint.match(distorted, library) == 1, "Distorted synthetic excerpt");
        check(SongPrint.match(distorted, Arrays.asList(other, alarm)) == -1, "Absent song");
        check(SongPrint.match(distorted, Arrays.asList(reference, reference.clone())) == -1,
                "Ambiguous duplicate fingerprints");
        byte[] partial = SongPrint.encode(Arrays.copyOfRange(song, start + RATE, start + 4 * RATE));
        check(SongPrint.match(distorted, Collections.singletonList(partial)) == 0, "Short reference");
        byte[] damaged = distorted.clone();
        damaged[damaged.length - 1] ^= 1;
        check(!SongPrint.valid(damaged) && SongPrint.match(damaged, library) == -1, "Damaged query");
        expect(IllegalArgumentException.class, () -> SongPrint.encode(new short[6 * RATE]), "Silence");
        expect(IllegalArgumentException.class, () -> SongPrint.encode(Arrays.copyOf(song, 3 * RATE - 1)),
                "Undersized excerpt");
    }

    private static short[] melody(int seed) {
        short[] pcm = new short[10 * RATE];
        Random notes = new Random(seed);
        for (int start = 0; start < pcm.length; start += RATE / 4) {
            double frequency = 220 * Math.pow(2, notes.nextInt(24) / 12.0);
            for (int i = 0; i < RATE / 4; i++) {
                double phase = i * 2 * Math.PI * frequency / RATE;
                pcm[start + i] = (short) (10000 * Math.sin(phase) + 4000 * Math.sin(2 * phase));
            }
        }
        return pcm;
    }

    private void checkInterruptions(Context context, Uri alarm, short[] pcm, byte[] query,
                                    byte[] reference) throws Exception {
        Thread worker = Thread.currentThread();
        try {
            worker.interrupt();
            expect(InterruptedIOException.class, () -> SongDecoder.read(context, alarm, 18),
                    "Interrupted decode");
            check(worker.isInterrupted(), "Decoder lost interrupt");
            expect(IllegalArgumentException.class, () -> SongPrint.encode(pcm), "Interrupted analysis");
            check(worker.isInterrupted(), "Analysis lost interrupt");
            check(SongPrint.match(query, Collections.singletonList(reference)) == -1, "Interrupted match");
            check(worker.isInterrupted(), "Matcher lost interrupt");
        } finally {
            Thread.interrupted();
        }
    }

    private void checkIndex(Context context, byte[] reference, byte[] query) throws Exception {
        Path directory = Files.createTempDirectory(context.getCacheDir().toPath(), "trackid-");
        try {
            // Deliberately omit a base context so the index cannot reach the launcher's files.
            Context isolated = new ContextWrapper(null) {
                @Override public File getNoBackupFilesDir() { return directory.toFile(); }
            };
            SongIndex index = new SongIndex(isolated);
            SongIndex.Snapshot empty = index.read();
            check(!empty.corrupt() && empty.tracks().isEmpty() && empty.history().isEmpty(), "New index");
            // This identity is serialized only. Never resolve it against MediaStore.
            String id = "content://media/external/audio/media/42";
            SongIndex.Entry entry = new SongIndex.Entry(id, "Test", "Artist", "Album", 123, 456, reference);
            List<SongIndex.Entry> tracks = Collections.singletonList(entry);
            List<String> history = Collections.singletonList(id);
            index.save(empty, tracks, history);
            SongIndex reopened = new SongIndex(isolated);
            SongIndex.Snapshot saved = reopened.read();
            check(!saved.corrupt() && saved.tracks().size() == 1 && saved.history().equals(history),
                    "Reopened index and history");
            SongIndex.Entry restored = saved.tracks().get(0);
            check(id.equals(restored.uri) && entry.title.equals(restored.title)
                    && entry.artist.equals(restored.artist) && entry.album.equals(restored.album)
                    && entry.size == restored.size && entry.modified == restored.modified, "Index metadata");
            check(Arrays.equals(reference, restored.print())
                    && SongPrint.match(query, Collections.singletonList(restored.print())) == 0,
                    "Match from stored fingerprint");
            expect(IOException.class, () -> index.clear(empty), "Stale clear");
            expect(IOException.class, () -> index.save(saved, Arrays.asList(entry, entry), history),
                    "Duplicate song identity");
            expect(IOException.class, () -> index.save(saved, tracks, Arrays.asList(id, id)),
                    "Duplicate history");
            check(index.read().history().equals(history), "Rejected writes preserved history");

            Path file = directory.resolve("song-index.bin");
            byte[] image = Files.readAllBytes(file);
            image[image.length - 1] ^= 1;
            Files.write(file, image);
            SongIndex.Snapshot broken = reopened.read();
            check(broken.corrupt() && broken.tracks().isEmpty() && broken.history().isEmpty(),
                    "Damaged index exposed data");
            expect(IOException.class, () -> index.save(broken, tracks, history), "Overwrite damaged index");
            reopened.clear(broken);
            SongIndex.Snapshot cleared = index.read();
            check(!cleared.corrupt() && cleared.tracks().isEmpty() && cleared.history().isEmpty(),
                    "Index recovery");
        } finally {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
                for (Path file : files) Files.delete(file);
            }
            Files.delete(directory);
        }
    }

    private interface Operation { void run() throws Exception; }

    private void expect(Class<? extends Exception> type, Operation operation, String label) throws Exception {
        try {
            operation.run();
        } catch (Exception failure) {
            if (!type.isInstance(failure)) throw failure;
            assertions++;
            return;
        }
        throw new AssertionError(label + " was accepted");
    }

    private void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
        assertions++;
    }
}
