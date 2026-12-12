package dev.k770.nativeui.idle;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.util.regex.Pattern;

/** Stock alarm artwork and private, LCD-sized copies of selected pictures. */
public final class AlarmPictures {
    private static final Pattern CUSTOM = Pattern.compile("alarm-[0-9]+[.]png");
    private final Context context;
    private IdlePictures pictures;
    private String cachedName;
    private Bitmap cachedImage;

    public AlarmPictures(Context context) {
        this.context = context;
    }

    public static String stock(int index) {
        return IdlePictures.STOCK[index];
    }

    public static boolean custom(String name) {
        return name != null && CUSTOM.matcher(name).matches();
    }

    public Bitmap image(String name, long elapsedMs) throws IOException {
        for (String stock : IdlePictures.STOCK) {
            if (!stock.equals(name)) continue;
            if (pictures == null) pictures = new IdlePictures(context);
            try {
                return pictures.picture(name, elapsedMs);
            } catch (FileNotFoundException missing) {
                return null;
            }
        }
        if (!custom(name)) return null;
        File file = new File(context.getFilesDir(), name);
        if (!Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) return null;
        if (!name.equals(cachedName)) {
            Bitmap image = BitmapFactory.decodeFile(file.getPath());
            if (image == null) return null;
            image.setDensity(Bitmap.DENSITY_NONE);
            cachedImage = image;
            cachedName = name;
        }
        return cachedImage;
    }

    public void release() {
        pictures = null;
        cachedName = null;
        cachedImage = null;
    }

    public static String importPhoto(Context context, Uri uri) throws IOException {
        if (uri == null || !"content".equals(uri.getScheme())
                || uri.getAuthority() == null || uri.getAuthority().isEmpty())
            throw new IOException("Expected a content URI");
        IdlePictures.Import staged = IdlePictures.read(context, uri);
        try {
            return save(context, out -> Files.copy(staged.file.toPath(), out));
        } finally {
            staged.file.delete();
        }
    }

    public static String importCamera(Context context, Bitmap thumbnail) throws IOException {
        if (thumbnail == null || thumbnail.isRecycled()) throw new IOException("Missing camera picture");
        int w = thumbnail.getWidth(), h = thumbnail.getHeight();
        if (w > 240 || h > 320) {
            float scale = Math.min(240f / w, 320f / h);
            thumbnail = Bitmap.createScaledBitmap(thumbnail, Math.max(1, Math.round(w * scale)),
                    Math.max(1, Math.round(h * scale)), true);
        }
        Bitmap image = thumbnail;
        return save(context, out -> {
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, out))
                throw new IOException("Cannot save camera picture");
        });
    }

    private interface PictureWriter {
        void write(FileOutputStream out) throws IOException;
    }

    private static String save(Context context, PictureWriter writer) throws IOException {
        File file = File.createTempFile("alarm-", ".png", context.getFilesDir());
        boolean saved = false;
        try {
            try (FileOutputStream out = new FileOutputStream(file)) {
                writer.write(out);
            }
            saved = true;
            return file.getName();
        } finally {
            if (!saved) file.delete();
        }
    }

    public static void discard(Context context, String name) {
        if (!custom(name)) return;
        File file = new File(context.getFilesDir(), name);
        if (Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS)) file.delete();
    }
}
