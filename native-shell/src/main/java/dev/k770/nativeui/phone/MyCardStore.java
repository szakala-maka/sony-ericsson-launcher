package dev.k770.nativeui.phone;

import android.content.Context;
import android.util.AtomicFile;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** Worker-thread storage for one local card. AtomicFile needs one lock across all instances. */
final class MyCardStore {
    private static final Object LOCK = new Object();
    // MYC v1, revision UUID, canonical vCard 3.0 (empty after delete), SHA-256 of all preceding bytes.
    private static final int FORMAT = 0x4d594301, HEADER = 4 + 16, CHECKSUM = 32;
    private static final int LIMIT = 64 * 1024;
    private final AtomicFile file;

    MyCardStore(Context context) {
        File directory = context.getNoBackupFilesDir();
        file = directory == null ? null : new AtomicFile(new File(directory, "my-card.bin"));
    }

    static final class Snapshot {
        private final File path;
        private final byte[] stamp;
        private final boolean corrupt;
        private final ContactCard card;

        private Snapshot(File path, byte[] stamp, boolean corrupt, ContactCard card) {
            this.path = path;
            this.stamp = stamp;
            this.corrupt = corrupt;
            this.card = card;
        }

        boolean corrupt() { return corrupt; }
        boolean present() { return card != null; }
        ContactCard card() { return present() ? card.copy() : new ContactCard(); }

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
                throw new IOException("Unable to read My card.", unavailable);
            }
        }
    }

    Snapshot save(Snapshot before, ContactCard draft) throws IOException {
        if (draft == null || draft.source() != null) throw new IOException("Expected a local card.");
        byte[] payload = VCardCodec.encode(draft);
        // Interchange can normalize phone types, dates and line breaks or drop provider row IDs.
        if (!draft.sameFields(decodeCard(payload))) throw new IOException("Cannot preserve all card fields.");
        return replace(before, payload);
    }

    Snapshot delete(Snapshot before) throws IOException {
        // Persist a new revision even when already empty, so pre-delete snapshots stay stale.
        return replace(before, new byte[0]);
    }

    private Snapshot replace(Snapshot before, byte[] payload) throws IOException {
        if (payload.length > LIMIT - HEADER - CHECKSUM) throw new IOException("Card too large.");
        synchronized (LOCK) {
            try {
                Snapshot current = load();
                if (!current.matches(before)) throw new IOException("My card has changed.");
                if (current.corrupt && payload.length != 0) throw new IOException("Delete damaged card first.");
                return write(payload);
            } catch (RuntimeException unavailable) {
                throw new IOException("Unable to update My card.", unavailable);
            }
        }
    }

    private Snapshot write(byte[] payload) throws IOException {
        UUID revision = UUID.randomUUID();
        ByteBuffer buffer = ByteBuffer.allocate(HEADER + payload.length + CHECKSUM);
        buffer.putInt(FORMAT).putLong(revision.getMostSignificantBits())
                .putLong(revision.getLeastSignificantBits()).put(payload);
        byte[] image = buffer.array();
        MessageDigest hash = sha256();
        hash.update(image, 0, buffer.position());
        buffer.put(hash.digest());

        FileOutputStream out = file.startWrite();
        try {
            out.write(image);
            out.getFD().sync();
            file.finishWrite(out);
        } catch (IOException | RuntimeException failure) {
            file.failWrite(out);
            throw failure;
        }
        // AtomicFile can log a failed rename without throwing.
        Snapshot saved = load();
        if (saved.corrupt || !Arrays.equals(saved.stamp, hash.digest(image)))
            throw new IOException("My card write did not commit.");
        return saved;
    }

    private Snapshot load() throws IOException {
        if (file == null) throw new IOException("Private storage unavailable.");
        File base = file.getBaseFile();
        try (FileInputStream stream = file.openRead()) {
            DataInputStream in = new DataInputStream(stream);
            BasicFileAttributes info = Files.readAttributes(base.toPath(), BasicFileAttributes.class,
                    LinkOption.NOFOLLOW_LINKS);
            if (!info.isRegularFile()) throw new IOException("Expected a regular file.");
            byte[] image = new byte[(int) Math.min(info.size(), LIMIT)];
            in.readFully(image);
            if (info.size() > LIMIT) {
                // Fingerprint both ends plus metadata without scanning a huge damaged file.
                MessageDigest hash = sha256();
                hash.update(image);
                stream.getChannel().position(info.size() - LIMIT);
                in.readFully(image);
                hash.update(image);
                String identity = info.size() + "/" + info.lastModifiedTime() + "/" + info.fileKey();
                return new Snapshot(base, hash.digest(identity.getBytes(StandardCharsets.UTF_8)), true, null);
            }
            if (in.read() != -1) throw new IOException("My card changed during read.");
            byte[] stamp = sha256().digest(image);
            try {
                return new Snapshot(base, stamp, false, decode(image));
            } catch (IOException malformed) {
                return new Snapshot(base, stamp, true, null);
            }
        } catch (FileNotFoundException missing) {
            // openRead recovers legacy backups. A failed recovery or access error is not first use.
            if (!base.getParentFile().isDirectory() || !Files.notExists(base.toPath(), LinkOption.NOFOLLOW_LINKS)
                    || !Files.notExists(new File(base + ".bak").toPath(), LinkOption.NOFOLLOW_LINKS)) throw missing;
            return new Snapshot(base, new byte[0], false, null);
        }
    }

    private static ContactCard decode(byte[] image) throws IOException {
        int end = image.length - CHECKSUM;
        if (end < HEADER || ByteBuffer.wrap(image).getInt() != FORMAT) throw new IOException();
        MessageDigest hash = sha256();
        hash.update(image, 0, end);
        if (!Arrays.equals(hash.digest(), Arrays.copyOfRange(image, end, image.length))) throw new IOException();
        return end == HEADER ? null : decodeCard(Arrays.copyOfRange(image, HEADER, end));
    }

    private static ContactCard decodeCard(byte[] payload) throws IOException {
        List<ContactCard> cards = VCardCodec.read(new ByteArrayInputStream(payload));
        // Reject multiple cards, alternate versions, ignored properties and duplicate fields.
        if (cards.size() != 1 || !Arrays.equals(payload, VCardCodec.encode(cards.get(0))))
            throw new IOException("Invalid My card payload.");
        return cards.get(0);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }
}
