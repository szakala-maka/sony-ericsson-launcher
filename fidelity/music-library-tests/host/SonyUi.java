package dev.k770.nativeui;

import android.graphics.Canvas;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SonyUi {
    public final SonyUi artwork = this;
    public final SonyUi language = this;
    private final OriginalLanguage pack;
    public final BufferedImage background;
    public String keys;
    private final Path root;
    private final OriginalTheme theme;
    private final Set<String> english = new HashSet<>();
    private final Font font;
    private final FontRenderContext context = new FontRenderContext(null, true, false);

    public SonyUi(Path root) throws Exception {
        this.root = root;
        try (InputStream in = Files.newInputStream(root.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            theme = OriginalTheme.read(in);
        }
        Path system = root.resolve("fs/tpa/preset/system");
        pack = OriginalLanguage.parse(Files.readAllBytes(system.resolve("language/en.lng")));
        for (int i = 0; i < pack.resourceCount(); i++) english.add(pack.slot(i).text);
        font = Font.createFont(Font.TRUETYPE_FONT, system.resolve("fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        OriginalPng png = OriginalPng.decode(theme.image("Background_image"));
        background = new BufferedImage(240, 320, BufferedImage.TYPE_INT_ARGB);
        background.setRGB(0, 0, 240, 320, png.copyArgb(), 0, 240);
    }
    public BufferedImage icon(int id) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + id + ".icn")));
        int[] pixels = icon.copyArgb();
        for (int i = 0; i < pixels.length; i++) {
            int p = pixels[i];
            pixels[i] = (p & 0xff00ff00) | ((p & 255) << 16) | ((p >>> 16) & 255);
        }
        BufferedImage result = new BufferedImage(icon.width, icon.height, BufferedImage.TYPE_INT_ARGB);
        result.setRGB(0, 0, icon.width, icon.height, pixels, 0, icon.width);
        return result;
    }
    public int color(String key) throws IOException { return theme.rgb(key); }
    public String slot(int id) throws IOException { return pack.slot(id).text; }
    public void overlay(Canvas c, String key, int x, int y) { assert !theme.propertyNames().contains(key); }
    public String text(String label) {
        assert english.contains(label) : label;
        return label;
    }
    public int rowPan(int index, String value, int size, int width) { return 0; }
    public void text(Canvas c, String label, int x, int y, int size, int color) {
        c.text(label, x, y, size, color);
    }
    public void centered(Canvas c, String label, int y, int size, int color) {
        c.text(label, 120, y, size, color);
    }
    public List<String> wrap(String value, int size, int width) {
        Font f = font.deriveFont((float) size);
        List<String> lines = new ArrayList<>();
        for (String paragraph : value.split("\n")) {
            String line = "";
            for (String word : paragraph.split(" ")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && f.getStringBounds(next, context).getWidth() > width) {
                    lines.add(line);
                    next = word;
                }
                line = next;
            }
            lines.add(line);
        }
        return lines;
    }
    public void softkeys(Canvas c, String left, String right) { keys = left + "/" + right; }
}
