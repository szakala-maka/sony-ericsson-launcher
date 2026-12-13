package android.media;

import android.graphics.Bitmap;
import android.os.CancellationSignal;
import java.io.FileDescriptor;
import java.io.IOException;

public final class MediaMetadataRetriever {
    public static String width, height;
    public static int opened, released, scaled, full, side;
    public static boolean failRelease;
    public static Bitmap result;
    public static CancellationSignal cancel;

    public void setDataSource(FileDescriptor fd) {
        if (fd != FileDescriptor.in) throw new AssertionError("Unexpected source");
        opened++;
    }
    public String extractMetadata(int key) {
        if (key == 18) return width;
        if (key == 19) return height;
        throw new AssertionError("Unexpected metadata key");
    }
    public Bitmap getScaledFrameAtTime(long time, int option, int w, int h) {
        if (w != h || option != 2) throw new AssertionError("Expected a sync frame in a square bounding box");
        scaled++;
        side = w;
        if (cancel != null) cancel.cancel();
        return result;
    }
    public Bitmap getFrameAtTime(long time, int option) {
        full++;
        return result;
    }
    public void release() throws IOException {
        released++;
        if (failRelease) throw new IOException("Release error");
    }
}
