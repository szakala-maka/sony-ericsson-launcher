package android.content;

import android.database.Cursor;
import android.net.Uri;
import java.util.ArrayList;

public abstract class ContentResolver {
    public abstract Cursor query(Uri uri,String[] columns,String selection,String[] args,String sort);
    public abstract ContentProviderResult[] applyBatch(String authority,ArrayList<ContentProviderOperation> ops);
}
