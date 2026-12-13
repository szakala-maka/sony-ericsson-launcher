package dev.k770.nativeui.files;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import android.util.Size;
import java.io.FileDescriptor;
import java.io.IOException;

/** Worker only. FilesSession checks access, type and version before requesting a cell. */
final class VideoThumbnail {
    private VideoThumbnail() {}

    static Bitmap read(Context context, FilesTransfer.Info entry, int limit, CancellationSignal signal)
            throws IOException {
        signal.throwIfCanceled();
        if (!entry.regular || entry.directory || entry.uri == null || entry.identity == null || limit <= 0)
            throw new IOException("Invalid video thumbnail request.");

        Bitmap image = null;
        try {
            Uri document = null;
            if (AndroidFiles.direct(entry.uri)) {
                if (!entry.identity.startsWith("local:")) throw new IOException("Invalid mounted video.");
            } else {
                document = Uri.parse(entry.uri);
                if (!"content".equals(document.getScheme()) || document.getAuthority() == null
                        || document.getAuthority().isEmpty()
                        || !entry.identity.equals(SafFiles.identity(document)))
                    throw new IOException("Invalid video document.");
                image = providerThumbnail(context.getContentResolver(), document, limit, signal);
            }

            // ThumbnailUtils takes a path and would reopen it outside the checked descriptor.
            if (image == null) {
                signal.throwIfCanceled();
                try (ParcelFileDescriptor source = document == null ? mounted(context, entry, signal)
                        : context.getContentResolver().openFileDescriptor(document, "r", signal)) {
                    if (source == null) throw new IOException("Video unavailable.");
                    FileDescriptor fd = source.getFileDescriptor();
                    StructStat stat = Os.fstat(fd);
                    if (!OsConstants.S_ISREG(stat.st_mode) || stat.st_size <= 0
                            || (entry.size >= 0 && stat.st_size != entry.size))
                        throw new IOException("Video changed or is not a regular file.");
                    signal.throwIfCanceled();
                    MediaMetadataRetriever video = new MediaMetadataRetriever();
                    try {
                        video.setDataSource(fd);
                        signal.throwIfCanceled();
                        image = frame(video, limit, signal);
                    } finally {
                        video.release(); // close() is unavailable on API 26.
                    }
                    source.checkError();
                }
            }

            signal.throwIfCanceled();
            if (image == null) throw new IOException("No video frame.");
            // Both the provider and Android's retriever return display-oriented pixels.
            int width = image.getWidth(), height = image.getHeight(), side = Math.max(width, height);
            if (side > limit) {
                double scale = (double) limit / side;
                Bitmap small = Bitmap.createScaledBitmap(image, Math.max(1, (int) Math.round(width * scale)),
                        Math.max(1, (int) Math.round(height * scale)), true);
                if (small != image) image.recycle();
                image = small;
            }
            signal.throwIfCanceled();
            Bitmap result = image;
            image = null;
            return result;
        } catch (ErrnoException | IllegalArgumentException e) {
            throw new IOException("Cannot read video.", e);
        } finally {
            if (image != null) image.recycle();
        }
    }

    private static Bitmap providerThumbnail(ContentResolver resolver, Uri document, int limit,
            CancellationSignal signal) {
        try {
            if (Build.VERSION.SDK_INT >= 29)
                return resolver.loadThumbnail(document, new Size(limit, limit), signal);
            return DocumentsContract.getDocumentThumbnail(resolver, document, new Point(limit, limit), signal);
        } catch (IOException | UnsupportedOperationException | IllegalArgumentException unavailable) {
            return null; // Optional provider feature. The caller checks cancellation before opening.
        }
    }

    private static ParcelFileDescriptor mounted(Context context, FilesTransfer.Info entry,
            CancellationSignal signal) throws IOException, ErrnoException {
        StructStat expected = Os.lstat(entry.uri);
        if (!OsConstants.S_ISREG(expected.st_mode)) throw new IOException("Not a regular video.");
        FileDescriptor fd = Os.open(entry.uri, OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW
                | OsConstants.O_NONBLOCK, 0);
        try (AndroidFiles store = new AndroidFiles(context, signal)) {
            StructStat actual = Os.fstat(fd);
            // Match FilesShareProvider. Recheck the mounted path after opening, including ancestors.
            if (!OsConstants.S_ISREG(actual.st_mode) || expected.st_dev != actual.st_dev
                    || expected.st_ino != actual.st_ino || !entry.sameVersion(store.info(entry.uri)))
                throw new IOException("Video changed.");
            return ParcelFileDescriptor.dup(fd);
        } catch (Exception e) {
            signal.throwIfCanceled();
            throw new IOException("Mounted video unavailable.", e);
        } finally {
            Os.close(fd);
        }
    }

    private static Bitmap frame(MediaMetadataRetriever video, int limit, CancellationSignal signal)
            throws IOException {
        int width = Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
        int height = Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
        // Even scaled extraction can require a full-size intermediate. API 26 only has full frames.
        boolean scaled = Build.VERSION.SDK_INT >= 27;
        if (width <= 0 || height <= 0 || Math.max(width, height) > (scaled ? 4096 : 2048)
                || (long) width * height > (scaled ? 4096L * 2304 : 1920L * 1080))
            throw new IOException("Video dimensions exceed the thumbnail budget.");
        signal.throwIfCanceled();
        int side = Math.min(limit, Math.max(width, height));
        if (scaled) return video.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, side, side);
        return video.getFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
    }
}
