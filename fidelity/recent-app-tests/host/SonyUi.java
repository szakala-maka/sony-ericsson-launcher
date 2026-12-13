package dev.k770.nativeui;

import android.content.Context;
import android.graphics.Canvas;
import java.util.List;

public final class SonyUi {
    public final Context activity;
    String body, keys, question;
    List<String> rows, more;
    int row, action, frames;
    SonyUi(Context activity) { this.activity = activity; }
    public void invalidate() {}
    public void background(Canvas c) {
        frames++;
        body = keys = question = "";
        rows = more = null;
    }
    public void message(Canvas c, String title, String text, int scroll, String left, String right) {
        body = text;
        keys = left + "/" + right;
    }
    public void list(Canvas c, String title, List<String> labels, int selected, String left, String right) {
        rows = labels;
        row = selected;
        keys = left + "/" + right;
    }
    public void dimMessages(Canvas c) {}
    public void messageMore(Canvas c, List<String> choices, int selected, String left, String right) {
        more = choices;
        action = selected;
        keys = left + "/" + right;
    }
    public void messageDelete(Canvas c, String subject, String text, String yes, String no) {
        question = text;
        keys = yes + "/" + no;
    }
}
