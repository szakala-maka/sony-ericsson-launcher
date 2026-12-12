package dev.k770.nativeui.status;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/** Settings > General > Phone status, measured from third/048-phone-status. */
public final class SonyStatusApp implements SonyApp {
    private static final String ENTRY = "Settings_Status_Id", CONTROLS = "statusControls";
    private static final int ROWS = 9;
    private static final int SUMMARY = 0, MORE = 1, DETAILS = 2;
    private final SonyUi ui;
    private final Paint ink = new Paint();
    private AndroidStatus sample;
    private int page, selected, scroll, limit;

    public SonyStatusApp(SonyUi ui) { this.ui = ui; }

    @Override public String appId() { return "status"; }

    public static boolean supports(String id) { return ENTRY.equals(id); }

    @Override public boolean open(String id, Bundle arguments) {
        // Leave the existing settings controller in charge of all user-initiated changes.
        if (!supports(id) || (arguments != null && arguments.getBoolean(CONTROLS))) return false;
        page = SUMMARY;
        selected = scroll = limit = 0;
        sample = null;
        return true;
    }

    @Override public void resume() {
        sample = AndroidStatus.read(ui.activity);
        ui.invalidate();
    }

    private String field(int slot) throws IOException {
        return ui.artwork.language.slot(slot);
    }

    private String value(String text) throws IOException {
        return text == null || text.trim().isEmpty() ? ui.text("Not available") : text;
    }

    private String summary() throws IOException {
        String free = sample.freeBytes < 0 ? value(null) : sample.freeBytes / 1_000_000L + " MB " + field(7001);
        String battery = sample.percent < 0 ? value(null) : sample.percent + "%";
        String profile = "Normal".equals(sample.profile) || "Silent".equals(sample.profile)
            ? ui.text(sample.profile) : value(sample.profile);
        return field(6995) + " " + profile + "\n" +
            field(7003) + " " + value(sample.model) + "\n" +
            field(6998) + "\n" + free + "\n" + field(6993) + " " + battery;
    }

    private String details() throws IOException {
        return ui.text("Network") + ": " + value(sample.network) +
            "\nAndroid " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")" +
            "\nRinger mode: " + value(sample.profile) +
            "\nPhone memory shows storage available on the Android data volume.";
    }

    @Override public void draw(Canvas canvas) throws IOException {
        if (sample == null) return; // Host calls resume after opening or restoring.
        boolean detail = page == DETAILS;
        ui.title(canvas, detail ? ui.text("Details") : ui.label("MENU_PHONE_STATUS_TXT"));
        panel(canvas, detail ? details() : summary());
        ui.softkeys(canvas, ui.text("OK"), detail ? "" : ui.text("More"));
        if (page == MORE) {
            ui.messageMore(canvas, Arrays.asList(ui.text("Details"), ui.text("Settings"), ui.text("Refresh")),
                selected, ui.text("Select"), "");
        }
    }

    private void panel(Canvas c, String text) throws IOException {
        // Separate translucent edges keep the original navigation art visible through the panel.
        ink.setColor(0x66000000);
        c.drawRect(231, 70, 232, 284, ink);
        c.drawRect(7, 284, 232, 285, ink);
        ink.setColor(0xb3000000);
        c.drawRect(6, 69, 231, 70, ink);
        c.drawRect(6, 70, 7, 283, ink);
        c.drawRect(230, 70, 231, 283, ink);
        c.drawRect(6, 283, 231, 284, ink);
        ink.setColor(0xccf6f6f6);
        c.drawRect(7, 70, 230, 283, ink);

        List<String> lines = ui.wrap(text, 22, 219);
        if (lines.size() > ROWS) lines = ui.wrap(text, 22, 211);
        limit = Math.max(0, lines.size() - ROWS);
        scroll = Math.min(scroll, limit);
        int save = c.save();
        c.clipRect(8, 70, limit > 0 ? 221 : 230, 283);
        for (int i = 0; i < ROWS && i + scroll < lines.size(); i++)
            ui.text(c, lines.get(i + scroll), 9, 90 + 24 * i, 22, Color.BLACK);
        c.restoreToCount(save);
        if (limit > 0) {
            int height = Math.max(12, 211 * ROWS / lines.size());
            int top = 71 + (211 - height) * scroll / limit;
            ink.setColor(ui.artwork.color("Scrollbar_background"));
            c.drawRect(221, 70, 230, 283, ink);
            ink.setColor(ui.artwork.color("Scrollbar_slider"));
            c.drawRect(222, top, 229, top + height, ink);
        }
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (repeat != 0 && key != UP && key != DOWN) return true;
        boolean ok = key == SELECT || key == LSK;
        if (key == END) {
            ui.exit();
        } else if (page == MORE) {
            if (key == UP || key == DOWN) selected = (selected + (key == UP ? 2 : 1)) % 3;
            else if (key == BACK || key == RSK) page = SUMMARY;
            else if (ok) {
                page = SUMMARY;
                if (selected == 0) {
                    page = DETAILS;
                    scroll = limit = 0;
                } else if (selected == 1) {
                    Bundle args = new Bundle();
                    args.putBoolean(CONTROLS, true);
                    ui.open(ENTRY, args);
                } else resume();
            }
        } else if (key == UP || key == DOWN) {
            scroll = Math.max(0, Math.min(limit, scroll + (key == UP ? -1 : 1)));
        } else if (page == SUMMARY && (key == RSK || key == MENU)) {
            selected = 0;
            page = MORE;
        } else if (ok || key == BACK || key == RSK) {
            if (page == SUMMARY) ui.exit();
            else {
                page = SUMMARY;
                scroll = limit = 0;
            }
        }
        ui.invalidate();
        return true;
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putInt("page", page);
        state.putInt("selected", selected);
        state.putInt("scroll", scroll);
        return state;
    }

    @Override public void restore(Bundle state) {
        open(ENTRY, null);
        if (state == null) return;
        int saved = state.getInt("page");
        if (saved == MORE || saved == DETAILS) page = saved;
        selected = Math.max(0, Math.min(2, state.getInt("selected")));
        scroll = Math.max(0, state.getInt("scroll"));
    }
}
