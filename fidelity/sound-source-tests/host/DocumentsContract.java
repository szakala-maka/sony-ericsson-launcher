package android.provider;

import android.net.Uri;

public final class DocumentsContract {
    public static String getDocumentId(Uri uri) {
        String[] parts = uri.getPath().split("/document/");
        if (parts.length != 2) throw new IllegalArgumentException();
        return parts[1];
    }
}
