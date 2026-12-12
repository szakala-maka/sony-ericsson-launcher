package dev.k770.nativeui.profiles;

import java.io.*;
import java.nio.file.*;
import java.util.zip.CRC32;

/** Bounded, versioned local state. A malformed file is preserved and never silently reset. */
final class ProfileStore {
    private static final int MAGIC = 0x53505246, VERSION = 1, LIMIT = 16384;
    private final Path file;
    interface BeforeReplace { void run(Path pending) throws IOException; }
    private final BeforeReplace beforeReplace;
    ProfileStore(File file) { this(file, null); }
    ProfileStore(File file, BeforeReplace hook) { this.file = file.toPath(); beforeReplace = hook; }
    ProfileModel.Catalog load() throws IOException {
        if (!Files.exists(file)) return null;
        try (InputStream input = Files.newInputStream(file); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024]; int size;
            while ((size = input.read(buffer)) != -1) {
                if (data.size() + size > LIMIT) throw new IOException("Stored profiles exceed supported bounds; file preserved.");
                data.write(buffer, 0, size);
            }
            return decode(data.toByteArray());
        }
    }
    void save(ProfileModel.Catalog catalog) throws IOException {
        byte[] bytes = encode(catalog);
        Files.createDirectories(file.getParent()); Path pending = file.resolveSibling(file.getFileName() + ".pending");
        try {
            try (FileOutputStream out = new FileOutputStream(pending.toFile())) { out.write(bytes); out.flush(); out.getFD().sync(); }
            if (beforeReplace != null) beforeReplace.run(pending);
            Files.move(pending, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException error) {
            try { Files.deleteIfExists(pending); } catch (IOException ignored) { /* Preserve original failure. */ }
            throw error;
        }
    }
    static byte[] encode(ProfileModel.Catalog catalog) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(buffer)) {
            out.writeInt(MAGIC); out.writeInt(VERSION); out.writeLong(catalog.baselineTime);
            write(out, catalog.baseline); out.writeInt(catalog.lastApplied); out.writeInt(ProfileModel.COUNT);
            for (ProfileModel.Profile profile : catalog.profiles()) {
                out.writeInt(profile.id); out.writeUTF(profile.name); write(out, profile.values);
            }
            CRC32 crc = new CRC32(); crc.update(buffer.toByteArray()); out.writeLong(crc.getValue());
        }
        return buffer.toByteArray();
    }
    static ProfileModel.Catalog decode(byte[] bytes) throws IOException {
        if (bytes == null || bytes.length < 48 || bytes.length > LIMIT) throw new IOException("Invalid stored profiles; file preserved.");
        CRC32 crc = new CRC32(); crc.update(bytes, 0, bytes.length - 8);
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (in.readInt() != MAGIC || in.readInt() != VERSION) throw new IOException("Unsupported profile storage version; file preserved.");
            long time = in.readLong(); ProfileModel.Values baseline = read(in); int applied = in.readInt();
            if (in.readInt() != ProfileModel.COUNT) throw new IOException("Invalid stored profile count");
            ProfileModel.Profile[] profiles = new ProfileModel.Profile[ProfileModel.COUNT];
            for (int i = 0; i < profiles.length; i++) profiles[i] = new ProfileModel.Profile(in.readInt(), in.readUTF(), read(in));
            if (in.readLong() != crc.getValue() || in.available() != 0) throw new IOException("Stored profile integrity check failed; file preserved.");
            return new ProfileModel.Catalog(baseline, time, profiles, applied);
        } catch (IllegalArgumentException error) { throw new IOException("Invalid stored profile data; file preserved.", error); }
    }
    private static void write(DataOutputStream out, ProfileModel.Values value) throws IOException {
        out.writeInt(value.mode); out.writeInt(value.volume); out.writeInt(value.vibration);
    }
    private static ProfileModel.Values read(DataInputStream in) throws IOException {
        return new ProfileModel.Values(in.readInt(), in.readInt(), in.readInt());
    }
}
