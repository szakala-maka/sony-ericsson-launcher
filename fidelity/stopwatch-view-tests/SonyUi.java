package dev.k770.nativeui;

import android.graphics.Canvas;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class SonyUi {
    public final SonyUi artwork = this, language = this;
    private final OriginalLanguage english;
    private final OriginalIcon face;

    public SonyUi(Path assets) throws IOException {
        english = OriginalLanguage.parse(Files.readAllBytes(
                assets.resolve("fs/tpa/preset/system/language/en.lng")));
        face = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/60205.icn")));
    }

    public String slot(int id) throws IOException { return english.slot(id).text; }
    public OriginalIcon icon(int id) { assert id == 60205; return face; }
    public void background(Canvas c) { c.background = true; }
    public void title(Canvas c, String title) { assert c.background; c.title = title; }
    public void softkeys(Canvas c, String left, String right) {
        c.keys = left + "/" + (right == null ? "" : right);
    }

    public void text(Canvas c, String value, float x, float baseline, int size, int color) {
        assert color == 0xff000000;
        if (baseline == 230) {
            assert x >= 17 && x < 221;
            if (value.length() == 1) assert x == 25 + 22 * c.tabs.size() && size == 14;
            c.tabs.add(value);
        } else {
            assert x >= 20 && size > 0;
            if (value.length() == 7) assert size == 30 && x == (baseline == 182 ? 104 : 20);
            if (baseline == 182) c.upper = value;
            else { assert baseline == 261; c.lower = value; }
        }
    }
}
