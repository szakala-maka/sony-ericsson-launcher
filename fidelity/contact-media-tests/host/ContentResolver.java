package android.content;
import android.database.Cursor;
import android.net.Uri;
import java.io.*;
public abstract class ContentResolver {
    public abstract Cursor query(Uri uri,String[] columns,String selection,String[] args,String sort);
    public abstract InputStream openInputStream(Uri uri) throws FileNotFoundException;
}
