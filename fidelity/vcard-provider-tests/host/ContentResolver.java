package android.content;

import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.FileNotFoundException;
import java.io.InputStream;

// Deliberately forward even foreign authorities so URI checks run in the provider.
public final class ContentResolver {
    private final ContentProvider provider;
    ContentResolver(ContentProvider provider) { this.provider = provider; }
    public String getType(Uri uri) { return provider.getType(uri); }
    public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) {
        return provider.query(uri, columns, where, args, order);
    }
    public ParcelFileDescriptor openFileDescriptor(Uri uri, String mode) throws FileNotFoundException {
        return provider.openFile(uri, mode);
    }
    public InputStream openInputStream(Uri uri) throws FileNotFoundException {
        return openFileDescriptor(uri, "r").stream();
    }
}
