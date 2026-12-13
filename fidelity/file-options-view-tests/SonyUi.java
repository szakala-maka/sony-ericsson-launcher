package dev.k770.nativeui;

import android.graphics.Canvas;
import java.awt.Font;
import java.io.IOException;

public final class SonyUi {
    public final SonyUi artwork = this, language = this;
    public Font regular;
    public OriginalLanguage pack;
    public OriginalTheme theme;
    public int last;

    public String slot(int id) throws IOException {
        last = id;
        if (pack == null) throw new IOException("missing pack");
        return pack.slot(id).text;
    }

    public int color(String key) throws IOException { return theme.rgb(key); }
    public String optional(String key) { return null; }
    public String firmwareSized(String name, int w, int h) { return name + " " + w + "x" + h; }
    public String icon(int id) { return "icon " + id; }
    public void text(Canvas c, String text, int x, int y, int size, int color) {
        c.calls.add(text + " " + x + " " + y + " " + size + " " + Integer.toHexString(color));
    }
    public void softkeys(Canvas c, String left, String right) {
        c.calls.add("keys " + left + "/" + right);
    }
}
