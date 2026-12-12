package dev.k770.nativeui.tips;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Setup wizard > Tips and tricks. The tutorial is read-only. */
public final class SonyTipsApp implements SonyApp {
    private final SonyUi ui;
    private final TipsBook book = new TipsBook();
    private final Paint slider = new Paint();
    private TipsBook.Page cached;
    private String heading;
    private List<String> lines;

    public SonyTipsApp(SonyUi ui) { this.ui = ui; }

    @Override public String appId() { return "tips"; }
    @Override public boolean drawsOverStatus() { return true; }

    @Override public boolean open(String entry, Bundle arguments) {
        if (!"TipsTricks_Id".equals(entry)) return false;
        book.restore(0, 0);
        ui.invalidate();
        return true;
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (book.key(key, repeat)) ui.exit();
        return true;
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putInt("page", book.index());
        state.putInt("scroll", book.scroll());
        return state;
    }

    @Override public void restore(Bundle state) {
        if (state == null) book.restore(0, 0);
        else book.restore(state.getInt("page"), state.getInt("scroll"));
    }

    @Override public void draw(Canvas canvas) throws IOException {
        TipsBook.Page page = book.page();
        if (cached != page) {
            heading = ui.artwork.resources.textSlot(page.title);
            lines = page.lines(ui.artwork.resources.language());
            cached = page;
        }
        canvas.drawBitmap(ui.artwork.icon(book.progressIcon()), 0, 2, null);
        ui.centered(canvas, heading, 52, 22, ui.artwork.color("Title_text"));
        int saved = canvas.save();
        try {
            canvas.clipRect(0, 64, page.thumbHeight == 0 ? 240 : 231, 290);
            canvas.translate(0, -24 * book.scroll());
            int color = ui.artwork.color("Text");
            if (book.last()) {
                int row = 0;
                for (TipsBook.Paragraph block : page.paragraphs) {
                    // The icon is vertically centered alongside its entire paragraph.
                    canvas.drawBitmap(ui.artwork.icon(block.icon), 1, 64 + row*24 + block.breaks.length*12, null);
                    row += block.breaks.length + 1;
                }
                for (int i = 0; i < lines.size(); i++)
                    ui.text(canvas, lines.get(i), 26, 83 + i*24, 22, color);
            } else {
                canvas.translate(page.thumbHeight == 0 ? -1 : -5, 0);
                for (int i = 0; i < lines.size(); i++)
                    ui.centered(canvas, lines.get(i), 83 + i*24, 22, color);
            }
        } finally {
            canvas.restoreToCount(saved);
        }
        if (page.thumbHeight > 0) drawSlider(canvas, page);
        String exit = ui.text("Exit");
        if (book.last()) ui.softkeys(canvas, exit, "");
        else ui.softkeys(canvas, ui.text("Continue"), exit);
    }

    private void drawSlider(Canvas canvas, TipsBook.Page page) throws IOException {
        int top = 65 + (224 - page.thumbHeight) * book.scroll() / page.maxScroll();
        int bottom = top + page.thumbHeight;
        int color = ui.artwork.color("Scrollbar_slider");
        slider.setColor(bevel(color, 0.70f));
        canvas.drawRect(232, top, 239, bottom, slider);
        slider.setColor(bevel(color, 1.11f));
        canvas.drawRect(232, top, 238, bottom - 1, slider);
        slider.setColor(color);
        canvas.drawRect(233, top + 1, 238, bottom - 1, slider);
    }

    private static int bevel(int color, float scale) {
        return Color.rgb(Math.min(255, Math.round(Color.red(color) * scale)),
                Math.min(255, Math.round(Color.green(color) * scale)),
                Math.min(255, Math.round(Color.blue(color) * scale)));
    }
}
