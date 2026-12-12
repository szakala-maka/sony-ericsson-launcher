package dev.k770.nativeui;
import android.app.Activity;
import android.graphics.Canvas;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public final class SonyUi {
    public final Activity activity = new Activity();
    public final SonyUi artwork = this, language = this;
    private final OriginalLanguage pack;
    private final OriginalSymbolTable symbols;
    public String title, keys, message;
    public List<String> lines = new ArrayList<>(), options;
    public int selected, exits;
    public SonyUi(Path sony) throws IOException {
        pack = OriginalLanguage.parse(Files.readAllBytes(sony.resolve("fs/tpa/preset/system/language/en.lng")));
        symbols = new OriginalSymbolTable(Files.readAllBytes(sony.resolve("linked/text.tbl")), "MAIN");
    }
    public void invalidate() {}
    public void exit() { exits++; }
    public int icon(int id) { return id; }
    public String slot(int id) throws IOException { return pack.slot(id).text; }
    public String label(String symbol) throws IOException { return slot((int) symbols.primaryId(symbol)); }
    public String text(String value) throws IOException {
        for (int id : new int[]{8717, 2238, 5523, 2976, 2250, 2256, 2291, 2270, 2243, 2232})
            if (value.equals(slot(id))) return value;
        throw new AssertionError("Unverified original text " + value);
    }
    public void title(Canvas c, String text) { title = text; lines.clear(); options = null; message = null; }
    public void text(Canvas c, String text, int x, int y, int size, int color) {
        assert color == 0xff000000;
        lines.add(text);
    }
    public void softkeys(Canvas c, String left, String right) { keys = left + "/" + right; }
    public void messageMore(Canvas c, List<String> labels, int row, String left, String right) {
        options = labels; selected = row; softkeys(c, left, right);
    }
    public void message(Canvas c, String text, String body, int scroll, String left, String right) {
        title(c, text); message = body; softkeys(c, left, right);
    }
}
