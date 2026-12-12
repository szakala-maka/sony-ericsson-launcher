package dev.k770.nativeui;

import android.graphics.Canvas;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

public final class SonyUi {
    public final SonyUi artwork = this, language = this, chrome = this;
    private final OriginalLanguage pack;
    public int last;
    public boolean fail;
    public String override;

    public SonyUi(OriginalLanguage pack) { this.pack = pack; }
    public String slot(int id) throws IOException {
        last = id;
        if (fail) throw new IOException("test");
        return override != null ? override : pack.slot(id).text;
    }

    public Object themeImage(String name) { return name; }
    public Object icon(int id) { return id; }
    public int color(String name) { return "Popup_text".equals(name) ? 0xff400040 : 0xffffffff; }
    public List<String> wrap(String value, int size, int width) { return Collections.singletonList(value); }
    public void text(Canvas c, String text, float x, float y, int size, int color) {
        c.calls.add(text + "@" + x + "," + y + "/" + size + "/" + Integer.toHexString(color));
    }
    public void drawSoftkeys(Canvas c, String left, String middle, String right) {
        c.calls.add("keys:" + left + "," + middle + "," + right);
    }
}
