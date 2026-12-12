package dev.k770.nativeui.sounds;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** Worker-thread only. Publish the exact asset once per destination and verify Android's default. */
final class AndroidTones {
    private AndroidTones() {}

    static synchronized void apply(Context context, SoundCatalog menu, String file) throws IOException {
        if (menu == SoundCatalog.KEYS || SoundCatalog.mime(file) == null)
            throw new IllegalArgumentException("Invalid tone");
        if (!Settings.System.canWrite(context)) throw new IOException("Allow Modify system settings first.");
        boolean ring = menu == SoundCatalog.RING;
        int type = ring ? RingtoneManager.TYPE_RINGTONE : RingtoneManager.TYPE_NOTIFICATION;
        SharedPreferences saved = context.getSharedPreferences("sony-tone-uris", Context.MODE_PRIVATE);
        // The firmware gives the same bytes different roles, e.g. notification and request.
        byte[] expected;
        try (InputStream source = context.getAssets().open(SoundCatalog.DIRECTORY + file)) {
            expected = digest(source);
        }
        String key = menu.name() + "/" + Base64.encodeToString(expected, Base64.NO_WRAP);
        String previous = saved.getString(key, null);
        Uri uri = previous == null ? null : Uri.parse(previous);
        if (uri == null || !matches(context, uri, expected)) {
            uri = publish(context, ring, file, expected);
            saved.edit().putString(key, uri.toString()).apply();
        }
        RingtoneManager.setActualDefaultRingtoneUri(context, type, uri);
        if (!uri.equals(RingtoneManager.getActualDefaultRingtoneUri(context, type)))
            throw new IOException("Android did not retain the selected default.");
    }

    private static boolean matches(Context context, Uri uri, byte[] expected) {
        try (InputStream stored = context.getContentResolver().openInputStream(uri)) {
            return stored != null && Arrays.equals(digest(stored), expected);
        } catch (IOException | SecurityException missing) {
            return false;
        }
    }

    private static byte[] digest(InputStream input) throws IOException {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) hash.update(buffer, 0, count);
            return hash.digest();
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    @SuppressWarnings("deprecation") // Android 8 and 9 require a path in their media database.
    private static Uri publish(Context context, boolean ring, String file, byte[] expected) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String directory = ring ? Environment.DIRECTORY_RINGTONES : Environment.DIRECTORY_NOTIFICATIONS;
        ContentValues metadata = new ContentValues();
        metadata.put(MediaStore.Audio.Media.DISPLAY_NAME, "K770 " + file);
        metadata.put(MediaStore.Audio.Media.TITLE, "K770 " + SoundCatalog.label(file));
        metadata.put(MediaStore.Audio.Media.MIME_TYPE, SoundCatalog.mime(file));
        metadata.put(MediaStore.Audio.Media.IS_RINGTONE, ring);
        metadata.put(MediaStore.Audio.Media.IS_NOTIFICATION, !ring);
        metadata.put(MediaStore.Audio.Media.IS_MUSIC, false);
        File legacy = null;
        if (Build.VERSION.SDK_INT >= 29) {
            metadata.put(MediaStore.Audio.Media.RELATIVE_PATH, directory + "/K770/");
            metadata.put(MediaStore.Audio.Media.IS_PENDING, 1);
        } else {
            File folder = new File(Environment.getExternalStoragePublicDirectory(directory), "K770");
            if (!folder.mkdirs() && !folder.isDirectory()) throw new IOException("Storage unavailable.");
            legacy = File.createTempFile("K770-", file.substring(file.lastIndexOf('.')), folder);
            metadata.put(MediaStore.Audio.Media.DATA, legacy.getAbsolutePath());
        }
        Uri uri = null;
        boolean published = false;
        try {
            uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, metadata);
            if (uri == null) throw new IOException("Android could not create the tone.");
            try (InputStream in = context.getAssets().open(SoundCatalog.DIRECTORY + file);
                 OutputStream out = resolver.openOutputStream(uri, "w")) {
                if (out == null) throw new IOException("Could not write tone.");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            }
            if (!matches(context, uri, expected)) throw new IOException("Tone verification failed.");
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.Audio.Media.IS_PENDING, 0);
                if (resolver.update(uri, ready, null, null) != 1) throw new IOException("Could not publish tone.");
            }
            published = true;
            return uri;
        } finally {
            if (!published) {
                if (uri != null) {
                    try { resolver.delete(uri, null, null); }
                    catch (RuntimeException ignored) { /* Best effort for this insertion only. */ }
                }
                if (legacy != null) legacy.delete();
            }
        }
    }
}
