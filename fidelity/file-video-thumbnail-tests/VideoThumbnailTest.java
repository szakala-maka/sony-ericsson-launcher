package dev.k770.nativeui.files;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.StructStat;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.io.IOException;
import java.util.concurrent.CancellationException;

import static android.media.MediaMetadataRetriever.*;

public final class VideoThumbnailTest {
    private static Info item(String uri, String identity, long bytes) {
        return new Info(uri, identity, "video.mp4", "video/mp4", bytes, 42,
                false, true, false, false, false);
    }
    private static final Info DOC = item("content://files/tree/root/document/clip", "files\nclip", 100);
    private static final Info LOCAL = item("/mounted/video.mp4", "local:key", 100);
    private static Context context;
    private static ContentResolver resolver;
    private static CancellationSignal signal;
    private static int cases;

    private static void reset(int api) {
        cases++;
        Build.VERSION.SDK_INT = api;
        context = new Context();
        resolver = context.resolver;
        signal = resolver.expected = new CancellationSignal();
        resolver.address = DOC.uri;
        width = "1920";
        height = "1080";
        opened = released = scaled = full = side = Os.opens = Os.closes = 0;
        failRelease = false;
        result = null;
        MediaMetadataRetriever.cancel = null;
        AndroidFiles.current = LOCAL;
        Os.expected = new StructStat();
        Os.actual = new StructStat();
        ParcelFileDescriptor.copy = null;
    }
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError("Case " + cases);
    }
    private static Bitmap read(Info item) throws IOException {
        try {
            return VideoThumbnail.read(context, item, 144, signal);
        } finally {
            check(opened == released && Os.opens == Os.closes);
            if (resolver.opens != 0 && resolver.source != null) check(resolver.source.closed);
            if (ParcelFileDescriptor.copy != null) check(ParcelFileDescriptor.copy.closed);
        }
    }
    private static void fails(Info item) {
        try {
            read(item);
            throw new AssertionError("Expected unreadable video");
        } catch (IOException expected) { /* leave the cell empty */ }
    }
    private static void cancelled() throws IOException {
        try {
            read(DOC);
            throw new AssertionError("Expected cancellation");
        } catch (CancellationException expected) { /* the worker should discard this page */ }
    }
    private static void provider() throws IOException {
        reset(35);
        resolver.preview = new Bitmap(1080, 1920);
        Bitmap portrait = read(DOC);
        check(portrait.width == 81 && portrait.height == 144 && !portrait.recycled);
        check(resolver.preview.recycled && !resolver.legacy && resolver.requests == 1 && resolver.opens == 0);

        reset(26);
        resolver.preview = new Bitmap(48, 36);
        check(read(DOC) == resolver.preview && resolver.legacy && resolver.opens == 0 && !resolver.preview.recycled);

        reset(35);
        resolver.unsupported = true;
        result = new Bitmap(81, 144); // retriever already applied the 90-degree rotation
        check(read(DOC) == result && !result.recycled && scaled == 1 && side == 144 && full == 0);
        check(resolver.requests == 1 && resolver.opens == 1);

        reset(35);
        resolver.denied = true;
        try {
            read(DOC);
            throw new AssertionError("Access denial must stop extraction");
        } catch (SecurityException expected) { check(resolver.opens == 0); }

        reset(35);
        resolver.source = null;
        fails(DOC);
        check(opened == 0);

        reset(35);
        resolver.source.error = true;
        result = new Bitmap(144, 81);
        fails(DOC);
        check(result.recycled);
    }
    private static void frames() throws IOException {
        reset(26);
        result = new Bitmap(1920, 1080);
        Bitmap landscape = read(LOCAL);
        check(landscape.width == 144 && landscape.height == 81 && result.recycled);
        check(full == 1 && scaled == 0 && Os.opens == 1 && resolver.requests == 0);

        reset(27);
        width = "3840";
        height = "2160";
        result = new Bitmap(1, 200);
        Bitmap narrow = read(LOCAL);
        check(scaled == 1 && full == 0 && side == 144 && narrow.width == 1 && narrow.height == 144);

        for (String invalid : new String[]{null, "no", "0", "-1", "1921", "3840", "2147483647"}) {
            reset(26);
            width = invalid;
            fails(LOCAL);
            check(full == 0 && scaled == 0 && released == 1);
        }
        reset(35);
        width = "7680";
        fails(LOCAL);
        check(full == 0 && scaled == 0);

        reset(35);
        fails(DOC);
        check(scaled == 1);

        reset(35);
        failRelease = true;
        result = new Bitmap(144, 81);
        fails(LOCAL);
        check(result.recycled);
    }
    private static void sources() {
        for (Info bad : new Info[]{item("https://files/document/clip", DOC.identity, 100),
                item("file:///mounted/video.mp4", LOCAL.identity, 100), item(DOC.uri, LOCAL.identity, 100),
                item(LOCAL.uri, DOC.identity, 100), item("content://files/not-a-document", DOC.identity, 100),
                new Info(DOC.uri, DOC.identity, DOC.name, DOC.mime, 100, 42, false, false, false, false, false)}) {
            reset(35);
            fails(bad);
            check(Os.opens == 0 && resolver.requests == 0 && resolver.opens == 0);
        }
        reset(35);
        Os.expected.st_mode = 0;
        fails(LOCAL);
        check(Os.opens == 0);

        reset(35);
        Os.actual.st_ino++;
        fails(LOCAL);
        check(opened == 0 && Os.closes == 1);

        reset(35);
        AndroidFiles.current = item(LOCAL.uri, "local:replaced", LOCAL.size);
        fails(LOCAL);
        check(opened == 0 && Os.closes == 1);

        reset(35);
        Os.actual.st_mode = 0; // pipe
        fails(DOC);
        check(opened == 0 && resolver.opens == 1);

        reset(35);
        Os.actual.st_size++;
        fails(DOC);
        check(opened == 0 && resolver.opens == 1);
    }
    private static void cancellation() throws IOException {
        reset(35);
        signal.cancel();
        cancelled();
        check(resolver.requests == 0 && resolver.opens == 0);

        reset(35);
        resolver.cancel = true;
        resolver.preview = new Bitmap(400, 300);
        cancelled();
        check(resolver.preview.recycled && resolver.opens == 0);

        reset(35);
        resolver.cancel = resolver.unsupported = true;
        cancelled();
        check(resolver.opens == 0);

        reset(35);
        MediaMetadataRetriever.cancel = signal;
        result = new Bitmap(144, 81);
        cancelled();
        check(result.recycled && released == 1);
    }
    public static void main(String[] args) throws IOException {
        provider();
        frames();
        sources();
        cancellation();
        System.out.println("PASS " + cases + " host video thumbnail scenarios with Android doubles");
    }
}
