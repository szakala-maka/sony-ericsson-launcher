package dev.k770.nativeui.imaging;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.view.Surface;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One recording, including recorder callbacks, on the camera worker's Looper. */
final class CameraMovie {
    private static final int MAX_DURATION_MS = 5 * 60 * 1000;
    private static final long MAX_BYTES = 192L * 1024 * 1024;
    private static final String MIME = "video/mp4";

    /** The validated private file is available only for the duration of this call. */
    interface Publisher {
        Uri publish(File movie) throws IOException;
    }

    private final Context context;
    private final Publisher publisher;
    private MediaRecorder recorder;
    private Surface surface;
    private File movie;
    private boolean started, closed, limitReached, recorderError;

    CameraMovie(Context context) {
        this(context, movie -> publish(context.getContentResolver(), movie));
    }

    CameraMovie(Context context, Publisher publisher) {
        this.context = context;
        this.publisher = publisher;
    }

    @SuppressWarnings("deprecation") // The Context constructor was added in API 31.
    Surface prepare(int width, int height, int rotation, boolean audio, Runnable limit) throws IOException {
        if (closed || recorder != null) throw new IllegalStateException("Recording already prepared");
        try {
            File cache = context.getCacheDir();
            if (cache == null) throw new IOException("Camera cache unavailable");
            movie = File.createTempFile("camera-", ".mp4", cache);
            recorder = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(context) : new MediaRecorder();
            if (audio) recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoSize(width, height);
            recorder.setVideoFrameRate(30);
            recorder.setVideoEncodingBitRate((long) width * height <= 640 * 480 ? 2_000_000 : 5_000_000);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            if (audio) {
                recorder.setAudioEncodingBitRate(96_000);
                recorder.setAudioSamplingRate(44_100);
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            }
            recorder.setOrientationHint(rotation);
            recorder.setMaxDuration(MAX_DURATION_MS);
            recorder.setMaxFileSize(MAX_BYTES);
            recorder.setOutputFile(movie.getAbsolutePath());
            recorder.setOnInfoListener((source, what, extra) -> {
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED
                        || what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED) {
                    signal(false, limit);
                }
            });
            recorder.setOnErrorListener((source, what, extra) -> signal(true, limit));
            recorder.prepare();
            surface = recorder.getSurface();
            if (surface == null || !surface.isValid()) throw new IOException("Recorder surface unavailable");
            return surface;
        } catch (IOException | RuntimeException failure) {
            discard();
            throw failure;
        }
    }

    private void signal(boolean error, Runnable limit) {
        if (closed) return;
        boolean first = !limitReached && !recorderError;
        if (error) recorderError = true;
        else limitReached = true;
        if (first) limit.run();
    }

    void start() {
        if (closed || started || recorder == null) throw new IllegalStateException("Recorder not prepared");
        try {
            if (recorderError) throw new IllegalStateException("Recorder failed during preparation");
            recorder.start();
            started = true;
        } catch (RuntimeException failure) {
            discard();
            throw failure;
        }
    }

    Uri finish() throws IOException {
        try {
            if (closed || !started || recorderError) throw new IOException("Recording failed");
            closed = true;
            try {
                recorder.stop();
            } catch (RuntimeException failure) {
                // A duration or size limit can stop the recorder before the client calls stop().
                if (!limitReached) throw new IOException("Cannot stop recording", failure);
            }
            release();
            validate(movie);
            Uri result = publisher.publish(movie);
            if (result == null) throw new IOException("Cannot publish recording");
            return result;
        } catch (RuntimeException failure) {
            throw new IOException("Cannot save recording", failure);
        } finally {
            discard();
        }
    }

    void discard() {
        closed = true;
        release();
        // The session may call discard again after finish. Keep a failed deletion retryable.
        if (movie != null && (movie.delete() || !movie.exists())) movie = null;
    }

    private void release() {
        if (recorder != null) {
            try { recorder.release(); } catch (RuntimeException ignored) {}
            recorder = null;
        }
        if (surface != null) {
            surface.release();
            surface = null;
        }
    }

    private static void validate(File file) throws IOException {
        if (file.length() == 0) throw new IOException("Empty recording");
        MediaMetadataRetriever reader = new MediaMetadataRetriever();
        try {
            reader.setDataSource(file.getAbsolutePath());
            if (!MIME.equals(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
                    || Long.parseLong(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)) <= 0) {
                throw new IOException("Invalid MP4 recording");
            }
            Bitmap frame = reader.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) throw new IOException("Cannot decode recording");
            frame.recycle();
        } finally {
            reader.release();
        }
    }

    private static Uri publish(ContentResolver resolver, File file) throws IOException {
        ContentValues values = new ContentValues();
        String time = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(new Date());
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, "MOV_" + time + ".mp4");
        values.put(MediaStore.MediaColumns.MIME_TYPE, MIME);
        if (Build.VERSION.SDK_INT >= 29) {
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/Sony Ericsson");
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        }
        Uri row = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (row == null) throw new IOException("Cannot create movie");
        boolean published = false;
        try {
            long length = file.length();
            try (OutputStream out = resolver.openOutputStream(row, "w")) {
                if (out == null || Files.copy(file.toPath(), out) != length) {
                    throw new IOException("Cannot copy recording");
                }
            }
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                if (resolver.update(row, ready, null, null) != 1) throw new IOException("Cannot publish movie");
            }
            published = true;
            return row;
        } finally {
            if (!published) {
                try { resolver.delete(row, null, null); } catch (RuntimeException ignored) {}
            }
        }
    }
}
