package dev.k770.nativeui;

import android.graphics.Canvas;

public final class NativeChrome {
    public void drawMenuTitle(Canvas c, String title) { c.title = title; }
    public void drawSoftkeys(Canvas c, String left, String center, String right) {
        c.left = left;
        c.right = right;
    }
}
