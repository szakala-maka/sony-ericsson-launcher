package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SonyUi {
    public final SonyUi artwork = this;
    public final Object regular = null;
    private final MenuMotion motion = new MenuMotion();
    private final Path root;

    public SonyUi(Path root) { this.root = root; }
    public void frame(long time) { motion.begin(time); }
    public MenuMotion.Rows messageMotion(String key, int y, int count) {
        if (!motion.enabled()) return null;
        motion.list.sample("SMS:" + key, 0, 1, y, count);
        return motion.list;
    }
    public Bitmap icon(int id) throws IOException {
        OriginalIcon art = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + id + ".icn")));
        assert art.width == 25 && art.height == 25;
        return new Bitmap("icon" + id);
    }
    public Bitmap firmwareSized(String name, int width, int height) {
        return new Bitmap(name + "/" + width + "x" + height);
    }
    public int color(String key) { return key.equals("Highlight_text") ? 1 : 0; }
    public void title(Canvas c, String text) { c.events.add("title " + text); }
    public void text(Canvas c, String value, int x, int y, int size, int color) {
        c.events.add(value + " " + x + " " + y + " " + size + " " + color);
    }
    public void softkeys(Canvas c, String left, String right) { c.events.add("keys " + left + "/" + right); }
}
