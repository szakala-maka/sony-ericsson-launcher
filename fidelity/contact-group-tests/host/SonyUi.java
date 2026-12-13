package dev.k770.nativeui;

import android.content.Context;
import android.graphics.Canvas;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public final class SonyUi {
    public final Context activity = new Context();
    public final SonyUi artwork = this, language = this;
    private final OriginalLanguage pack;

    public SonyUi(OriginalLanguage pack) { this.pack = pack; }
    public String slot(int id) throws IOException { return pack.slot(id).text; }
    public String themeImage(String name) { return name; }
    public int color(String name) { return 0; }
    public Integer icon(int id) { return id; }
    public void invalidate() {}
    public void dimMessages(Canvas c) {}
    public void softkeys(Canvas c, String left, String right) { c.events.add(left + "/" + right); }
    public void text(Canvas c, String s, int x, int y, int size, int ink) { c.events.add(s); }
    public void centered(Canvas c, String s, int y, int size, int ink) { c.events.add(s); }
    public List<String> wrap(String s, int size, int width) { return Arrays.asList(s); }
    public void title(Canvas c, String s) { c.events.add(s); }
    public void message(Canvas c, String title, String body, int scroll, String left, String right) {
        c.events.add(body);
        softkeys(c, left, right);
    }
    public void securityRows(Canvas c, String title, String[] labels, int[] icons, int selected,
                             String left, String right) {
        c.events.add(title);
        c.events.addAll(Arrays.asList(labels));
        c.events.add("selected " + labels[selected]);
        softkeys(c, left, right);
    }
    public void smallEditor(Canvas c, String title, String field, SonyEditor value, String left,
                            String right, int icon) {
        assert icon == 60206;
        c.events.addAll(Arrays.asList(title, field, value.text));
        softkeys(c, left, right);
    }
    public void messageMore(Canvas c, List<String> rows, int selected, String left, String right) {
        c.events.addAll(rows);
        c.events.add("selected " + rows.get(selected));
        softkeys(c, left, right);
    }
    public void messageMore(Canvas c, List<String> rows, int selected, String left, String right,
                            int arrow, int disabled) {
        assert arrow == 1 && disabled == 1;
        messageMore(c, rows, selected, left, right);
    }
    public void symbolPalette(Canvas c, int symbol, String left, String right) {
        c.events.add("symbol " + symbol);
    }
}
