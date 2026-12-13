package dev.k770.nativeui;
import android.app.Activity;
import android.graphics.Canvas;
import android.os.Bundle;
import java.util.List;
public final class SonyUi {
    public final Activity activity = new Activity();
    public final NativeArtwork artwork = new NativeArtwork();
    public int focus;
    public List<String> more;
    public long motionTime() { return -1; }
    public void securityRows(Canvas canvas, String title, String[] labels, int[] icons, int selected,
                             String left, String right) {
        if (labels.length != icons.length || selected >= labels.length) throw new AssertionError(title);
        focus = selected;
    }
    public void messageMore(Canvas canvas, List<String> rows, int selected, String left, String right) {
        more = rows;
    }
    public void text(Canvas canvas, String text, float x, float y, int size, int color) {
        canvas.labels.put((int)y, text);
    }
    public int exits, drawers;
    public void invalidate() {}
    public void exit() { exits++; }
    public void open(String id, Bundle args) {
        if (!"AndroidAppsFromApplications".equals(id) || !args.isEmpty()) throw new AssertionError(id);
        drawers++;
    }
}
