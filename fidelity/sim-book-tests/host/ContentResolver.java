package android.content;

import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;

public abstract class ContentResolver {
    public abstract Cursor query(Uri uri, String[] projection, String selection,
                                 String[] args, String order, CancellationSignal cancellation);
}
