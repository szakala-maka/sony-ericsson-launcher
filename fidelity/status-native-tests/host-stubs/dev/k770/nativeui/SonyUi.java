package dev.k770.nativeui;
import android.content.Context;
import android.graphics.Canvas;
import android.os.Bundle;
import java.io.IOException;
import java.util.*;

public final class SonyUi {
    public final Context activity = new Context();
    public final SonyUi artwork = this, language = this;
    public OriginalLanguage pack;
    public OriginalSymbolTable symbols;
    public int exits, selection;
    public String opened, title, softkeys;
    public Bundle arguments;
    public List<String> options;
    public final List<String> lines = new ArrayList<>();
    public void invalidate() {}
    public void open(String id, Bundle args) { opened = id; arguments = args; }
    public void exit() { exits++; }
    public int color(String property) { return 0; }
    public String slot(int id) throws IOException { return pack.slot(id).text; }
    public String label(String symbol) throws IOException { return slot((int) symbols.primaryId(symbol)); }
    public String text(String value) throws IOException {
        for (int id : new int[]{933, 2243, 2232, 359, 790, 240, 2270, 5092, 39, 6356})
            if (value.equals(slot(id))) return slot(id);
        throw new AssertionError("Unverified exact label " + value);
    }
    public void title(Canvas c, String value) { title = value; lines.clear(); options = null; }
    public void text(Canvas c, String value, int x, int y, int size, int color) {
        if (x != 9 || y != 90 + 24 * lines.size() || size != 22 || color != 0xff000000)
            throw new AssertionError("Unexpected text geometry");
        lines.add(value);
    }
    public List<String> wrap(String body, int size, int width) {
        List<String> rows = new ArrayList<>();
        int count = width / 11;
        for (String line : body.split("\\n")) {
            for (int i = 0; i < line.length(); i += count)
                rows.add(line.substring(i, Math.min(i + count, line.length())));
        }
        return rows;
    }
    public void softkeys(Canvas c, String left, String right) { softkeys = left + "/" + right; }
    public void messageMore(Canvas c, List<String> labels, int row, String left, String right) {
        options = labels; selection = row; softkeys(c, left, right);
    }
}
