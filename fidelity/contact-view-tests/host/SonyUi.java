package dev.k770.nativeui;

import android.graphics.Canvas;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Headless approximation. Use the actual THM, ICON and PNG parsers and Sony font. */
public final class SonyUi {
    public int contactPan(int row,String value,int size,int available) { return 0; }
    public final SonyUi artwork = this, chrome = this;
    private final Path root;
    private final OriginalTheme theme;
    private final Font regular;
    private final Map<String, BufferedImage> images = new HashMap<>();

    public SonyUi(Path root) throws Exception {
        this.root = root;
        try (InputStream stream = Files.newInputStream(root.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            theme = OriginalTheme.read(stream);
        }
        regular = Font.createFont(Font.TRUETYPE_FONT,
                root.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile());
    }

    private BufferedImage cache(String key, int w, int h, int[] pixels) {
        BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        result.setRGB(0, 0, w, h, pixels, 0, w);
        images.put(key, result);
        return result;
    }

    public BufferedImage icon(int id) throws IOException {
        String key = "bank/" + id + ".icn";
        if (images.containsKey(key)) return images.get(key);
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(root.resolve(key)));
        int[] pixels = icon.copyArgb();
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            pixels[i] = (p & 0xff00ff00) | ((p & 255) << 16) | ((p >> 16) & 255);
        }
        return cache(key, icon.width, icon.height, pixels);
    }

    public BufferedImage themeImage(String key) throws IOException {
        if (images.containsKey(key)) return images.get(key);
        OriginalPng png = OriginalPng.decode(theme.image(key));
        return cache(key, png.width, png.height, png.copyArgb());
    }

    public BufferedImage firmwareSized(String key, int w, int h) throws IOException {
        String tag = key + w + "x" + h;
        if (images.containsKey(tag)) return images.get(tag);
        BufferedImage source = themeImage(key);
        int[] pixels = new int[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++)
            pixels[y * w + x] = source.getRGB(x * source.getWidth() / w, y * source.getHeight() / h);
        return cache(tag, w, h, pixels);
    }

    public int color(String key) throws IOException { return theme.rgb(key); }
    public void text(Canvas c, String text, int x, int y, int size, int ink) {
        c.events.add(text + " " + x + " " + y + " " + size);
        c.g.setFont(regular.deriveFont((float) size));
        c.g.setColor(new java.awt.Color(ink));
        if (text != null) c.g.drawString(text, x, y);
    }
    public void centered(Canvas c, String text, int y, int size, int ink) {
        int width = c.g.getFontMetrics(regular.deriveFont((float) size)).stringWidth(text);
        text(c, text, 120 - width / 2, y, size, ink);
    }
    public void drawTabTitle(Canvas c, String text) throws IOException {
        centered(c, text, 51, 22, theme.rgb("Tab_text"));
    }
    public void softkeys(Canvas c, String left, String right) {
        c.events.add("keys " + left + " " + right);
    }
}
