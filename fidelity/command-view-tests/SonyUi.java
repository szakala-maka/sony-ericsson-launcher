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

/** Host LCD with real bank records and font metrics. Capture calls delegated to SonyUi. */
public final class SonyUi {
    public final SonyUi artwork = this, language = this;
    public final Font regular;
    public String heading;
    public int[] icons;
    public int selected;
    public String[] rows;
    public long progress, total;
    public int failId;
    private final Path sony;
    private final Paint font = new Paint();
    private OriginalLanguage pack;

    public SonyUi(Path sony) throws Exception {
        this.sony = sony;
        regular = Font.createFont(Font.TRUETYPE_FONT,
                sony.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        font.setTypeface(regular);
        locale("en");
    }

    public void locale(String tag) throws IOException {
        pack = OriginalLanguage.parse(Files.readAllBytes(
                sony.resolve("fs/tpa/preset/system/language/" + tag + ".lng")));
    }

    public String slot(int id) throws IOException { return pack.slot(id).text; }

    public Bitmap icon(int id) throws IOException {
        if (id == failId) throw new IOException("Missing bank record");
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/" + id + ".icn")));
        int side = id == 61009 ? 20 : 25;
        assert icon.width == (id == 62174 ? 195 : side) && icon.height == (id == 62174 ? 94 : side);
        assert icon.xOffset == 0 && icon.yOffset == 0;
        return new Bitmap(id, icon.width, icon.height, icon.copyArgb());
    }

    public int color(String key) {
        switch (key) {
            case "Text": return 0xffffffff;
            case "Progress_bar_slider": return 0xffbcbcbc;
            case "Progress_bar_fill": return 0xff400040;
            default: throw new AssertionError(key);
        }
    }

    public void title(Canvas c, String title) { heading = title; progress = total = -1; }
    public void softkeys(Canvas c, String left, String right) { c.keys = left + "/" + right; }
    public void transferBar(Canvas c, long value, long max) { progress = value; total = max; }

    public void securityRows(Canvas c, String title, String[] rows, int[] icons, int selected,
                             String left, String right) throws IOException {
        title(c, title);
        this.rows = rows;
        this.icons = icons;
        this.selected = selected;
        for (int id : icons) if (id != 0) icon(id);
        softkeys(c, left, right);
    }

    public void centered(Canvas c, String value, float y, int size, int ink) {
        font.setTextSize(size);
        float width = font.measureText(value);
        assert width <= 224 && y >= 179 && y <= 256 && ink == color("Text") : value + " " + width;
        font.setColor(ink);
        c.drawText(value, 120 - width / 2, y, font);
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
                line = line.substring(n).trim();
            }
            lines.add(line);
        }
        return lines;
    }
}
