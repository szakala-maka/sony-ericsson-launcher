package android.content;

import android.net.Uri;

public class Context {
    public final ContentResolver resolver = new ContentResolver();
    public int grants = 2;
    public ContentResolver getContentResolver() { return resolver; }
    public String getPackageName() { return "dev.test"; }
    public int checkUriPermission(Uri uri, int pid, int uid, int mode) {
        if (!uri.toString().equals(resolver.uri) || pid != 12 || uid != 34 || mode != 1)
            throw new AssertionError("wrong grant check");
        return grants-- > 0 ? 0 : -1;
    }
}
