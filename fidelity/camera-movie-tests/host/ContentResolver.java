package android.content;

import android.net.Uri;
import android.provider.MediaStore;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public final class ContentResolver {
    public final Uri row = new Uri();
    public ContentValues inserted, updated;
    public String fail = "";
    public boolean closed, deleted;
    public final ByteArrayOutputStream bytes = new ByteArrayOutputStream() {
        @Override public void close() throws IOException {
            if ("close".equals(fail)) throw new IOException("Storage full");
            closed = true;
        }
    };

    public Uri insert(Uri collection, ContentValues values) {
        if (collection != MediaStore.Video.Media.EXTERNAL_CONTENT_URI || inserted != null)
            throw new AssertionError("Unexpected insert");
        inserted = values;
        return "insert".equals(fail) ? null : row;
    }
    public OutputStream openOutputStream(Uri uri, String mode) {
        if (uri != row || !"w".equals(mode)) throw new AssertionError("Unexpected write");
        if ("denied".equals(fail)) throw new SecurityException();
        return "open".equals(fail) ? null : bytes;
    }
    public int update(Uri uri, ContentValues values, String where, String[] args) {
        if (uri != row || !closed || updated != null) throw new AssertionError("Unexpected update");
        updated = values;
        return "update".equals(fail) ? 0 : 1;
    }
    public int delete(Uri uri, String where, String[] args) {
        if (uri != row || inserted == null || deleted) throw new AssertionError("Unexpected deletion");
        deleted = true;
        return 1;
    }
}
