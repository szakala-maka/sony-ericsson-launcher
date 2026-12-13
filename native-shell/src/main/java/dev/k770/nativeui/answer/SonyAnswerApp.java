package dev.k770.nativeui.answer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Two launcher-only call settings. Neither route performs a call action. */
public final class SonyAnswerApp implements SonyApp {
    private static final String ANY_KEY = "any-key", PLAY_NAME = "play-name";
    private static final int CHECKED = 58914, EMPTY = 60983;
    private static final int[] ANSWER = {39, 3496, 3500}, PLAY = {2244, 2242};
    private final SonyUi ui;
    private boolean playback;
    private int row;

    public SonyAnswerApp(SonyUi ui) { this.ui = ui; }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("sony-answer-v1", Context.MODE_PRIVATE);
    }

    public static boolean anyKey(Context context) {
        return prefs(context).getBoolean(ANY_KEY, false);
    }

    static boolean playName(Context context) {
        return prefs(context).getBoolean(PLAY_NAME, false);
    }

    private int checked() {
        if (playback) return playName(ui.activity) ? 0 : 1;
        return anyKey(ui.activity) ? 1 : 0;
    }

    @Override public String appId() { return "answer"; }

    @Override public boolean open(String id, Bundle args) {
        if ("Settings_AnswerMode_Id".equals(id)) playback = false;
        else if ("VoiceControl_CallerIdPlayBack_Id".equals(id)) playback = true;
        else return false;
        row = checked();
        return true;
    }

    @Override public void draw(Canvas canvas) throws IOException {
        int[] slots = playback ? PLAY : ANSWER;
        String[] labels = new String[slots.length];
        int[] icons = new int[slots.length];
        int current = checked();
        for (int i = 0; i < slots.length; i++) {
            labels[i] = ui.artwork.language.slot(slots[i]);
            icons[i] = i == current ? CHECKED : EMPTY;
        }
        // The narrow bar, radio origins and divider match settings-deep-b 277/279.
        ui.securityRows(canvas, ui.artwork.language.slot(playback ? 7898 : 3495),
                labels, icons, row, ui.artwork.language.slot(2270), "");
        int ink = ui.artwork.color("Text");
        if (playback) {
            ui.centered(canvas, "Speaks saved names aloud", 170, 17, ink);
            ui.centered(canvas, "once per incoming call.", 191, 17, ink);
            ui.centered(canvas, "Requires Contacts access,", 216, 16, ink);
            ui.centered(canvas, "default dialer, offline voice.", 235, 16, ink);
            ui.centered(canvas, "Skips hidden IDs, lock screen,", 260, 16, ink);
            ui.centered(canvas, "silent mode and DND.", 279, 16, ink);
        } else {
            ui.centered(canvas, "Automatic is unavailable.", 203, 17, ink);
            ui.centered(canvas, "Any key adds 0-9, * and", 233, 17, ink);
            ui.centered(canvas, "the arrow keys on the", 254, 17, ink);
            ui.centered(canvas, "launcher call screen only.", 275, 17, ink);
        }
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (key == END) return false;
        if (key == UP || key == DOWN) {
            row = 1 - row; // Automatic remains visible but cannot receive focus.
            ui.invalidate();
        } else if (repeat == 0 && (key == SELECT || key == LSK)) {
            prefs(ui.activity).edit().putBoolean(playback ? PLAY_NAME : ANY_KEY,
                    playback ? row == 0 : row == 1).apply();
            ui.exit();
        } else if (key == BACK || key == RSK) ui.exit();
        return true;
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putBoolean("playback", playback);
        state.putInt("row", row);
        return state;
    }

    @Override public void restore(Bundle state) {
        playback = state != null && state.getBoolean("playback");
        row = state == null ? checked() : state.getInt("row", checked());
        if (row < 0 || row > 1) row = checked();
    }
}
