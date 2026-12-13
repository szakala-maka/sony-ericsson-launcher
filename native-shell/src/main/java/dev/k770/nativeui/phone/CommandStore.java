package dev.k770.nativeui.phone;

import android.content.Context;
import android.util.AtomicFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/** Worker-thread storage for feature vectors. All instances share the AtomicFile lock. */
final class CommandStore {
    private static final Object LOCK = new Object();
    private static final int FORMAT = 0x56434D01; // VCM, version 1
    private static final int PHONES = 29, MAX_FEATURES = 8192, MAX_KEY = 21;
    private static final int HEADER = 4 + 16 + 1 + 1, CHECKSUM = 32;
    private static final int LIMIT = HEADER + (PHONES + 3) * (1 + MAX_KEY + 2 + MAX_FEATURES) + CHECKSUM;
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9]{3,20}");
    private final AtomicFile file;

    CommandStore(Context context) {
        this(context.getNoBackupFilesDir());
    }

    CommandStore(File directory) {
        file = directory == null ? null : new AtomicFile(new File(directory, "voice-commands.bin"));
    }

    private static final class State {
        final Map<String, byte[]> tags = new LinkedHashMap<>();
        boolean answer, magic;

        boolean canAnswer() { return tags.containsKey("answer") && tags.containsKey("busy"); }
        boolean canUseMagic() { return tags.containsKey("magic"); }

        private int phoneCount() {
            int count = tags.size();
            if (tags.containsKey("answer")) count--;
            if (tags.containsKey("busy")) count--;
            if (tags.containsKey("magic")) count--;
            return count;
        }

        boolean insert(String key, byte[] features) {
            if (!"answer".equals(key) && !"busy".equals(key) && !"magic".equals(key)) {
                if (key == null || key.length() > MAX_KEY || !PHONE.matcher(key).matches()) return false;
                if (!tags.containsKey(key) && phoneCount() >= PHONES) return false;
            }
            if (!VoicePrint.valid(features)) return false;
            tags.put(key, features);
            return true;
        }
    }

    static final class Snapshot {
        final boolean damaged, answer, magic;
        final Map<String, byte[]> tags;
        private final File path;
        private final byte[] stamp;

        private Snapshot(File path, byte[] stamp, State state) {
            this.path = path;
            this.stamp = stamp;
            damaged = state == null;
            answer = !damaged && state.answer;
            magic = !damaged && state.magic;
            tags = damaged ? Collections.emptyMap() : Collections.unmodifiableMap(state.tags);
        }

        private boolean matches(Snapshot expected) {
            if (stamp == null || expected == null || !path.equals(expected.path)
                    || damaged != expected.damaged || !Arrays.equals(stamp, expected.stamp)) return false;
            // A caller can still modify the arrays in its read-only map.
            for (Map.Entry<String, byte[]> tag : tags.entrySet())
                if (!Arrays.equals(tag.getValue(), expected.tags.get(tag.getKey()))) return false;
            return true;
        }
    }

    Snapshot read() {
        synchronized (LOCK) {
            try {
                return load();
            } catch (IOException | RuntimeException unavailable) {
                // No reliable identity for this failure, so even erase must fail closed.
                return new Snapshot(null, null, null);
            }
        }
    }

    boolean put(Snapshot expected, String key, byte[] features) {
        if (features == null || features.length == 0 || features.length > MAX_FEATURES) return false;
        return update(expected, state -> state.insert(key, features.clone()));
    }

    boolean remove(Snapshot expected, String key) {
        return update(expected, state -> {
            if (state.tags.remove(key) == null) return false;
            state.answer &= state.canAnswer();
            state.magic &= state.canUseMagic();
            return true;
        });
    }

    boolean enable(Snapshot expected, String key, boolean on) {
        return update(expected, state -> {
            if ("answer".equals(key) && (!on || state.canAnswer())) state.answer = on;
            else if ("magic".equals(key) && (!on || state.canUseMagic())) state.magic = on;
            else return false;
            return true;
        });
    }

    boolean erase(Snapshot expected) {
        return update(expected, null);
    }

    private interface Edit { boolean apply(State state); }

    private boolean update(Snapshot expected, Edit edit) {
        synchronized (LOCK) {
            try {
                Snapshot current = load();
                if (!current.matches(expected)) return false;
                State next = new State();
                if (edit != null) {
                    if (current.damaged) return false;
                    next.tags.putAll(current.tags);
                    next.answer = current.answer;
                    next.magic = current.magic;
                    if (!edit.apply(next)) return false;
                }
                // Erase commits an empty revision, invalidating even a pre-enrolment snapshot.
                return save(next);
            } catch (IOException | RuntimeException failure) {
                return false;
            }
        }
    }

    private Snapshot load() throws IOException {
        if (file == null) throw new IOException();
        File base = file.getBaseFile();
        try (DataInputStream in = new DataInputStream(file.openRead())) {
            BasicFileAttributes info = Files.readAttributes(base.toPath(), BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            if (!info.isRegularFile()) throw new IOException();
            byte[] data = new byte[(int) Math.min(info.size(), LIMIT)];
            in.readFully(data);
            if (info.size() > LIMIT) {
                // Never scan an unbounded corrupt file. Bind explicit erase to its prefix and metadata.
                MessageDigest hash = sha256();
                hash.update(data);
                String identity = info.size() + "/" + info.lastModifiedTime() + "/" + info.fileKey();
                return new Snapshot(base, hash.digest(identity.getBytes(StandardCharsets.UTF_8)), null);
            }
            if (in.read() != -1) throw new IOException();
            byte[] stamp = sha256().digest(data);
            try {
                return new Snapshot(base, stamp, decode(data));
            } catch (IOException malformed) {
                return new Snapshot(base, stamp, null);
            }
        } catch (FileNotFoundException missing) {
            // openRead restores legacy .bak files. Do not treat unreadable storage as empty.
            if (!base.getParentFile().isDirectory() || !Files.notExists(base.toPath(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.notExists(new File(base + ".bak").toPath(), LinkOption.NOFOLLOW_LINKS)) throw missing;
            return new Snapshot(base, new byte[0], new State());
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    private static State decode(byte[] data) throws IOException {
        int end = data.length - CHECKSUM;
        if (end < HEADER) throw new IOException();
        MessageDigest hash = sha256();
        hash.update(data, 0, end);
        if (!Arrays.equals(hash.digest(), Arrays.copyOfRange(data, end, data.length))) throw new IOException();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data, 0, end));
        if (in.readInt() != FORMAT) throw new IOException();
        in.readLong();
        in.readLong(); // revision UUID
        int flags = in.readUnsignedByte(), count = in.readUnsignedByte();
        if (flags > 3 || count > PHONES + 3) throw new IOException();
        State state = new State();
        for (int i = 0; i < count; i++) {
            int length = in.readUnsignedByte();
            if (length > MAX_KEY) throw new IOException();
            byte[] name = new byte[length];
            in.readFully(name);
            String key = new String(name, StandardCharsets.US_ASCII);
            int size = in.readUnsignedShort();
            if (size == 0 || size > MAX_FEATURES || state.tags.containsKey(key)) throw new IOException();
            byte[] features = new byte[size];
            in.readFully(features);
            if (!state.insert(key, features)) throw new IOException();
        }
        state.answer = (flags & 1) != 0;
        state.magic = (flags & 2) != 0;
        if (in.read() != -1 || (state.answer && !state.canAnswer()) || (state.magic && !state.canUseMagic()))
            throw new IOException();
        return state;
    }

    private boolean save(State state) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(FORMAT);
        UUID revision = UUID.randomUUID();
        out.writeLong(revision.getMostSignificantBits());
        out.writeLong(revision.getLeastSignificantBits());
        out.writeByte((state.answer ? 1 : 0) | (state.magic ? 2 : 0));
        out.writeByte(state.tags.size());
        for (Map.Entry<String, byte[]> tag : state.tags.entrySet()) {
            out.writeByte(tag.getKey().length());
            out.writeBytes(tag.getKey());
            out.writeShort(tag.getValue().length);
            out.write(tag.getValue());
        }
        out.write(sha256().digest(bytes.toByteArray()));
        byte[] image = bytes.toByteArray();
        FileOutputStream stream = file.startWrite();
        try {
            stream.write(image);
            stream.getFD().sync();
            file.finishWrite(stream);
        } catch (IOException | RuntimeException failure) {
            file.failWrite(stream);
            throw failure;
        }
        // Android can report a failed rename only in logcat.
        Snapshot saved = load();
        return !saved.damaged && Arrays.equals(sha256().digest(image), saved.stamp);
    }
}
