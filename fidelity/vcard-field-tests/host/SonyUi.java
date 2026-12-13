package dev.k770.nativeui;

import android.graphics.Canvas;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class SonyUi {
    public final SonyUi artwork = this;
    public final List<String> rows = new ArrayList<>();
    public String title, left, right;
    public int focus = -1, overflow;
    private final Path assets;
    private final Font font;

    public SonyUi(Path assets) throws Exception {
        this.assets = assets;
        font = Font.createFont(Font.TRUETYPE_FONT,
                assets.resolve("fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile());
    }

    public int icon(int id) throws IOException {
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + id + ".icn")));
        assert icon.width <= 27 && icon.height <= 27;
        return id;
    }
    public int color(String key) { return key.hashCode(); }
    public int firmwareSized(String property, int width, int height) {
        assert property.equals("Highlight_small_image") && width == 200 && height == 33;
        return -1;
    }
    public int contactPan(int row, String value, int size, int available) {
        assert focus == -1 && size == 25 && available == 184;
        focus = row;
        double width = font.deriveFont((float) size).getStringBounds(value,
                new FontRenderContext(null, true, false)).getWidth();
        overflow = Math.max(0, (int) Math.ceil(width) - available);
        return overflow;
    }
    public void title(Canvas c, String text) { title = text; }
    public void text(Canvas c, String text, int x, int baseline, int size, int color) {
        boolean selected = color == "Highlight_text".hashCode();
        assert c.clipRight == (selected ? 215 : 231) && x == (selected ? 31 - overflow : 31);
        assert size == 25 && baseline == c.clipY + 24 && c.clipY == 64 + 31 * rows.size();
        rows.add(text);
    }
    public void softkeys(Canvas c, String left, String right) {
        assert c.clipRight == 0;
        this.left = left;
        this.right = right;
    }
}
