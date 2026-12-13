package android.util;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Host substitute supporting legacy recovery, abandoned staging files and commit failures. */
public final class AtomicFile {
    private final File base, staging, backup;
    public static boolean failRead, failWrite, dropCommit;
    public static int starts, rollbacks;

    public AtomicFile(File base) {
        this.base = base;
        staging = new File(base + ".new");
        backup = new File(base + ".bak");
    }

    public File getBaseFile() { return base; }

    public FileInputStream openRead() throws FileNotFoundException {
        if (failRead) throw new SecurityException();
        if (backup.exists()) replace(backup);
        if (base.exists() && staging.exists()) staging.delete();
        return new FileInputStream(base);
    }

    public FileOutputStream startWrite() throws IOException {
        starts++;
        return new FileOutputStream(staging) {
            @Override public void write(byte[] data) throws IOException {
                if (failWrite) {
                    super.write(data, 0, data.length / 2);
                    throw new IOException("Synthetic short write");
                }
                super.write(data);
            }
        };
    }

    public void finishWrite(FileOutputStream out) {
        close(out);
        if (!dropCommit) replace(staging);
    }

    public void failWrite(FileOutputStream out) {
        rollbacks++;
        close(out);
        staging.delete();
    }

    private void replace(File source) {
        try {
            Files.move(source.toPath(), base.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static void close(FileOutputStream out) {
        try {
            out.close();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
