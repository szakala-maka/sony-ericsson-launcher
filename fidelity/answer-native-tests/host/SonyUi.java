package dev.k770.nativeui;

import android.content.Context;
import android.graphics.Canvas;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class SonyUi {
    public final Context activity = new Context();
    public final SonyUi artwork = this, language = this;
    public final List<String> notes = new ArrayList<>();
    public OriginalLanguage pack;
    public Font font;
    public int row, exits;
    public int[] icons;
    public String[] labels;
    public String title;

    public String slot(int id) throws IOException { return pack.slot(id).text; }
    public int color(String name) { return 0; }
    public void invalidate() {}
    public void exit() { exits++; }
    public void centered(Canvas c, String text, float y, int size, int ink) {
        assert y > 145 && y < 285;
        double width = font.deriveFont((float) size)
                .getStringBounds(text, new FontRenderContext(null, true, true)).getWidth();
        assert width <= 232 : text + " width " + width;
        notes.add(text);
    }
    public void securityRows(Canvas c, String title, String[] labels, int[] icons, int row,
                             String left, String right) throws IOException {
        assert left.equals(slot(2270)) && right.isEmpty();
        this.title = title;
        this.labels = labels;
        this.icons = icons;
        this.row = row;
        notes.clear();
    }
}
