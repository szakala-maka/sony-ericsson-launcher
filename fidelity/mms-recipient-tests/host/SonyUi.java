package dev.k770.nativeui;

import android.graphics.Canvas;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

public final class SonyUi {
    public final Object activity = new Object();
    public String title, body, left, right;
    public List<String> rows;
    public int index;

    public void invalidate() {}
    public String text(String english) throws IOException { return english; }
    public void list(Canvas c, String title, List<String> rows, int index, String left, String right) {
        this.title = title;
        this.rows = rows;
        this.index = index;
        this.left = left;
        this.right = right;
        this.body = "";
    }
    public void message(Canvas c, String title, String body, int scroll, String left, String right) {
        list(c, title, Collections.emptyList(), -1, left, right);
        this.body = body;
    }
}
