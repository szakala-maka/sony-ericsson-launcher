package dev.k770.nativeui.imaging;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Map;

public final class CameraMovieTest {
    private static File cache;
    private static int signals;

    public static void main(String[] args) throws IOException {
        cache = Files.createDirectory(new File(args[0], "cache").toPath()).toFile();
        File other = File.createTempFile("camera-", ".mp4", cache);
        privateClip();
        for (int api : new int[]{26, 28, 29, 30, 31, 35}) store(api, "");
        for (String failure : new String[]{"insert", "open", "denied", "close", "update"}) store(35, failure);
        store(26, "close");
        for (String failure : new String[]{"prepare", "start", "discard", "cancel", "stop", "empty",
                "mime", "duration", "metadata", "decode", "error", "publisher"}) abort(failure);
        check(other.isFile() && cache.list().length == 1, "Only owned cache files removed");
        System.out.println("PASS CameraMovie synthetic lifecycle, audio opt-in, limits, validation and storage");
    }

    private static Context setup(int api) {
        Build.VERSION.SDK_INT = api;
        signals = 0;
        MediaRecorder.fail = "";
        MediaMetadataRetriever.frame = new Bitmap();
        MediaMetadataRetriever.mime = "video/mp4";
        MediaMetadataRetriever.duration = "1400";
        return new Context(cache);
    }

    private static void privateClip() throws IOException {
        Context context = setup(35);
        Uri result = new Uri();
        CameraMovie clip = new CameraMovie(context, file -> {
            check(file.equals(MediaRecorder.last.file) && file.getParentFile().equals(cache), "Private file");
            check(Arrays.equals(Files.readAllBytes(file.toPath()), MediaRecorder.PAYLOAD), "Complete clip");
            check(MediaMetadataRetriever.frame.recycled, "Validate before callback");
            return result;
        });
        check(context.resolver.inserted == null && cache.list().length == 1, "Lazy creation");
        check(clip.prepare(1280, 720, 270, true, () -> signals++) == MediaRecorder.last.surface, "Surface");
        MediaRecorder recorder = MediaRecorder.last;
        check(recorder.width == 1280 && recorder.height == 720 && recorder.rotation == 270, "720p orientation");
        check(recorder.audioCalls == 4 && recorder.bitrate == 5_000_000 && !recorder.started, "Audio opt-in");
        clip.start();
        recorder.info.onInfo(recorder, 802, 0); // Approaching the limit.
        check(signals == 0, "Early warning");
        recorder.info.onInfo(recorder, 801, 0);
        check(signals == 1, "File size limit");
        recorder.info.onInfo(recorder, 800, 0);
        check(signals == 1, "Coalesced limits");
        MediaRecorder.fail = "stop"; // Native recorder has already stopped.
        check(clip.finish() == result && context.resolver.inserted == null, "Private publisher only");
        cleaned(clip);
    }

    private static void store(int api, String failure) throws IOException {
        Context context = setup(api);
        ContentResolver store = context.resolver;
        store.fail = failure;
        CameraMovie clip = new CameraMovie(context);
        clip.prepare(640, 480, 90, false, () -> signals++);
        MediaRecorder recorder = MediaRecorder.last;
        check(recorder.context == (api >= 31 ? context : null), "SDK-specific constructor");
        check(recorder.audioCalls == 0 && recorder.fps == 30 && recorder.bitrate == 2_000_000, "Silent VGA");
        check(recorder.duration == 300000 && recorder.maxBytes == 192L * 1024 * 1024, "Recording bounds");
        clip.start();
        check(store.inserted == null, "No insert while recording");
        if (api == 29) {
            recorder.info.onInfo(recorder, 800, 0);
            check(signals == 1, "Duration limit");
        }
        if (failure.isEmpty()) {
            check(clip.finish() == store.row && store.closed && !store.deleted, "Saved row");
            check(Arrays.equals(store.bytes.toByteArray(), MediaRecorder.PAYLOAD), "Complete copy");
            Map<String, Object> values = store.inserted.values;
            check("video/mp4".equals(values.get("mime_type")) && values.get("_display_name").toString().endsWith(".mp4"), "MP4");
            if (api >= 29) {
                check("Movies/Sony Ericsson".equals(values.get("relative_path")) && Integer.valueOf(1).equals(values.get("is_pending")), "Pending row");
                check(Integer.valueOf(0).equals(store.updated.values.get("is_pending")), "Commit row");
            } else {
                check(!values.containsKey("relative_path") && !values.containsKey("is_pending") && store.updated == null, "Legacy insert");
            }
        } else {
            expectIo(clip::finish);
            check(store.deleted == !failure.equals("insert"), "Rollback " + failure);
        }
        cleaned(clip);
    }

    private static void abort(String failure) throws IOException {
        Context context = setup(35);
        CameraMovie clip = new CameraMovie(context, file -> {
            check("publisher".equals(failure), "Published on " + failure);
            throw new IOException("Publisher failed");
        });
        MediaRecorder.fail = failure;
        if ("prepare".equals(failure)) {
            expectIo(() -> clip.prepare(640, 480, 0, false, () -> signals++));
        } else {
            clip.prepare(640, 480, 0, false, () -> signals++);
            if ("start".equals(failure)) {
                try { clip.start(); throw new AssertionError("Expected failed start"); }
                catch (IllegalStateException expected) {}
            } else if ("cancel".equals(failure)) {
                clip.discard();
            } else {
                clip.start();
                switch (failure) {
                    case "mime": MediaMetadataRetriever.mime = "audio/mp4"; break;
                    case "duration": MediaMetadataRetriever.duration = "0"; break;
                    case "metadata": MediaMetadataRetriever.duration = null; break;
                    case "decode": MediaMetadataRetriever.frame = null; break;
                    case "error":
                        MediaRecorder recorder = MediaRecorder.last;
                        recorder.error.onError(recorder, 1, 0);
                        recorder.error.onError(recorder, 1, 0);
                        recorder.info.onInfo(recorder, 801, 0);
                        check(signals == 1, "Error signalled once");
                        break;
                }
                if ("discard".equals(failure)) clip.discard();
                else expectIo(clip::finish);
            }
        }
        cleaned(clip);
    }

    private static void cleaned(CameraMovie clip) throws IOException {
        MediaRecorder recorder = MediaRecorder.last;
        check(!recorder.file.exists() && recorder.released, "Recorder and temporary file cleanup");
        check(!recorder.prepared || recorder.surface.released, "Surface cleanup");
        check(MediaMetadataRetriever.active == 0, "Retriever cleanup");
        int before = signals;
        recorder.error.onError(recorder, 1, 0);
        check(signals == before, "Late callback");
        clip.discard();
        expectIo(clip::finish);
    }

    private interface Action { void run() throws IOException; }
    private static void expectIo(Action action) {
        try { action.run(); throw new AssertionError("Expected IOException"); }
        catch (IOException expected) {}
    }
    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }
}
