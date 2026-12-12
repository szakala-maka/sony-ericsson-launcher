package dev.k770.nativeui;

import android.graphics.Canvas;

public final class SonyUi {
    public final Art artwork = new Art();
    public static final class Art {
        public final String regular = "regular", bold = "bold";
        public int color(String key) { assert key.equals("Title_text"); return 0xff480044; }
    }
    public String text(String value) { return value; }
    public void softkeys(Canvas c, String left, String right) { c.keys = left + "/" + right; }
}
