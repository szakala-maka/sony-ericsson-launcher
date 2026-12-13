package dev.k770.nativeui.mms;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Picture-message settings use the narrow highlight for both radio and checkbox lists. */
final class MmsSettingsView {
    private final SonyUi ui;

    MmsSettingsView(SonyUi ui) {
        this.ui = ui;
    }

    void draw(Canvas c, String title, String[] labels, int focus, int checked,
              boolean multi, String left, String right) throws IOException {
        int[] icons = new int[labels.length];
        for (int i = 0; i < labels.length; i++) {
            if (multi) {
                boolean marked = i < Integer.SIZE && (checked & (1 << i)) != 0;
                icons[i] = marked ? 58916 : 58912;
            } else {
                icons[i] = i == checked ? 58914 : 60983;
            }
        }
        // Keep absolute indices. SonyUi scrolls the seven visible rows around focus.
        ui.securityRows(c, title, labels, icons, focus, left, right);
    }
}
