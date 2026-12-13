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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Private call acceptance settings. AtomicFile needs one lock across all instances. */
final class AcceptStore {
    static final int ALL = 0, LIST = 1, NONE = 2, MAX = 32;
    private static final Object LOCK = new Object();
    private static final int FORMAT = 0x41434301; // ACC, version 1
    private static final int HEADER = 4 + 16 + 1 + 1, CHECKSUM = 32, MAX_NUMBER = 21;
    private static final int LIMIT = HEADER + MAX * (1 + MAX_NUMBER) + CHECKSUM;
    private final AtomicFile file;

    AcceptStore(Context context) {
        this(context.getNoBackupFilesDir());
    }

    AcceptStore(File directory) {
        file = directory == null ? null : new AtomicFile(new File(directory, "accept-calls.bin"));
    }

    /** Reject the entire input on unsafe syntax, including post-dial instructions. */
    static String number(String raw) {
        if (raw == null || raw.length() > 128) return "";
        StringBuilder out = new StringBuilder(MAX_NUMBER);
        int digits = 0;
        boolean group = false, separator = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == ' ') continue;
            if (c >= '0' && c <= '9') {
                if (++digits > 20) return "";
                out.append(c);
                separator = false;
            } else if (c == '+' && out.length() == 0 && !group) {
                out.append(c);
            } else if (c == '(' && !group) {
                group = true;
                separator = true; // Require a digit before closing the group.
            } else if (c == ')' && group && !separator) {
                group = false;
            } else if ((c == '.' || c == '-') && digits > 0 && !separator) {
                separator = true;
            } else {
                return "";
            }
        }
        return digits < 7 || group || separator ? "" : out.toString();
    }

    static final class Snapshot {
        final int mode;
        final boolean damaged;
        final List<String> numbers;
        private final File path;
        private final byte[] stamp;

        private Snapshot(File path, byte[] stamp, int mode, List<String> numbers) {
            this.path = path;
            this.stamp = stamp;
            this.mode = mode;
            damaged = numbers == null;
            this.numbers = damaged ? Collections.emptyList() : Collections.unmodifiableList(numbers);
        }

        private boolean matches(Snapshot before) {
            return stamp != null && before != null && path.equals(before.path)
                    && damaged == before.damaged && Arrays.equals(stamp, before.stamp);
        }
    }

    Snapshot read() {
        synchronized (LOCK) {
            try {
                return load();
            } catch (IOException | RuntimeException unavailable) {
                // Allow calls, but never authorize a reset after an unidentified I/O failure.
                return new Snapshot(null, null, ALL, null);
            }
        }
    }

    boolean save(Snapshot before, int mode, List<String> numbers) {
        try {
            if (before == null || numbers == null || !valid(mode, numbers.size())) return false;
            List<String> clean = new ArrayList<>();
            for (String raw : numbers) {
                String value = number(raw);
                if (clean.size() >= MAX || value.isEmpty() || clean.contains(value)) return false;
                clean.add(value);
            }
            if (!valid(mode, clean.size()) || (before.damaged && (mode != ALL || !clean.isEmpty())))
                return false;
            synchronized (LOCK) {
                if (!load().matches(before)) return false;
                return write(mode, clean);
            }
        } catch (IOException | RuntimeException failure) {
            return false;
        }
    }

    private static boolean valid(int mode, int count) {
        return mode >= ALL && mode <= NONE && count <= MAX && (mode != LIST || count > 0);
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
                // Identify oversized damage by a bounded prefix and filesystem metadata.
                MessageDigest hash = sha256();
                hash.update(data);
                String identity = info.size() + "/" + info.lastModifiedTime() + "/" + info.fileKey();
                return new Snapshot(base, hash.digest(identity.getBytes(StandardCharsets.UTF_8)), ALL, null);
            }
            if (in.read() != -1) throw new IOException();
            byte[] stamp = sha256().digest(data);
            try {
                return decode(base, stamp, data);
            } catch (IOException malformed) {
                return new Snapshot(base, stamp, ALL, null);
            }
        } catch (FileNotFoundException missing) {
            // openRead recovers legacy backups first. Only confirmed absence means first use.
            if (!base.getParentFile().isDirectory() || !Files.notExists(base.toPath(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.notExists(new File(base + ".bak").toPath(), LinkOption.NOFOLLOW_LINKS)) throw missing;
            return new Snapshot(base, new byte[0], ALL, Collections.emptyList());
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    private static Snapshot decode(File base, byte[] stamp, byte[] data) throws IOException {
        int end = data.length - CHECKSUM;
        if (end < HEADER) throw new IOException();
        MessageDigest hash = sha256();
        hash.update(data, 0, end);
        if (!Arrays.equals(hash.digest(), Arrays.copyOfRange(data, end, data.length))) throw new IOException();
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data, 0, end));
        if (in.readInt() != FORMAT) throw new IOException();
        in.readLong();
        in.readLong(); // revision UUID
        int mode = in.readUnsignedByte(), count = in.readUnsignedByte();
        if (!valid(mode, count)) throw new IOException();
        List<String> numbers = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int length = in.readUnsignedByte();
            if (length < 7 || length > MAX_NUMBER) throw new IOException();
            byte[] bytes = new byte[length];
            in.readFully(bytes);
            String value = new String(bytes, StandardCharsets.US_ASCII);
            if (!value.equals(number(value)) || numbers.contains(value)) throw new IOException();
            numbers.add(value);
        }
        if (in.read() != -1) throw new IOException();
        return new Snapshot(base, stamp, mode, numbers);
    }

    private boolean write(int mode, List<String> numbers) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(FORMAT);
        // Even a reset or same-value save invalidates the previous snapshot.
        UUID revision = UUID.randomUUID();
        out.writeLong(revision.getMostSignificantBits());
        out.writeLong(revision.getLeastSignificantBits());
        out.writeByte(mode);
        out.writeByte(numbers.size());
        for (String value : numbers) {
            out.writeByte(value.length());
            out.writeBytes(value);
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
