package dev.k770.nativeui.idle;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.media.ExifInterface;
import android.net.Uri;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.OriginalGif;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Firmware pictures retain their dimensions. Imported pictures are private LCD-sized stills. */
final class IdlePictures {
    static final String DEFAULT = "STARTUP_IMAGE_SEMC";
    static final String[] STOCK = {"Call.jpg", "Contour.jpg", "Sony Ericsson.gif",
            "Picture_Sony Ericsson_6023.1.png"};
    private final Context context;
    private final Map<String, Bitmap> stills = new HashMap<>();
    private OriginalGif movie;
    private String movieName;
    private Bitmap frame;
    private int[] pixels;
    private int index;

    IdlePictures(Context context) { this.context = context; }

    private static Bitmap require(Bitmap image) throws IOException {
        if (image == null) throw new IOException("Cannot read picture");
        image.setDensity(Bitmap.DENSITY_NONE);
        return image;
    }

    private File saved(String name) { return new File(context.getFilesDir(), name); }

    Bitmap still(String name) throws IOException {
        Bitmap image = stills.get(name);
        if (image == null) {
            if (name.startsWith("idle-")) image = require(BitmapFactory.decodeFile(saved(name).getPath()));
            else try (InputStream source = context.getAssets().open("sony/idle/" + name)) {
                image = require(BitmapFactory.decodeStream(source));
            }
            stills.put(name, image);
        }
        return image;
    }

    Bitmap picture(String name, long elapsed) throws IOException {
        if (!DEFAULT.equals(name) && !STOCK[2].equals(name)) return still(name);
        if (!name.equals(movieName)) {
            releaseMovie();
            try (InputStream source = context.getAssets().open("sony/idle/" + name);
                 ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] block = new byte[8192];
                int n;
                while ((n = source.read(block)) != -1) data.write(block, 0, n);
                movie = OriginalGif.decode(data.toByteArray());
            }
            pixels = new int[movie.width * movie.height];
            frame = require(Bitmap.createBitmap(movie.width, movie.height, Bitmap.Config.ARGB_8888));
            index = -1;
            movieName = name;
        }
        int next = movie.frameIndex(elapsed, NativeArtwork.ZERO_DELAY_FRAME_MS);
        if (index != next) {
            movie.copyArgb(next, pixels);
            frame.setPixels(pixels, 0, movie.width, 0, 0, movie.width, movie.height);
            index = next;
        }
        return frame;
    }

    void releaseMovie() {
        movieName = null;
        movie = null;
        pixels = null;
        frame = null;
    }

    static void center(Canvas canvas, Bitmap image) {
        canvas.drawBitmap(image, (240 - image.getWidth()) / 2, (320 - image.getHeight()) / 2, null);
    }

    static Rect thumbnail(Bitmap picture, int x, int y) {
        float scale = Math.min(72f / picture.getWidth(), 54f / picture.getHeight());
        int w = Math.round(picture.getWidth() * scale), h = Math.round(picture.getHeight() * scale);
        return new Rect(x - w/2, y - h/2, x - w/2 + w, y - h/2 + h);
    }

    static final class Import {
        final File file;
        final Bitmap picture;
        Import(File file, Bitmap picture) { this.file = file; this.picture = picture; }
    }

    Import restore(String filename) throws IOException {
        if (!filename.matches("idle-[0-9]+[.]png")) throw new IOException("Invalid picture");
        File file = new File(context.getCacheDir(), filename);
        return new Import(file, require(BitmapFactory.decodeFile(file.getPath())));
    }

    boolean accept(Import pending, String name) {
        if (!pending.file.renameTo(saved(name))) return false;
        stills.put(name, pending.picture);
        return true;
    }

    void forget(String name) {
        stills.remove(name);
        saved(name).delete();
    }

    // Only the worker opens the document. No broad storage permission or URI grant is retained.
    static Import read(Context app, Uri uri) throws IOException {
        if (!"content".equals(uri.getScheme()) && !"file".equals(uri.getScheme())) throw new IOException("Invalid picture");
        File source = File.createTempFile("idle-source-", ".tmp", app.getCacheDir());
        try {
            try (InputStream input = app.getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(source)) {
                if (input == null) throw new IOException("Cannot open picture");
                int total = 0, n;
                byte[] block = new byte[16384];
                while ((n = input.read(block)) != -1) {
                    total += n;
                    if (total > 16 * 1024 * 1024) throw new IOException("Picture exceeds 16 MB");
                    out.write(block, 0, n);
                }
            }
            Bitmap image = decode(source.getPath());
            File stage = File.createTempFile("idle-", ".png", app.getCacheDir());
            try (FileOutputStream out = new FileOutputStream(stage)) {
                if (!image.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("Cannot save picture");
            } catch (IOException | RuntimeException error) {
                stage.delete();
                throw error;
            }
            return new Import(stage, image);
        } finally {
            source.delete();
        }
    }

    private static Bitmap decode(String path) throws IOException {
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, opts);
        int width = opts.outWidth, height = opts.outHeight;
        if (width < 1 || height < 1 || (long) width * height > 100_000_000L)
            throw new IOException("Unsupported picture size");
        opts.inJustDecodeBounds = false;
        opts.inSampleSize = 1;
        while (Math.max(width, height) / opts.inSampleSize > 640) opts.inSampleSize *= 2;
        Bitmap image = require(BitmapFactory.decodeFile(path, opts));
        int orientation = 1;
        try {
            orientation = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
        } catch (IOException ignored) { /* Valid pictures need not contain EXIF. */ }
        Matrix transform = new Matrix();
        switch (orientation) {
            case 2: transform.setScale(-1, 1); break;
            case 3: transform.setRotate(180); break;
            case 4: transform.setScale(1, -1); break;
            case 5: transform.setRotate(90); transform.postScale(-1, 1); break;
            case 6: transform.setRotate(90); break;
            case 7: transform.setRotate(-90); transform.postScale(-1, 1); break;
            case 8: transform.setRotate(-90); break;
        }
        int w = image.getWidth(), h = image.getHeight();
        float fit = orientation >= 5 && orientation <= 8 ? Math.min(240f/h, 320f/w) : Math.min(240f/w, 320f/h);
        float scale = Math.min(1f, fit);
        transform.postScale(scale, scale);
        return require(Bitmap.createBitmap(image, 0, 0, w, h, transform, true));
    }
}
