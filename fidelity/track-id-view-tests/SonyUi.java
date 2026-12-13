package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import java.awt.Font;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Player LCD test double with real Sony font metrics, bank records and language packs. */
public final class SonyUi {
    public final SonyUi artwork = this, language = this;
    public String heading;
    public long progress, total;
    public boolean failIcon;
    private final Path sony;
    private final Paint font = new Paint();
    private OriginalLanguage pack;
    private int bottom;

    public SonyUi(Path sony) throws Exception {
        this.sony = sony;
        font.setTypeface(Font.createFont(Font.TRUETYPE_FONT,
                sony.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile()));
        locale("en");
    }

    public void locale(String tag) throws IOException {
        pack = OriginalLanguage.parse(Files.readAllBytes(
                sony.resolve("fs/tpa/preset/system/language/" + tag + ".lng")));
    }

    public String slot(int id) throws IOException { return pack.slot(id).text; }

    public Bitmap icon(int id) throws IOException {
        if (failIcon) throw new IOException("Missing bank record");
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/" + id + ".icn")));
        assert id == 62207 && icon.width == 25 && icon.height == 25
                || id == 62208 && icon.width == 195 && icon.height == 94;
        bottom = id == 62207 ? 93 : 158;
        return new Bitmap(id, icon.width, icon.height, icon.copyArgb());
    }

    public int color(String key) {
        switch (key) {
            case "Text": return 0xffffffff;
            case "Progress_bar_slider": return 0xffbcbcbc;
            case "Progress_bar_fill": return 0xff400040;
            case "Scrollbar_slider": return 0xff8090a0;
            default: throw new AssertionError(key);
        }
    }

    public void title(Canvas c, String title) { heading = title; progress = total = -1; }
    public void softkeys(Canvas c, String left, String right) { c.keys = left + "/" + right; }
    public void transferBar(Canvas c, long value, long max) {
        assert bottom <= 274 && value >= 0 && value <= max;
        progress = value;
        total = max;
    }

    public void centered(Canvas c, String value, float y, int size, int ink) {
        font.setTextSize(size);
        text(c, value, 120 - font.measureText(value) / 2, y, size, ink);
    }

    public void text(Canvas c, String value, float x, float y, int size, int ink) {
        font.setTextSize(size);
        assert x >= 2 && x + font.measureText(value) <= 238 : value + " at " + x;
        assert y - size + 3 >= bottom && y <= 285 : value + " at " + y + " after " + bottom;
        assert ink == color("Text");
        bottom = (int) y + 3;
        font.setColor(ink);
        c.drawText(value, x, y, font);
    }

    public List<String> wrap(String value, int size, int width) {
        font.setTextSize(size);
        List<String> lines = new ArrayList<>();
        for (String line : value.split("\n", -1)) {
            while (font.measureText(line) > width) {
                int n = 0;
                do {
                    n = line.offsetByCodePoints(n, 1);
                } while (font.measureText(line.substring(0, n)) <= width);
                n = line.offsetByCodePoints(n, -1);
                int space = line.lastIndexOf(' ', n);
                if (space > 0) n = space;
                lines.add(line.substring(0, n));
                line = line.substring(n);
                if (line.startsWith(" ")) line = line.substring(1);
            }
            lines.add(line);
        }
        return lines;
    }
}
