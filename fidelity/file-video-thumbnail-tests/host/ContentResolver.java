package android.content;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.util.Size;
import java.io.IOException;

public class ContentResolver {
    public Bitmap preview;
    public boolean legacy, cancel, unsupported, denied;
    public int requests, opens;
    public CancellationSignal expected;
    public String address;
    public ParcelFileDescriptor source = new ParcelFileDescriptor();

    public Bitmap loadThumbnail(Uri uri, Size size, CancellationSignal signal) throws IOException {
        Bitmap result = thumbnail(uri, size.width, size.height, signal, false);
        if (unsupported) throw new IOException("No provider thumbnail");
        if (denied) throw new SecurityException();
        return result;
    }
    public Bitmap thumbnail(Uri uri, int width, int height, CancellationSignal signal, boolean old) {
        if (!uri.toString().equals(address) || width != 144 || height != 144 || signal != expected)
            throw new AssertionError("Thumbnail request");
        legacy = old;
        requests++;
        if (cancel) signal.cancel();
        return preview;
    }
    public ParcelFileDescriptor openFileDescriptor(Uri uri, String mode, CancellationSignal signal) {
        if (!uri.toString().equals(address) || !"r".equals(mode) || signal != expected)
            throw new AssertionError("Descriptor request");
        opens++;
        return source;
    }
}
