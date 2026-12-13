package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** The radio dot stays on the installed tone while focus moves for preview. */
final class MessageToneView {
    private final SonyUi ui;

    MessageToneView(SonyUi ui) {
        this.ui = ui;
    }

    void draw(Canvas c, String title, List<String> labels, int selected, int checked,
              String left, String right) throws IOException {
        String[] rows = labels.toArray(new String[0]);
        int[] icons = new int[rows.length];
        for (int i = 0; i < rows.length; i++) {
            icons[i] = i == checked ? 58914 : 60983;
        }
        ui.securityRows(c, title, rows, icons, selected, left, right);
    }
}
