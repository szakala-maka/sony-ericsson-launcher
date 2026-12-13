package dev.k770.nativeui;

import android.graphics.Canvas;
import java.util.Arrays;
import java.util.List;

/** Only records the latest screen. */
public final class SonyUi {
    public final SonyUi artwork = this;
    public String screen;
    public int color(String name) { return 0; }
    public void list(Canvas c, String title, List<String> rows, int selected, String left, String right) {
        screen = title + "/" + rows.get(selected) + "/" + left + "/" + right;
    }
    public void message(Canvas c, String title, String body, int scroll, String left, String right) {
        screen = title + "/" + body;
    }
    public List<String> wrap(String value, int size, int width) { return Arrays.asList(value.split("\n")); }
    public void text(Canvas c, String value, float x, float y, int size, int color) { screen += "/" + value; }
}
