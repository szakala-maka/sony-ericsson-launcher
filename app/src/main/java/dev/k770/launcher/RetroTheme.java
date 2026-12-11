package dev.k770.launcher;

import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/** Original, resolution-independent artwork. No firmware artwork or UI dependencies. */
public final class RetroTheme {
    public static final int TEXT = 0xFFF4FAFF;
    public static final int MUTED = 0xFFBDCEDD;
    public static final int ACCENT = 0xFF8DEBD8;

    private RetroTheme() { }

    public static Drawable wallpaper(boolean green) {
        return new RibbonWallpaper(green);
    }

    /** A fresh instance per view; null and unknown IDs use the default icon. */
    public static Drawable icon(String id) {
        return new MenuIcon(id == null ? "default" : id);
    }

    /** Explicit focus state for both touch selection and physical-key navigation. */
    public static Drawable selection(boolean selected, boolean green) {
        if (!selected) return new ColorDrawable(0x14061120);
        GradientDrawable background = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                green ? new int[] {0xF029625A, 0xF0113938}
                      : new int[] {0xF02A5276, 0xF0112E4C});
        float density = Resources.getSystem().getDisplayMetrics().density;
        background.setCornerRadius(9f * density);
        background.setStroke(Math.max(1, Math.round(density)),
                green ? 0xFF9AF3CC : 0xFFA8DEFF);
        return background;
    }

    private abstract static class Art extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        final Path path = new Path();
        final RectF rect = new RectF();
        int opacity = 255;
        ColorFilter filter;

        Paint ink(int color) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(color);
            paint.setAlpha(Color.alpha(color) * opacity / 255);
            paint.setColorFilter(filter);
            return paint;
        }

        void line(Canvas canvas, int color, float width, float... points) {
            ink(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            path.reset();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            canvas.drawPath(path, paint);
        }

        void box(Canvas canvas, int color, float l, float t, float r, float b, float radius) {
            rect.set(l, t, r, b);
            canvas.drawRoundRect(rect, radius, radius, ink(color));
        }

        void circle(Canvas canvas, int color, float x, float y, float radius) {
            canvas.drawCircle(x, y, radius, ink(color));
        }

        void polygon(Canvas canvas, int color, float... points) {
            path.reset();
            path.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
            path.close();
            canvas.drawPath(path, ink(color));
        }

        @Override public void setAlpha(int alpha) {
            opacity = Math.max(0, Math.min(255, alpha));
            invalidateSelf();
        }

        @Override public int getAlpha() { return opacity; }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            filter = colorFilter;
            invalidateSelf();
        }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class RibbonWallpaper extends Art {
        final boolean green;
        Shader base;
        Shader glow;
        Shader ribbon;
        Shader scrim;

        RibbonWallpaper(boolean green) { this.green = green; }

        @Override protected void onBoundsChange(Rect bounds) {
            // Fixed logical coordinates keep the curves continuous across screen sizes.
            base = new LinearGradient(0, 0, 0, 800,
                    green ? new int[] {0xFF173E48, 0xFF0C3038, 0xFF071923}
                          : new int[] {0xFF183D66, 0xFF112B4D, 0xFF090F25},
                    new float[] {0, 0.46f, 1}, Shader.TileMode.CLAMP);
            glow = new RadialGradient(330, 200, 400,
                    green ? new int[] {0x783BCAA0, 0x003BCAA0}
                          : new int[] {0x7062BEE7, 0x0062BEE7},
                    null, Shader.TileMode.CLAMP);
            ribbon = new LinearGradient(20, 250, 430, 680,
                    green ? new int[] {0x2068E7AB, 0x507AEAC4, 0x083FBAC2}
                          : new int[] {0x124AC7FF, 0x5067C9F0, 0x08745ECC},
                    null, Shader.TileMode.CLAMP);
            scrim = new LinearGradient(0, 0, 0, 800,
                    new int[] {0x30030B17, 0x00030B17, 0x00030B17, 0x95030B17},
                    new float[] {0, 0.15f, 0.76f, 1}, Shader.TileMode.CLAMP);
        }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            if (base == null) onBoundsChange(bounds);
            int save = canvas.save();
            canvas.clipRect(bounds);
            canvas.translate(bounds.left, bounds.top);
            canvas.scale(bounds.width() / 480f, bounds.height() / 800f);
            ink(Color.WHITE).setShader(base);
            canvas.drawRect(0, 0, 480, 800, paint);
            ink(Color.WHITE).setShader(glow);
            canvas.drawRect(0, 0, 480, 800, paint);

            // Swept translucent ribbons, deliberately kept below the main text area.
            path.reset();
            path.moveTo(-80, 650);
            path.cubicTo(95, 360, 342, 651, 560, 236);
            path.cubicTo(430, 645, 135, 470, -80, 790);
            path.close();
            ink(Color.WHITE).setShader(ribbon);
            canvas.drawPath(path, paint);

            path.reset();
            path.moveTo(-60, 712);
            path.cubicTo(115, 460, 365, 734, 540, 417);
            path.cubicTo(345, 804, 115, 532, -60, 794);
            path.close();
            canvas.drawPath(path, ink(green ? 0x173BE0A7 : 0x205492D9));

            path.reset();
            path.moveTo(-20, 653);
            path.cubicTo(130, 450, 365, 655, 508, 337);
            ink(green ? 0x6878E4BC : 0x686DCAEE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.3f);
            canvas.drawPath(path, paint);

            // Quiet top and bottom scrims support status and softkey legends.
            ink(Color.WHITE).setShader(scrim);
            canvas.drawRect(0, 0, 480, 800, paint);
            canvas.restoreToCount(save);
        }
    }

    private static final class MenuIcon extends Art {
        private static final int WHITE = 0xFFF5FCFF;
        private static final int DARK = 0xFF103344;
        final String id;
        final Shader badge;
        final int intrinsic;

        MenuIcon(String id) {
            this.id = id;
            intrinsic = Math.round(48 * Resources.getSystem().getDisplayMetrics().density);
            int top;
            int bottom;
            switch (id) {
                case "entertainment": top = 0xFFB88CFA; bottom = 0xFF6344B0; break;
                case "internet": top = 0xFF5FD8E6; bottom = 0xFF1571BB; break;
                case "camera": top = 0xFF8ACAD7; bottom = 0xFF326483; break;
                case "messaging": top = 0xFFFFD16C; bottom = 0xFFCB7B1F; break;
                case "media": top = 0xFFFFA577; bottom = 0xFFCD4A65; break;
                case "files": top = 0xFFFFDC7D; bottom = 0xFFC39134; break;
                case "organizer": top = 0xFFFAACAC; bottom = 0xFFB64E6E; break;
                case "contacts": top = 0xFF79D5B4; bottom = 0xFF25856F; break;
                case "radio": top = 0xFF9EBDEB; bottom = 0xFF586DAD; break;
                case "calls": top = 0xFF9ADB78; bottom = 0xFF338D59; break;
                case "apps": top = 0xFF9EA8FA; bottom = 0xFF6262BA; break;
                case "settings": top = 0xFFB7CFDB; bottom = 0xFF627F98; break;
                case "notes": top = 0xFFFFDF8A; bottom = 0xFFCE9A42; break;
                case "calculator": top = 0xFF93C7DF; bottom = 0xFF427A9F; break;
                case "alarm": top = 0xFFFFAD88; bottom = 0xFFD26964; break;
                case "bluetooth": top = 0xFF82BDFF; bottom = 0xFF3D65C2; break;
                default: top = 0xFF86D9CE; bottom = 0xFF337F99;
            }
            badge = new LinearGradient(8, 4, 36, 44, top, bottom, Shader.TileMode.CLAMP);
        }

        @Override public int getIntrinsicWidth() { return intrinsic; }
        @Override public int getIntrinsicHeight() { return intrinsic; }

        @Override public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) return;
            int save = canvas.save();
            canvas.clipRect(bounds);
            float scale = Math.min(bounds.width(), bounds.height()) / 48f;
            canvas.translate(bounds.exactCenterX() - 24 * scale,
                    bounds.exactCenterY() - 24 * scale);
            canvas.scale(scale, scale);
            rect.set(6, 39, 42, 47);
            canvas.drawOval(rect, ink(0x38000B20));
            rect.set(4, 3, 44, 43);
            ink(Color.WHITE).setShader(badge);
            canvas.drawRoundRect(rect, 12, 12, paint);
            box(canvas, 0x27FFFFFF, 8, 6, 40, 17, 8);
            glyph(canvas);
            canvas.restoreToCount(save);
        }

        private void glyph(Canvas c) {
            switch (id) {
                case "entertainment":
                    box(c, WHITE, 10, 17, 38, 31, 6);
                    line(c, 0xFF6B4EAA, 2.8f, 16, 21, 16, 27);
                    line(c, 0xFF6B4EAA, 2.8f, 13, 24, 19, 24);
                    circle(c, 0xFFE8739C, 30, 21, 2.2f);
                    circle(c, 0xFF65BAA5, 33, 26, 2.2f);
                    break;
                case "internet":
                    circle(c, WHITE, 24, 23, 13);
                    circle(c, 0xFF277EA8, 24, 23, 10.5f);
                    rect.set(18, 12.5f, 30, 33.5f);
                    ink(0xFFB8F4D6); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(1.7f);
                    c.drawOval(rect, paint);
                    line(c, 0xFFB8F4D6, 1.7f, 13, 23, 35, 23);
                    line(c, 0xFFB8F4D6, 1.5f, 16, 17, 32, 17);
                    line(c, 0xFFB8F4D6, 1.5f, 16, 29, 32, 29);
                    break;
                case "camera":
                    box(c, WHITE, 10, 16, 38, 32, 4);
                    box(c, WHITE, 15, 12, 24, 18, 2);
                    circle(c, DARK, 25, 24, 7);
                    circle(c, 0xFF63BADB, 25, 24, 4.5f);
                    circle(c, 0xFFCEF4FF, 23.8f, 22.8f, 1.6f);
                    box(c, 0xFFFFD97C, 32, 19, 35, 21, 0.8f);
                    break;
                case "messaging":
                    box(c, WHITE, 10, 15, 38, 33, 3);
                    line(c, 0xFFD29B37, 1.8f, 11, 16, 24, 26, 37, 16);
                    line(c, 0xFFE4BF71, 1.5f, 11, 32, 20, 25);
                    line(c, 0xFFE4BF71, 1.5f, 37, 32, 28, 25);
                    break;
                case "media":
                    line(c, WHITE, 3, 20, 30, 20, 15, 33, 12, 33, 27);
                    line(c, WHITE, 3, 20, 19, 33, 16);
                    rect.set(12, 27, 21, 34); c.drawOval(rect, ink(WHITE));
                    rect.set(25, 24, 34, 31); c.drawOval(rect, ink(WHITE));
                    break;
                case "files":
                    box(c, 0xFFFFF2B7, 10, 13, 23, 23, 2);
                    box(c, 0xFFF4E4AC, 10, 17, 37, 33, 2);
                    polygon(c, WHITE, 10, 21, 39, 21, 35, 34, 8, 34);
                    line(c, 0xFFE1B85C, 1.7f, 15, 26, 31, 26);
                    break;
                case "organizer":
                    box(c, WHITE, 12, 12, 36, 35, 3);
                    box(c, 0xFFAD516B, 12, 12, 36, 20, 2);
                    line(c, WHITE, 2.5f, 18, 10, 18, 15);
                    line(c, WHITE, 2.5f, 30, 10, 30, 15);
                    for (int row = 0; row < 2; row++) {
                        for (int col = 0; col < 3; col++)
                            box(c, 0xFFB87585, 17 + col * 5, 24 + row * 5,
                                    20 + col * 5, 27 + row * 5, 0.7f);
                    }
                    break;
                case "contacts":
                    box(c, WHITE, 12, 10, 35, 36, 3);
                    box(c, 0xFFC6F2DB, 12, 10, 17, 36, 2);
                    circle(c, 0xFF368A78, 26, 19, 4);
                    rect.set(19, 25, 33, 33); c.drawOval(rect, ink(0xFF368A78));
                    line(c, 0xFFD6FFF1, 2.5f, 35, 17, 37, 17);
                    line(c, 0xFFD6FFF1, 2.5f, 35, 24, 37, 24);
                    break;
                case "radio":
                    line(c, WHITE, 2, 29, 16, 35, 9);
                    box(c, WHITE, 10, 17, 38, 34, 4);
                    circle(c, 0xFF647BA9, 19, 26, 5);
                    circle(c, 0xFFBBCDEF, 19, 26, 2.3f);
                    line(c, 0xFF647BA9, 2, 28, 23, 33, 23);
                    line(c, 0xFF647BA9, 2, 28, 28, 33, 28);
                    break;
                case "calls":
                    path.reset();
                    path.moveTo(14, 12); path.lineTo(20, 15); path.lineTo(18, 21);
                    path.cubicTo(21, 26, 23, 28, 28, 30);
                    path.lineTo(33, 27); path.lineTo(37, 32);
                    path.cubicTo(32, 43, 13, 29, 11, 21);
                    path.cubicTo(9, 17, 11, 14, 14, 12); path.close();
                    c.drawPath(path, ink(WHITE));
                    line(c, 0xFFD6FFB5, 2, 26, 13, 34, 13, 34, 21);
                    line(c, 0xFFD6FFB5, 2, 27, 20, 34, 13);
                    break;
                case "apps":
                    box(c, WHITE, 12, 11, 23, 22, 3);
                    box(c, 0xFFD8D7FF, 26, 11, 37, 22, 3);
                    box(c, 0xFFCAEADF, 12, 25, 23, 36, 3);
                    box(c, 0xFFFFDB99, 26, 25, 37, 36, 3);
                    break;
                case "settings":
                    for (int i = 0; i < 8; i++) {
                        int save = c.save(); c.rotate(i * 45, 24, 23);
                        box(c, WHITE, 21, 9, 27, 17, 1.2f); c.restoreToCount(save);
                    }
                    circle(c, WHITE, 24, 23, 10);
                    circle(c, 0xFF627F98, 24, 23, 5);
                    circle(c, 0xFFCCE2EF, 24, 23, 2.2f);
                    break;
                case "notes":
                    box(c, WHITE, 13, 10, 35, 36, 2);
                    line(c, 0xFFC9AE6C, 1.5f, 18, 18, 30, 18);
                    line(c, 0xFFC9AE6C, 1.5f, 18, 23, 30, 23);
                    line(c, 0xFFC9AE6C, 1.5f, 18, 28, 25, 28);
                    line(c, 0xFF56677D, 3.2f, 28, 31, 38, 19);
                    polygon(c, 0xFFFFD27A, 26, 35, 27, 30, 30, 32);
                    break;
                case "calculator":
                    box(c, WHITE, 13, 9, 35, 37, 3);
                    box(c, 0xFF436D85, 16, 12, 32, 20, 1);
                    line(c, 0xFFBDEBCC, 1.4f, 24, 17, 29, 17);
                    for (int row = 0; row < 2; row++) {
                        for (int col = 0; col < 3; col++)
                            box(c, col == 2 ? 0xFFE1A159 : 0xFF86ABBD,
                                    16 + col * 6, 24 + row * 6,
                                    20 + col * 6, 28 + row * 6, 0.8f);
                    }
                    break;
                case "alarm":
                    circle(c, WHITE, 24, 24, 11);
                    circle(c, 0xFFE88E77, 24, 24, 8.5f);
                    line(c, WHITE, 2, 24, 17, 24, 24, 29, 27);
                    line(c, WHITE, 3, 12, 14, 16, 10);
                    line(c, WHITE, 3, 32, 10, 36, 14);
                    line(c, WHITE, 2.5f, 17, 33, 15, 36);
                    line(c, WHITE, 2.5f, 31, 33, 33, 36);
                    break;
                case "bluetooth":
                    line(c, WHITE, 2.3f, 17, 16, 32, 29, 24, 36, 24, 10,
                            32, 17, 17, 30);
                    break;
                default:
                    circle(c, 0xFFCAFFF0, 24, 23, 11);
                    circle(c, 0xFF3A8E9B, 24, 23, 8);
                    line(c, WHITE, 2.3f, 17, 30, 31, 16, 24, 16);
                    line(c, WHITE, 2.3f, 31, 16, 31, 23);
            }
        }
    }
}
