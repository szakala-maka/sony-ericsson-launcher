package dev.k770.nativeui;

import android.graphics.Bitmap;
import java.io.*;
import java.nio.file.*;

public final class SonyUi {
    public final SonyUi activity = this, artwork = this;
    public final Path root = Paths.get("android-launcher/native-shell/src/main/assets");
    public SonyUi getAssets() { return this; }
    public InputStream open(String name) throws IOException { return Files.newInputStream(root.resolve(name)); }
    public Bitmap icon(int id) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(root.resolve("sony/bank/" + id + ".icn")));
        int[] p = icon.copyArgb();
        // NativeArtwork.icon's default LCD bank channel order.
        for (int i = 0; i < p.length; i++) {
            int v = p[i];
            p[i] = (v & 0xff00ff00) | ((v >> 16) & 255) | ((v & 255) << 16);
        }
        Bitmap b = Bitmap.createBitmap(icon.width, icon.height, Bitmap.Config.ARGB_8888);
        b.setPixels(p, 0, icon.width, 0, 0, icon.width, icon.height);
        return b;
    }
}
