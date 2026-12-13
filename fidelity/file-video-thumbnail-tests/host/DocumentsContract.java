package android.provider;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.net.Uri;
import android.os.CancellationSignal;

public final class DocumentsContract {
    public static String getDocumentId(Uri uri) {
        String[] parts = uri.getPath().split("/document/");
        if (parts.length != 2) throw new IllegalArgumentException();
        return parts[1];
    }
    public static Bitmap getDocumentThumbnail(ContentResolver resolver, Uri uri, Point size, CancellationSignal signal) {
        return resolver.thumbnail(uri, size.x, size.y, signal, true);
    }
}
