package dev.k770.nativeui;

import android.graphics.Canvas;
import android.graphics.Paint;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/** Capture arguments at the shared menu, editor and chrome boundary. */
public final class SonyUi {
    public final SonyUi artwork = this;
    public final Font regular;
    public String title, left, right;
    public String[] rows;
    public int[] icons;
    public int selected;
    public SonyEditor editor;
    public final List<String> lines = new ArrayList<>();
    private int baseline;

    public SonyUi(Font regular) { this.regular = regular; }
    public int icon(int id) { return id; }
    public int color(String key) { assert key.equals("Text"); return 42; }
    public void title(Canvas c, String text) {
        title = text;
        lines.clear();
        baseline = 97;
    }
    public void softkeys(Canvas c, String left, String right) {
        this.left = left;
        this.right = right;
    }
    public void securityRows(Canvas c, String title, String[] rows, int[] icons, int selected,
                             String left, String right) {
        title(c, title);
        this.rows = rows;
        this.icons = icons;
        this.selected = selected;
        softkeys(c, left, right);
    }
    public void smallEditor(Canvas c, String title, String field, SonyEditor editor,
                            String left, String right, int icon) {
        title(c, title);
        assert field == null && icon == 60185;
        this.editor = editor;
        softkeys(c, left, right);
    }
    public void centered(Canvas c, String text, int y, int size, int ink) {
        Paint font = new Paint(1);
        font.setTypeface(regular);
        font.setTextSize(size);
        assert font.measureText(text) <= 224 : text + " width " + font.measureText(text);
        assert ink == 42 && y - size >= baseline && y < 283 : y;
        baseline = y;
        lines.add(text);
    }
}
