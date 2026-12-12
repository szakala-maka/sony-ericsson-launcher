package dev.k770.nativeui.demo;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** The menu and restored shell always land on the Play prompt. */
public final class SonyDemoApp implements SonyApp {
    private final SonyUi ui;
    private boolean launching, unavailable;

    public SonyDemoApp(SonyUi ui) { this.ui = ui; }

    @Override public String appId() { return "demo"; }

    @Override public boolean open(String entry, Bundle arguments) {
        if (!"DemoMode_Id".equals(entry)) return false;
        launching = unavailable = false;
        ui.invalidate();
        return true;
    }

    @Override public void resume() { launching = false; }

    @Override public void draw(Canvas canvas) throws IOException {
        ui.title(canvas, ui.label("MENU_PROMOTION_VIDEO_TXT"));
        Bitmap icon = ui.artwork.icon("ENTERTAINMENT_MENU_DEMOTOUR_ICN");
        canvas.drawBitmap(icon, 120 - icon.getWidth()/2, 132 - icon.getHeight()/2, null);
        int color = ui.artwork.color("Text");
        ui.centered(canvas, unavailable ? "Cannot open video" : "Demo tour.mp4", 183, 22, color);
        if (!unavailable) ui.centered(canvas, "0:32", 210, 18, color);
        ui.softkeys(canvas, ui.text("Play"), ui.text("Back"));
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (repeat != 0 || launching) return true;
        if (key == BACK || key == RSK || key == END) {
            ui.exit();
        } else if (key == SELECT || key == LSK || unicode == '5') {
            launching = true;
            unavailable = false;
            try {
                ui.activity.startActivity(new Intent(ui.activity, DemoActivity.class)
                        .putExtra(DemoSession.EXTRA_PLAY, DemoSession.issuePlay()));
            } catch (ActivityNotFoundException | SecurityException error) {
                launching = false;
                unavailable = true;
                ui.invalidate();
            }
        }
        return true;
    }
}
