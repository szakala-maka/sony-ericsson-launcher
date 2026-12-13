package android.graphics;

import java.util.ArrayList;
import java.util.List;

public final class Canvas {
    public final List<String> bitmaps = new ArrayList<>();

    public void drawBitmap(String bitmap, int x, int y, Object paint) {
        bitmaps.add(bitmap + " " + x + " " + y);
    }
}
