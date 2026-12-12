package dev.k770.nativeui.setup;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.OriginalGif;
import dev.k770.nativeui.SonyUi;
import java.io.DataInputStream;
import java.io.IOException;

/** Original Setup wizard artwork, in 240x320 LCD coordinates. UI thread only. */
public final class SetupArtwork {
    private static final String[] KEYS = {"BACK", "LONG_BACK", "CLEAR"};
    private static final int[] GIF_BYTES = {163337, 166984, 189940};
    private static final int WIDTH = 233, HEIGHT = 110;

    private final SonyUi ui;
    private final Paint pixels = new Paint(0);
    // Keep only the current demonstration and reuse the upload bitmap across frames.
    private OriginalGif animation;
    private int currentStage = -1, currentFrame = -1;
    private Bitmap bitmap;
    private int[] buffer;

    public SetupArtwork(SonyUi ui) {
        this.ui = ui;
        pixels.setFilterBitmap(false);
    }

    /** The top two scanlines belong to the theme background. */
    public void progress(Canvas c, int stage) throws IOException {
        if (stage < 0 || stage > 4) throw new IllegalArgumentException("Setup stage " + stage);
        c.drawBitmap(ui.artwork.icon(62180 + stage), 0, 2, pixels);
    }

    /** elapsedMs starts at entry into this page. The GIF owns its delays and loop count. */
    public void tutorial(Canvas c, int stage, long elapsedMs) throws IOException {
        if (stage < 2 || stage > 4) throw new IllegalArgumentException("Tutorial stage " + stage);
        if (stage != currentStage) {
            animation = load(stage - 2);
            currentStage = stage;
            currentFrame = -1;
        }
        if (bitmap == null) {
            bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
            bitmap.setDensity(Bitmap.DENSITY_NONE);
            buffer = new int[WIDTH * HEIGHT];
        }
        int frame = animation.frameIndex(elapsedMs, 100);
        if (frame != currentFrame) {
            animation.copyArgb(frame, buffer);
            bitmap.setPixels(buffer, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
            currentFrame = frame;
        }
        c.drawBitmap(bitmap, 3, 65, pixels);
    }

    private OriginalGif load(int key) throws IOException {
        String path = "sony/fs/tpa/preset/wizard/SUG_" + KEYS[key] + "_KEY_IMG.gif";
        byte[] bytes = new byte[GIF_BYTES[key]];
        try (DataInputStream stream = new DataInputStream(ui.activity.getAssets().open(path))) {
            stream.readFully(bytes);
            if (stream.read() != -1) throw new IOException("Unexpected GIF extent " + path);
        }
        OriginalGif gif = OriginalGif.decode(bytes, WIDTH * HEIGHT * 71);
        if (gif.width != WIDTH || gif.height != HEIGHT) {
            throw new IOException("Unexpected wizard image size " + path);
        }
        return gif;
    }
}
