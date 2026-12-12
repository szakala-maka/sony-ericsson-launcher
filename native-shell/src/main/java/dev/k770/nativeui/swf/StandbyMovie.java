package dev.k770.nativeui.swf;

import android.graphics.Canvas;
import java.io.IOException;
import java.util.Random;

/** Original Aperture and Grid line standby backgrounds. Keep one instance per playback. */
public final class StandbyMovie {
    private final StandbyAnimation animation;
    private final ThemeCanvas renderer;

    private StandbyMovie(StandbyAnimation animation) throws IOException {
        this.animation = animation;
        renderer = new ThemeCanvas(animation);
    }

    public static StandbyMovie decode(byte[] originalSwf) throws IOException {
        return new StandbyMovie(StandbyAnimation.decode(originalSwf, new Random()));
    }

    /** Paint the complete 240 x 320 stage. Elapsed time is relative to opening standby. */
    public synchronized void draw(Canvas canvas, long elapsedMs) {
        int save = renderer.begin(canvas);
        try {
            animation.frame(renderer, Math.max(0, elapsedMs) / 50);
        } finally {
            renderer.end(save);
        }
    }
}
