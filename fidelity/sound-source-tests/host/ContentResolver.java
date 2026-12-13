package android.content;

import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;

public class ContentResolver {
    public String uri;
    public CancellationSignal signal;
    public long start = 10, length = 100;
    public int opens;
    public boolean denied, missing, cancel;
    public AssetFileDescriptor openAssetFileDescriptor(Uri target, String mode, CancellationSignal request) {
        if (!target.toString().equals(uri) || !"r".equals(mode) || signal != request)
            throw new AssertionError("wrong open request");
        opens++;
        if (denied) throw new SecurityException();
        if (cancel) signal.cancel();
        return missing ? null : new AssetFileDescriptor(new ParcelFileDescriptor(), start, length);
    }
}
