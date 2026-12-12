package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

public final class SonyUi {
    public final SonyUi artwork = this, chrome = this, language = this;
    public final Object activity = null, regular = null;
    public final MenuMotion motion = new MenuMotion();
    public OriginalLanguage pack;
    private final Path root;
    private final OriginalTheme theme;

    public SonyUi(Path root) throws IOException {
        this.root = root;
        try (java.io.InputStream stream = Files.newInputStream(root.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            theme = OriginalTheme.read(stream);
        }
    }

    public void frame(long time) { motion.begin(time); }
    public MenuMotion.Rows callHistoryMotion(int tab, int y, int count) {
        if (!motion.enabled()) return null;
        motion.list.sample("CallHistory", tab, 4, y, count);
        return motion.list;
    }
    public Bitmap icon(int id) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + id + ".icn")));
        return new Bitmap("icon" + id, icon.width);
    }
    public Bitmap themeImage(String key) throws IOException {
        return new Bitmap(key, OriginalPng.decode(theme.image(key)).width);
    }
    public Bitmap firmwareSized(String key, int w, int h) throws IOException {
        themeImage(key);
        return new Bitmap(key + "/" + w + "x" + h, w);
    }
    public String slot(int id) throws IOException { return pack.slot(id).text; }
    public int color(String key) { return 0; }
    public void drawTabTitle(Canvas c, String text) { c.events.add("title " + text); }
    public void text(Canvas c, String value, int x, int y, int size, int color) {
        c.events.add(value + " " + x + " " + y);
    }
    public void centered(Canvas c, String text, int y, int size, int color) { c.events.add("empty " + text); }
    public List<String> wrap(String text, int size, int width) { return Arrays.asList(text.split("\\n")); }
    public void softkeys(Canvas c, String left, String right) { c.events.add("keys " + left + " " + right); }
}
