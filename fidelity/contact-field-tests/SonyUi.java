package dev.k770.nativeui;

import android.graphics.Canvas;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Record the shared renderer calls. The language and editor are production classes. */
public final class SonyUi {
    public final Art artwork = new Art();
    public String title, field, left, right;
    public SonyEditor editor;
    public int icon, selected;
    public int[] icons;
    public String[] rows;
    public final List<String> centered = new ArrayList<>();

    public static final class Art {
        public final Language language = new Language();
        public String themeImage(String key) { return key; }
        public String icon(int id) { return String.valueOf(id); }
        public int color(String key) {
            assert "Input_text".equals(key);
            return 42;
        }
    }

    public static final class Language {
        public OriginalLanguage pack;
        public int last;
        public boolean fail, blank;

        public String slot(int id) throws IOException {
            last = id;
            if (fail) throw new IOException("missing");
            return blank ? " " : pack.slot(id).text;
        }
    }

    public void smallEditor(Canvas c, String title, String field, SonyEditor editor,
                            String left, String right, int icon) {
        title(c, title);
        this.field = field;
        this.editor = editor;
        this.icon = icon;
        softkeys(c, left, right);
    }

    public void securityRows(Canvas c, String title, String[] rows, int[] icons, int selected,
                             String left, String right) {
        title(c, title);
        this.rows = rows;
        this.icons = icons;
        this.selected = selected;
        softkeys(c, left, right);
    }

    public void title(Canvas c, String title) { this.title = title; }

    public void centered(Canvas c, String text, int baseline, int size, int color) {
        assert color == 42;
        centered.add(text + " " + baseline + " " + size);
    }

    public void softkeys(Canvas c, String left, String right) {
        this.left = left;
        this.right = right;
    }
}
