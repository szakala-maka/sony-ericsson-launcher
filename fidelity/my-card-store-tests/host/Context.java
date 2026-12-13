package android.content;

import java.io.File;

/** Host-only private directory. No provider or other Android services. */
public final class Context {
    private final File directory;

    public Context(File directory) { this.directory = directory; }
    public File getNoBackupFilesDir() { return directory; }
}
