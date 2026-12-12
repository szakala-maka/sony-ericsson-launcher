package dev.k770.nativeui;

import android.graphics.Canvas;
import java.util.List;

/** Capture what will be drawn and check that each screen starts with the theme. */
public final class SonyUi {
    private boolean background;
    String line;
    public void background(Canvas c) { background = true; }
    private void panel(String text) {
        if (!background) throw new AssertionError("Missing theme background");
        background = false;
        line = text;
    }
    public void list(Canvas c, String title, List<String> rows, int selected, String left, String right) {
        panel(title + ". " + rows.get(selected));
    }
    public void message(Canvas c, String title, String body, int scroll, String left, String right) {
        panel(body + " " + left + "/" + right);
    }
    public void smallEditor(Canvas c, String title, String field, SonyEditor editor, String left, String right) {
        panel(title + ". " + field + ". " + editor.text);
    }
}
