package dev.k770.nativeui.files;

import android.content.ContentResolver;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.StructStat;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.io.FileDescriptor;
import java.io.IOException;
import java.util.concurrent.CancellationException;

public final class SoundSourceTest {
    private static Info row(String uri, String identity, String name, String mime, long size) {
        return new Info(uri, identity, name, mime, size, 45, false, true, false, false, false);
    }
    private static Info doc(String authority, long size) {
        return row("content://" + authority + "/tree/root/document/song", authority + "\nsong",
                "song.mp3", "audio/mpeg", size);
    }
    private static final Info DOC = doc("provider", 100);
    private static final Info LOCAL = row("/mounted/song.mp3", "local:key", "song.mp3", "audio/mpeg", 100);
    private static Context context;
    private static ContentResolver resolver;
    private static CancellationSignal signal;
    private static Info item;
    private static int cases;

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError("case " + cases + " " + label);
    }

    private static void types() {
        for (String extension : "MP3 aac M4A AMR awb Ogg Opus Flac WAV MID midi".split(" "))
            check(SoundSource.supports(row("u", "i", "sound." + extension, "application/octet-stream", -1)), extension);
        for (String mime : new String[]{"Audio/MPEG; bitrate=128", "audio/mp4", "audio/x-wav",
                "audio/amr-wb", "audio/opus", "audio/sp-midi", "application/ogg"})
            check(SoundSource.supports(row("u", "i", "sound.bin", mime, 1)), mime);
        for (String mime : new String[]{"audio/*", "audio/unknown", "audio/x-mpegurl", "image/jpeg",
                "video/mp4", "text/plain", "application/pdf"})
            check(!SoundSource.supports(row("u", "i", "sound.mp3", mime, 1)), mime);
        for (String name : new String[]{"song.mp4", "cover.jpg", "clip.3gp", "clip.webm", "cover.webp"})
            check(!SoundSource.supports(row("u", "i", name, "audio/mpeg", 1)), name);
        for (String name : new String[]{"mp3", "song.mp3.txt", "song.m3u", "song.bin"})
            check(!SoundSource.supports(row("u", "i", name, "application/octet-stream", 1)), name);
        check(!SoundSource.supports(null) && !SoundSource.supports(doc("provider", 0)), "empty");
        check(!SoundSource.supports(new Info("u", "i", "f.mp3", "audio/mpeg", 1, 0,
                false, false, true, false, false)), "partial / virtual");
        check(!SoundSource.supports(new Info("u", "i", "f.mp3", "audio/mpeg", 1, 0,
                true, true, true, false, false)), "directory");
    }

    private static void reset(Info selection) {
        cases++;
        item = selection;
        context = new Context();
        resolver = context.resolver;
        signal = resolver.signal = new CancellationSignal();
        resolver.uri = item.uri;
        AndroidFiles.before = AndroidFiles.after = item;
        AndroidFiles.queries = Os.opens = Os.closes = Os.flags = 0;
        Os.actual = new StructStat();
        Os.expected = new StructStat();
        if (!AndroidFiles.direct(item.uri)) Os.actual.st_size = 240;
        Os.unseekable = Os.failClose = AndroidFiles.failClose = false;
        ParcelFileDescriptor.cancelOnDup = null;
        ParcelFileDescriptor.error = ParcelFileDescriptor.failDup = ParcelFileDescriptor.failProviderClose = false;
    }

    private static void clean() {
        check(Os.opens == Os.closes && ParcelFileDescriptor.live == 0, "descriptor leak");
    }

    private static void success(long start, long length) throws IOException {
        try (AssetFileDescriptor result = SoundSource.open(context, item, signal)) {
            check(result.getFileDescriptor() == FileDescriptor.out && ParcelFileDescriptor.live == 1, "ownership");
            check(result.getStartOffset() == start && result.getDeclaredLength() == length, "slice");
            check(AndroidFiles.queries == 2, "version checks");
            check(Os.opens == Os.closes && Os.opens + resolver.opens == 1, "source opens");
            check(context.grants == (AndroidFiles.direct(item.uri) ? 2 : 0), "grant checks");
        }
        clean();
    }

    private static void fails() {
        try (AssetFileDescriptor result = SoundSource.open(context, item, signal)) {
            throw new AssertionError("accepted case " + cases + " " + result);
        } catch (IOException expected) {
            clean();
        }
    }

    private static void cancelled() throws IOException {
        try (AssetFileDescriptor result = SoundSource.open(context, item, signal)) {
            throw new AssertionError("ignored cancellation " + result);
        } catch (CancellationException expected) {
            clean();
        }
    }

    public static void main(String[] args) throws IOException {
        types();
        reset(DOC); success(10, 100);
        reset(doc("provider", -1)); resolver.start = 0; resolver.length = -1; success(0, 240);
        reset(LOCAL); success(0, 100);
        reset(doc("dev.test.files.share", 100)); fails();
        check(AndroidFiles.queries == 0, "self provider queried");
        reset(doc("10@dev.test.files.share", 100)); fails();
        reset(row("file:///song.mp3", DOC.identity, DOC.name, DOC.mime, 100)); fails();
        reset(row(DOC.uri, "provider\nwrong", DOC.name, DOC.mime, 100)); fails();
        check(AndroidFiles.queries == 0, "wrong document queried");
        reset(DOC); context.grants = 0; fails();
        check(resolver.opens == 0, "revoked grant used");
        reset(DOC); context.grants = 1; fails();
        reset(DOC); resolver.denied = true; fails();
        reset(DOC); resolver.missing = true; fails();
        reset(DOC); resolver.cancel = true; cancelled();
        reset(DOC); Os.flags = 1; fails();
        reset(DOC); Os.flags = 2; fails();
        reset(DOC); Build.VERSION.SDK_INT = 26; fails();
        Build.VERSION.SDK_INT = 35;
        reset(DOC);
        AndroidFiles.after = new Info(DOC.uri, DOC.identity, DOC.name, DOC.mime, DOC.size, DOC.modified,
                false, false, false, false, false);
        fails();
        reset(DOC); resolver.start = -1; fails();
        reset(DOC); resolver.start = Long.MAX_VALUE; fails();
        reset(DOC); resolver.start = 141; fails();
        reset(DOC); resolver.length = 99; fails();
        reset(doc("provider", -1)); resolver.length = 0; fails();
        reset(doc("provider", -1)); resolver.length = Long.MAX_VALUE; fails();
        reset(doc("provider", -1)); Os.actual.st_size = 0; fails();
        reset(DOC); ParcelFileDescriptor.error = true; fails();
        reset(DOC); ParcelFileDescriptor.failProviderClose = true; fails();
        reset(LOCAL); Os.expected.st_mode = 0; fails();
        check(Os.opens == 0, "non-regular path opened");
        reset(LOCAL); Os.actual.st_ino++; fails();
        reset(LOCAL); Os.actual.st_dev++; fails();
        reset(LOCAL); Os.actual.st_size++; fails();
        reset(LOCAL); Os.failClose = true; fails();

        for (Info selected : new Info[]{LOCAL, DOC}) {
            Info changed = row(selected.uri, "new", selected.name, selected.mime, selected.size);
            reset(selected); AndroidFiles.before = changed; fails();
            check(Os.opens + resolver.opens == 0, "changed item opened");
            reset(selected); AndroidFiles.after = changed; fails();
            reset(selected);
            AndroidFiles.after = new Info(selected.uri, selected.identity, selected.name, selected.mime,
                    selected.size, selected.modified + 1, false, true, false, false, false);
            fails();
            reset(selected); Os.actual.st_mode = 0; fails();
            reset(selected); Os.unseekable = true; fails();
            reset(selected); signal.cancel(); cancelled();
            check(AndroidFiles.queries == 0, "cancelled selection queried");
            reset(selected); ParcelFileDescriptor.cancelOnDup = signal; cancelled();
            reset(selected); ParcelFileDescriptor.failDup = true; fails();
            reset(selected); AndroidFiles.failClose = true; fails();
        }
        System.out.println("PASS sound type policy and " + cases + " descriptor cases");
    }
}
