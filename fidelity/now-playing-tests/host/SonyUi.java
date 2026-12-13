package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.awt.Font;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SonyUi {
    public final SonyUi artwork = this, language = this;
    public final Font bold;
    private final Path sony;
    public SonyUi(Path sony) throws Exception {
        this.sony = sony;
        bold = Font.createFont(Font.TRUETYPE_FONT,
                sony.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Bd.ttf").toFile());
    }
    public Bitmap icon(int id) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/" + id + ".icn")));
        int[] p = icon.copyArgb();
        // NativeArtwork's LCD channel order.
        for (int i = 0; i < p.length; i++) {
            int v = p[i];
            p[i] = (v & 0xff00ff00) | ((v >> 16) & 255) | ((v & 255) << 16);
        }
        return new Bitmap(id, icon.width, icon.height, p);
    }
    public String slot(int id) throws IOException {
        switch (id) {
            case 2232: return "More";
            case 3072: return "Loading";
            case 4182: return "No tracks found";
            case 4189: return "Pause";
            case 4194: return "Play";
            default: throw new AssertionError("Unexpected player slot " + id);
        }
    }
    public void softkeys(Canvas c, String left, String right) { c.keys = left + "/" + right; }
}
