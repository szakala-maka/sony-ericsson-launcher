package dev.k770.nativeui.media;

import android.content.Context;
import android.util.AtomicFile;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Worker-thread storage for local song fingerprints and newest-first match history. */
final class SongIndex {
    private static final Object LOCK = new Object(); // AtomicFile has no inter-instance locking.
    private static final String PREFIX = "content://media/external/audio/media/";
    private static final int MAX_TRACKS = 128, MAX_HISTORY = 20, MAX_TEXT = 254, MAX_PRINT = 49152;
    // SNG v1, UUID revision, counted tracks, counted history IDs, SHA-256 over preceding bytes.
    private static final int FORMAT = 0x534e4701, HEADER = 4 + 16, CHECKSUM = 32;
    private static final int FIXED = HEADER + 2 + CHECKSUM;
    private static final int TRACK_FIXED = 3 * 8 + 3 + 2; // ID, size, modified, text lengths, print length
    private static final int LIMIT = FIXED + MAX_TRACKS * (TRACK_FIXED + 6 * MAX_TEXT + MAX_PRINT)
            + MAX_HISTORY * 8;
    private final AtomicFile file;

    SongIndex(Context context) {
        File directory = context.getNoBackupFilesDir();
        file = directory == null ? null : new AtomicFile(new File(directory, "song-index.bin"));
    }

    static final class Entry {
        final String uri, title, artist, album;
        final long size, modified;
        private final byte[] print;

        Entry(String uri, String title, String artist, String album, long size, long modified, byte[] print) {
            this.uri = uri;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.size = size;
            this.modified = modified;
            this.print = print == null || print.length > MAX_PRINT ? null : print.clone();
        }

        byte[] print() { return print == null ? null : print.clone(); }
    }

    static final class Snapshot {
        private final File path;
        private final byte[] stamp;
        private final boolean corrupt;
        private final List<Entry> tracks;
        private final List<String> history;

        private Snapshot(File path, byte[] stamp, boolean corrupt, List<Entry> tracks, List<String> history) {
            this.path = path;
            this.stamp = stamp;
            this.corrupt = corrupt;
            this.tracks = Collections.unmodifiableList(tracks);
            this.history = Collections.unmodifiableList(history);
        }

        boolean corrupt() { return corrupt; }
        List<Entry> tracks() { return tracks; }
        List<String> history() { return history; }

        private boolean matches(Snapshot before) {
            return before != null && path.equals(before.path) && corrupt == before.corrupt
                    && Arrays.equals(stamp, before.stamp);
        }
    }

    Snapshot read() throws IOException {
        synchronized (LOCK) {
            try {
                return load();
            } catch (RuntimeException unavailable) {
                throw new IOException("Unable to read song index.", unavailable);
            }
        }
    }

    Snapshot save(Snapshot before, List<Entry> tracks, List<String> history) throws IOException {
        if (tracks == null || history == null || tracks.size() > MAX_TRACKS || history.size() > MAX_HISTORY)
            throw new IOException("Invalid song index lists.");
        return replace(before, new ArrayList<>(tracks), new ArrayList<>(history), false);
    }

    Snapshot clear(Snapshot before) throws IOException {
        // Even clearing an empty index advances the revision.
        return replace(before, Collections.emptyList(), Collections.emptyList(), true);
    }

    private Snapshot replace(Snapshot before, List<Entry> tracks, List<String> history, boolean reset)
            throws IOException {
        synchronized (LOCK) {
            try {
                Snapshot current = load();
                if (!current.matches(before)) throw new IOException("Song index has changed.");
                if (current.corrupt && !reset) throw new IOException("Clear damaged song index first.");
                byte[] image = encode(tracks, history);
                FileOutputStream out = file.startWrite();
                try {
                    out.write(image);
                    out.getFD().sync();
                    file.finishWrite(out);
                } catch (IOException | RuntimeException failure) {
                    file.failWrite(out);
                    throw failure;
                }
                // AtomicFile may only log a failed rename.
                Snapshot saved = load();
                if (saved.corrupt || !Arrays.equals(saved.stamp, sha256().digest(image)))
                    throw new IOException("Song index write did not commit.");
                return saved;
            } catch (RuntimeException unavailable) {
                throw new IOException("Unable to update song index.", unavailable);
            }
        }
    }

