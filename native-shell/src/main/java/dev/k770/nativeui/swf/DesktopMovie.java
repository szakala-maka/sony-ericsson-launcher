package dev.k770.nativeui.swf;

import android.graphics.Canvas;
import java.io.IOException;

/** Original Aperture desktop graphics. Keep one instance while navigating the menu. */
public final class DesktopMovie {
    private final DesktopAnimation animation;
    private final ThemeCanvas renderer;

    private DesktopMovie(byte[] original) throws IOException {
        animation = new DesktopAnimation(original);
        renderer = new ThemeCanvas(animation);
    }

    public static DesktopMovie decode(byte[] originalSwf) throws IOException {
        return new DesktopMovie(originalSwf);
    }

    /** Paint 240 x 320. Pass time since opening the menu and the original row-major index 0..11. */
    public synchronized void draw(Canvas canvas, long elapsedMs, int selectedIndex) {
        int save = renderer.begin(canvas);
        try {
            animation.frame(renderer, Math.max(0, elapsedMs) / 50, selectedIndex);
        } finally {
            renderer.end(save);
        }
    }
}
