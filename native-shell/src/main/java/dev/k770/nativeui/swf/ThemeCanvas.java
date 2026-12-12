package dev.k770.nativeui.swf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static dev.k770.nativeui.swf.SwfMovie.*;

/** Cache the actual vector paths and clipped bitmap fills once for the three pinned movies. */
final class ThemeCanvas implements ThemeMovie.Sink {
    private static final class Part {
        final Path path;
        final int color;
        final Bitmap bitmap;
        final Matrix transform;

        Part(Path path, Fill fill, Bitmap bitmap) {
            this.path = path;
            color = fill.color;
            this.bitmap = bitmap;
            transform = bitmap == null ? null : SwfCanvasRenderer.matrix(fill.matrix);
        }
    }

    private final Part[][] shapes;
    private final Matrix transform = new Matrix();
    private final float[] values = {1, 0, 0, 0, 1, 0, 0, 0, 1};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final int background;
    private Canvas canvas;

    ThemeCanvas(ThemeMovie animation) throws IOException {
        background = animation.background;
        SwfMovie movie = animation.movie;
        SwfCanvasRenderer renderer = new SwfCanvasRenderer();
        shapes = new Part[movie.symbols.size() + 1][];
        for (Symbol symbol : movie.symbols.values()) {
            if (!(symbol instanceof Shape)) continue;
            Shape shape = (Shape) symbol;
            List<Part> parts = new ArrayList<>();
            for (int i = 0; i < shape.fills.size(); i++) {
                List<SwfPaths.Contour> contours = SwfPaths.fill(shape, i + 1);
                if (contours.isEmpty()) continue; // includes unused FFFF bitmap placeholders
                for (SwfPaths.Contour contour : contours)
                    if (!contour.closed) throw new IOException("Open theme contour");
                Fill fill = shape.fills.get(i);
                Bitmap bitmap = null;
                if (fill.type == 65 && movie.symbols.get(fill.bitmapId) instanceof BitmapSymbol)
                    bitmap = renderer.bitmap((BitmapSymbol) movie.symbols.get(fill.bitmapId));
                else if (fill.type != 0) throw new IOException("Unsupported theme fill");
                parts.add(new Part(SwfCanvasRenderer.path(contours), fill, bitmap));
            }
            shapes[shape.id] = parts.toArray(new Part[0]);
        }
    }

    int begin(Canvas canvas) {
        this.canvas = canvas;
        int save = canvas.save();
        canvas.clipRect(0, 0, 240, 320);
        canvas.drawColor(background);
        return save;
    }

    void end(int save) {
        canvas.restoreToCount(save);
        canvas = null;
    }

    @Override public void shape(int id, ThemeMovie.Pose pose) {
        values[0] = (float) pose.a;
        values[1] = (float) pose.c;
        values[2] = (float) pose.x;
        values[3] = (float) pose.b;
        values[4] = (float) pose.d;
        values[5] = (float) pose.y;
        transform.setValues(values);
        int outer = canvas.save();
        try {
            canvas.concat(transform);
            for (Part part : shapes[id]) {
                if (part.bitmap == null) {
                    paint.setColor(pose.color(part.color));
                    canvas.drawPath(part.path, paint);
                    continue;
                }
                // Bitmap placements in this corpus only change alpha. The Cyber-shot
                // glow also adds a small alpha bias to the transparent pixels.
                int bias = pose.color(0) >>> 24;
                int alpha = pose.color(0xff000000) >>> 24;
                if (alpha == 0) continue;
                paint.setColor(0xffffffff);
                if (bias == 0) paint.setAlpha(alpha);
                else paint.setColorFilter(new ColorMatrixColorFilter(new float[]{
                        1,0,0,0,0, 0,1,0,0,0, 0,0,1,0,0, 0,0,0,(alpha-bias)/255f,bias}));
                int inner = canvas.save();
                try {
                    canvas.clipPath(part.path);
                    canvas.concat(part.transform);
                    canvas.drawBitmap(part.bitmap, 0, 0, paint);
                } finally {
                    canvas.restoreToCount(inner);
                    if (bias != 0) paint.setColorFilter(null);
                }
            }
        } finally {
            canvas.restoreToCount(outer);
        }
    }
}