    private Snapshot load() throws IOException {
        if (file == null) throw new IOException("Private storage unavailable.");
        File base = file.getBaseFile();
        try (FileInputStream stream = file.openRead()) {
            BasicFileAttributes info = Files.readAttributes(base.toPath(), BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            if (!info.isRegularFile()) throw new IOException("Expected a regular file.");
            DataInputStream in = new DataInputStream(stream);
            if (info.size() > LIMIT) {
                // Keep recovery bounded even for an arbitrarily large damaged file.
                MessageDigest hash = sha256();
                byte[] sample = new byte[65536];
                in.readFully(sample);
                hash.update(sample);
                stream.getChannel().position(info.size() - sample.length);
                in.readFully(sample);
                hash.update(sample);
                String identity = info.size() + "/" + info.lastModifiedTime() + "/" + info.fileKey();
                return empty(base, hash.digest(identity.getBytes(StandardCharsets.UTF_8)), true);
            }
            byte[] image = new byte[(int) info.size()];
            in.readFully(image);
            if (in.read() != -1) throw new IOException("Song index changed during read.");
            byte[] stamp = sha256().digest(image);
            try {
                return decode(base, stamp, image);
            } catch (IOException | BufferUnderflowException malformed) {
                return empty(base, stamp, true);
            }
        } catch (FileNotFoundException missing) {
            // openRead recovers legacy backups. Failed recovery or access is not first use.
            if (!base.getParentFile().isDirectory() || !Files.notExists(base.toPath(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.notExists(new File(base + ".bak").toPath(), LinkOption.NOFOLLOW_LINKS)) throw missing;
            return empty(base, new byte[0], false);
        }
    }

    private static Snapshot empty(File path, byte[] stamp, boolean corrupt) {
        return new Snapshot(path, stamp, corrupt, Collections.emptyList(), Collections.emptyList());
    }

    private static long id(String uri) throws IOException {
        if (uri != null && uri.startsWith(PREFIX) && uri.length() <= PREFIX.length() + 19) {
            try {
                long value = Long.parseLong(uri.substring(PREFIX.length()));
                if (value > 0 && uri.equals(PREFIX + value)) return value;
            } catch (NumberFormatException invalid) {
                throw new IOException("Invalid media ID.", invalid);
            }
        }
        throw new IOException("Invalid media URI.");
    }

    private static int textLength(String text) throws IOException {
        if (text == null || text.length() > MAX_TEXT) throw new IOException("Invalid song metadata.");
        return text.length();
    }

    private static int validate(List<Entry> tracks, List<String> history) throws IOException {
        if (tracks.size() > MAX_TRACKS || history.size() > MAX_HISTORY) throw new IOException("Index too large.");
        int length = FIXED + history.size() * 8;
        Set<String> remaining = new HashSet<>();
        for (Entry entry : tracks) {
            if (entry == null || entry.size < 0 || entry.modified < 0 || !remaining.add(entry.uri)
                    || entry.print == null || entry.print.length == 0 || !SongPrint.valid(entry.print))
                throw new IOException("Invalid song entry.");
            id(entry.uri);
            length += TRACK_FIXED + entry.print.length
                    + 2 * (textLength(entry.title) + textLength(entry.artist) + textLength(entry.album));
        }
        for (String uri : history)
            if (!remaining.remove(uri)) throw new IOException("Unknown or repeated history item.");
        return length;
    }

    private static byte[] encode(List<Entry> tracks, List<String> history) throws IOException {
        ByteBuffer out = ByteBuffer.allocate(validate(tracks, history));
        UUID revision = UUID.randomUUID();
        out.putInt(FORMAT).putLong(revision.getMostSignificantBits()).putLong(revision.getLeastSignificantBits());
        out.put((byte) tracks.size());
        for (Entry entry : tracks) {
            out.putLong(id(entry.uri)).putLong(entry.size).putLong(entry.modified);
            putText(out, entry.title);
            putText(out, entry.artist);
            putText(out, entry.album);
            out.putShort((short) entry.print.length).put(entry.print);
        }
        out.put((byte) history.size());
        for (String uri : history) out.putLong(id(uri));
        MessageDigest hash = sha256();
        hash.update(out.array(), 0, out.position());
        out.put(hash.digest());
        return out.array();
    }

    private static Snapshot decode(File path, byte[] stamp, byte[] image) throws IOException {
        if (image.length < FIXED) throw new IOException();
        int end = image.length - CHECKSUM;
        MessageDigest hash = sha256();
        hash.update(image, 0, end);
        if (!Arrays.equals(hash.digest(), Arrays.copyOfRange(image, end, image.length))) throw new IOException();
        ByteBuffer in = ByteBuffer.wrap(image, 0, end);
        if (in.getInt() != FORMAT) throw new IOException();
        in.position(HEADER);
        int count = in.get() & 0xff;
        if (count > MAX_TRACKS) throw new IOException();
        List<Entry> tracks = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long id = in.getLong(), size = in.getLong(), modified = in.getLong();
            String title = getText(in), artist = getText(in), album = getText(in);
            int length = in.getShort() & 0xffff;
            if (length > MAX_PRINT || length > in.remaining()) throw new IOException();
            byte[] print = new byte[length];
            in.get(print);
            tracks.add(new Entry(PREFIX + id, title, artist, album, size, modified, print));
        }
        int matches = in.get() & 0xff;
        if (matches > MAX_HISTORY || in.remaining() != matches * 8) throw new IOException();
        List<String> history = new ArrayList<>(matches);
        for (int i = 0; i < matches; i++) history.add(PREFIX + in.getLong());
        validate(tracks, history);
        return new Snapshot(path, stamp, false, tracks, history);
    }

    // One unsigned length byte followed by that many UTF-16 code units.
    private static void putText(ByteBuffer out, String text) {
        out.put((byte) text.length());
        for (int i = 0; i < text.length(); i++) out.putChar(text.charAt(i));
    }

    private static String getText(ByteBuffer in) throws IOException {
        int length = in.get() & 0xff;
        if (length > MAX_TEXT) throw new IOException();
        char[] chars = new char[length];
        for (int i = 0; i < length; i++) chars[i] = in.getChar();
        return new String(chars);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
