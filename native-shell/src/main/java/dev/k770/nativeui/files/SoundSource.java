package dev.k770.nativeui.files;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructStat;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.io.BufferedReader;
import java.io.FileDescriptor;
import java.io.FileReader;
import java.io.IOException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Worker only. The caller closes the bounded asset after MediaPlayer.setDataSource. */
final class SoundSource {
    private SoundSource() {}

    private static final Pattern AUDIO = Pattern.compile(
            "audio/(?:x-)?(?:mpeg|mpeg3|mp2|mp3|mp4|mp4a-latm|m4a|aac|aacp|adts|amr|amr-wb|3gpp2?"
            + "|ogg|vorbis|opus|flac|wav|wave|pn-wav|vnd\\.wave|midi|mid|sp-midi|mobile-xmf"
            + "|imelody|mxmf|matroska|webm|ms-wma|aiff|basic|ac3|eac3)|application/(?:ogg|x-midi|x-flac)");
    private static final Pattern EXTENSION = Pattern.compile(
            "mp3|mp2|aac|adts|m4a|m4b|amr|awb|ogg|oga|opus|flac|wav|wave|mid|midi|xmf|mxmf|imy|rtttl|rtx|ota|mka|wma|aif|aiff");

    static boolean supports(Info item) {
        if (item == null || !item.regular || item.directory || item.size == 0 || item.size < -1
                || item.name == null || item.mime == null || PictureBrowser.isPicture(item)
                || PictureBrowser.isVideo(item)) return false;
        String mime = item.mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (AUDIO.matcher(mime).matches()) return true;
        if (!(mime.isEmpty() || mime.equals("*/*") || mime.equals("application/octet-stream")
                || mime.equals("binary/octet-stream") || mime.equals("application/unknown"))) return false;
        int dot = item.name.lastIndexOf('.');
        return dot >= 0 && EXTENSION.matcher(item.name.substring(dot + 1).toLowerCase(Locale.ROOT)).matches();
    }

    static AssetFileDescriptor open(Context context, Info item, CancellationSignal cancellation)
            throws IOException {
        if (cancellation == null) cancellation = new CancellationSignal();
        cancellation.throwIfCanceled();
        if (!supports(item) || item.uri == null || item.identity == null)
            throw new IOException("Select a regular audio file.");

        ParcelFileDescriptor copy = null;
        try {
            long start = 0, length;
            try (AndroidFiles files = new AndroidFiles(context, cancellation)) {
                if (AndroidFiles.direct(item.uri)) {
                    verify(files, item, cancellation);
                    StructStat expected = Os.lstat(item.uri);
                    if (!OsConstants.S_ISREG(expected.st_mode)) throw new IOException("Not a regular file.");
                    FileDescriptor fd = Os.open(item.uri, OsConstants.O_RDONLY | OsConstants.O_NOFOLLOW
                            | OsConstants.O_NONBLOCK, 0);
                    try {
                        StructStat actual = Os.fstat(fd);
                        if (actual.st_dev != expected.st_dev || actual.st_ino != expected.st_ino)
                            throw new IOException("Sound changed.");
                        length = checkRange(item, fd, actual, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
                        verify(files, item, cancellation);
                        copy = ParcelFileDescriptor.dup(fd);
                    } finally {
                        Os.close(fd);
                    }
                } else {
                    Uri uri = Uri.parse(item.uri);
                    String authority = uri.getAuthority();
                    if (!"content".equals(uri.getScheme()) || authority == null || authority.isEmpty()
                            || authority.indexOf('@') >= 0 || authority.equals(context.getPackageName())
                            || authority.equals(context.getPackageName() + ".files.share")
                            || authority.equals(context.getPackageName() + ".vcards")
                            || authority.equals(context.getPackageName() + ".mms.transfer")
                            || authority.equals(context.getPackageName() + ".shizuku")
                            || !item.identity.equals(SafFiles.identity(uri)))
                        throw new IOException("Invalid sound document.");
                    requireRead(context, uri);
                    verify(files, item, cancellation);
                    try (AssetFileDescriptor asset = context.getContentResolver()
                            .openAssetFileDescriptor(uri, "r", cancellation)) {
                        cancellation.throwIfCanceled();
                        if (asset == null) throw new IOException("Missing sound descriptor.");
                        ParcelFileDescriptor source = asset.getParcelFileDescriptor();
                        FileDescriptor fd = source.getFileDescriptor();
                        if ((flags(source) & OsConstants.O_ACCMODE) != OsConstants.O_RDONLY)
                            throw new IOException("Expected a read-only sound.");
                        start = asset.getStartOffset();
                        length = checkRange(item, fd, Os.fstat(fd), start, asset.getDeclaredLength());
                        verify(files, item, cancellation);
                        requireRead(context, uri);
                        source.checkError();
                        copy = ParcelFileDescriptor.dup(fd);
                    }
                }
            }
            cancellation.throwIfCanceled();
            AssetFileDescriptor result = new AssetFileDescriptor(copy, start, length);
            copy = null;
            return result;
        } catch (Exception failure) {
            cancellation.throwIfCanceled();
            if (failure instanceof IOException) throw (IOException) failure;
            throw new IOException("Cannot open sound.", failure);
        } finally {
            // A close failure or cancellation after dup must not leak the caller's copy.
            if (copy != null) copy.close();
        }
    }

    private static void verify(AndroidFiles files, Info item, CancellationSignal signal) throws Exception {
        signal.throwIfCanceled();
        Info current = files.info(item.uri);
        signal.throwIfCanceled();
        if (current.directory || !item.sameVersion(current)) throw new IOException("Sound changed.");
    }

    private static void requireRead(Context context, Uri uri) throws IOException {
        if (context.checkUriPermission(uri, Process.myPid(), Process.myUid(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED)
            throw new IOException("Folder access revoked.");
    }

    private static int flags(ParcelFileDescriptor source) throws Exception {
        if (Build.VERSION.SDK_INT >= 30)
            return Os.fcntlInt(source.getFileDescriptor(), OsConstants.F_GETFL, 0);
        // API 26-29 have no public fcntl. Linux reports the open flags in octal.
        try (BufferedReader input = new BufferedReader(new FileReader("/proc/self/fdinfo/" + source.getFd()))) {
            String line;
            while ((line = input.readLine()) != null)
                if (line.startsWith("flags:")) return Integer.parseInt(line.substring(6).trim(), 8);
        }
        throw new IOException("Unknown descriptor access.");
    }

    private static long checkRange(Info item, FileDescriptor fd, StructStat stat, long start, long length)
            throws Exception {
        if (!OsConstants.S_ISREG(stat.st_mode) || start < 0 || start >= stat.st_size)
            throw new IOException("Missing regular sound data.");
        long available = stat.st_size - start;
        if (length == AssetFileDescriptor.UNKNOWN_LENGTH) length = available;
        if (length <= 0 || length > available || (item.size >= 0 && length != item.size))
            throw new IOException("Invalid sound length.");
        Os.lseek(fd, 0, OsConstants.SEEK_CUR); // Check seekability without moving a provider's cursor.
        return length;
    }
}
