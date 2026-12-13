package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

public final class NativeArtwork {
    public final Typeface regular = null;
    private final Path sony;
    private final OriginalTheme theme;

    public NativeArtwork(Path sony) throws IOException {
        this.sony = sony;
        try (InputStream input = Files.newInputStream(sony.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            theme = OriginalTheme.read(input);
        }
    }

    public int revision() { return 0; }
    public int color(String property) throws IOException { return theme.rgb(property); }
    public void overlay(Canvas c, String key, int x, int y) {}
    public Bitmap themeImage(String property) throws IOException {
        OriginalPng png = OriginalPng.decode(theme.image(property));
        return new Bitmap(0, png.width, png.height, png.copyArgb());
    }
    public Bitmap icon(int id) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/" + id + ".icn")));
        return new Bitmap(id, icon.width, icon.height, icon.copyArgb());
    }
}
