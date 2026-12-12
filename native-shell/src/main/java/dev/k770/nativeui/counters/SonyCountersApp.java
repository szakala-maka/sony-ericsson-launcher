package dev.k770.nativeui.counters;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.CancellationSignal;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Time & cost, measured from settings-deep-b steps 266, 267 and 270. */
public final class SonyCountersApp implements SonyApp {
    public static final String CALLS = "UICLH_MenuItem_CallInfo_CallTime";
    public static final String MESSAGES = "UICLH_MenuItem_CallInfo_SMSCounter";
    private static final int CALL_REQUEST = 4820, SMS_REQUEST = 4821;
    private enum Page { LOADING, ACCESS, REQUESTING, ERROR, SUMMARY, MORE, CONFIRM }

    private final SonyUi ui;
    private final CounterSource source;
    private final Paint ink = new Paint();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private CancellationSignal signal;
    private Future<?> job;
    private int generation, selected;
    private boolean calls, active;
    private Page page = Page.LOADING;
    private CounterTotals totals;

    public SonyCountersApp(SonyUi ui) { this(ui, new AndroidCounters(ui.activity)); }

    SonyCountersApp(SonyUi ui, CounterSource source) {
        this.ui = ui;
        this.source = source;
    }

    @Override public String appId() { return "counters"; }

    public static boolean supports(String id) { return CALLS.equals(id) || MESSAGES.equals(id); }

    @Override public boolean open(String id, Bundle args) {
        if (!supports(id)) return false;
        pause();
        calls = CALLS.equals(id);
        return true;
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putBoolean("calls", calls);
        return state;
    }

    @Override public void restore(Bundle state) {
        open(state != null && state.getBoolean("calls") ? CALLS : MESSAGES, null);
    }

    @Override public void resume() {
        if (active) return;
        active = true;
        reload();
    }

    private void cancel() {
        generation++;
        if (signal != null) signal.cancel();
        if (job != null) job.cancel(true);
        signal = null;
        job = null;
    }

    @Override public void pause() {
        active = false;
        cancel();
        totals = null;
        page = Page.LOADING;
    }

    @Override public void destroy() {
        pause();
        worker.shutdownNow();
    }

    /** Main-thread readiness for isolated LCD tests, including access and error pages. */
    public boolean ready() { return active && page != Page.LOADING && page != Page.REQUESTING; }

    private void reload() {
        cancel();
        totals = null;
        selected = 0;
        page = source.granted(calls) ? Page.LOADING : Page.ACCESS;
        ui.invalidate();
        if (page != Page.LOADING) return;

        final int version = generation;
        final boolean readCalls = calls;
        final CancellationSignal token = new CancellationSignal();
        signal = token;
        job = worker.submit(() -> {
            CounterTotals result;
            try {
                result = source.read(readCalls, token);
            } catch (RuntimeException unavailable) {
                result = null;
            }
            if (token.isCanceled()) return;
            final CounterTotals snapshot = result;
            ui.activity.runOnUiThread(() -> {
                if (!active || version != generation) return;
                job = null;
                signal = null;
                if (!source.granted(calls)) page = Page.ACCESS;
                else if (snapshot == null) page = Page.ERROR;
                else {
                    totals = snapshot;
                    page = Page.SUMMARY;
                }
                ui.invalidate();
            });
        });
    }

    private int requestCode() { return calls ? CALL_REQUEST : SMS_REQUEST; }

    @Override public void permissionResult(int request, String[] permissions, int[] grants) {
        // The launcher fans results out to all apps. On pause, resume does its own fresh check.
        if (active && request == requestCode() && page == Page.REQUESTING) reload();
    }

    private CounterTotals.Reset target() {
        if (!calls) return CounterTotals.Reset.MESSAGES;
        return selected == 0 ? CounterTotals.Reset.TOTAL : CounterTotals.Reset.OUTGOING;
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (key == END) return false;
        if (!active || repeat != 0) return true;
        boolean ok = key == SELECT || key == LSK;
        if (page == Page.CONFIRM) {
            if (key == BACK || key == RSK) page = calls ? Page.MORE : Page.SUMMARY;
            else if (key == LSK) {
                source.reset(target(), System.currentTimeMillis());
                reload();
            }
        } else if (page == Page.MORE) {
            if (key == BACK || key == RSK) page = Page.SUMMARY;
            else if (key == UP || key == DOWN) selected = 1 - selected;
            else if (ok) page = Page.CONFIRM;
        } else if (key == BACK) {
            return false;
        } else if (page == Page.SUMMARY) {
            if (ok) ui.exit();
            else if (key == RSK || key == MENU) {
                selected = 0;
                page = calls ? Page.MORE : Page.CONFIRM;
            }
        } else if (key == RSK) {
            ui.exit();
        } else if (page == Page.ACCESS && key == LSK) {
            page = Page.REQUESTING;
            try {
                source.request(calls, requestCode());
            } catch (RuntimeException unavailable) {
                page = Page.ERROR;
            }
        } else if (page == Page.ERROR && ok) reload();
        ui.invalidate();
        return true;
    }

    private String slot(int id) throws IOException { return ui.artwork.language.slot(id); }

    @Override public void draw(Canvas c) throws IOException {
        String title = ui.label(calls ? "MENU_CALL_TIMERS_TXT" : "MESSAGES_COUNTER_TXT");
        switch (page) {
            case ACCESS:
                String kind = calls ? "call history" : "sent SMS and MMS";
                String omitted = calls ? "Phone numbers" : "Addresses and content";
                ui.message(c, title, "Allow access to " + kind + " for these counters?\n" +
                    omitted + " are never read.", 0, ui.text("Allow"), ui.text("No"));
                return;
            case ERROR:
                ui.message(c, title, "Android history unavailable.", 0, ui.text("Retry"), ui.text("Back"));
                return;
            case LOADING:
            case REQUESTING:
                ui.message(c, title, ui.text("Please wait"), 0, "", ui.text("Back"));
                return;
            case CONFIRM:
                String what = calls ? slot(selected == 0 ? 5680 : 5679) : ui.text("Reset");
                ui.message(c, title, what + "?\nOnly the local counter changes. Android history is kept.",
                    0, ui.text("Yes"), ui.text("No"));
                return;
            default:
                ui.title(c, title);
                panel(c);
                if (page == Page.MORE) {
                    ink.setColor(0x66cfd8d3);
                    c.drawRect(0, 28, 240, 290, ink);
                    ui.messageMore(c, Arrays.asList(slot(5680), slot(5679)), selected, ui.text("Select"), "");
                } else ui.softkeys(c, ui.text("OK"), ui.text(calls ? "More" : "Reset"));
        }
    }

    private void panel(Canvas c) throws IOException {
        // Same translucent panel and 22 px text as Phone status.
        ink.setColor(0x66000000);
        c.drawRect(231, 70, 232, 284, ink);
        c.drawRect(7, 284, 232, 285, ink);
        ink.setColor(0xb3000000);
        c.drawRect(6, 69, 231, 70, ink);
        c.drawRect(6, 70, 7, 283, ink);
        c.drawRect(230, 70, 231, 283, ink);
        c.drawRect(6, 283, 231, 284, ink);
        ink.setColor(0xccf6f6f6);
        int save = c.save();
        c.clipRect(7, 70, 230, 283);
        c.drawRect(7, 70, 230, 283, ink);
        if (calls) {
            timer(c, 90, slot(5677), totals.last);
            timer(c, 139, slot(5683), totals.total);
            timer(c, 188, slot(5678), totals.outgoing);
        } else {
            ui.text(c, slot(5141), 9, 90, 22, Color.BLACK);
            ui.text(c, Integer.toString(totals.sms), 9, 114, 22, Color.BLACK);
            ui.text(c, slot(5140), 9, 138, 22, Color.BLACK);
            ui.text(c, totals.mms < 0 ? "Unavailable" : Integer.toString(totals.mms), 9, 162, 22, Color.BLACK);
        }
        if (totals.limited) {
            ui.text(c, "Partial history", 9, 250, 18, Color.BLACK);
            ui.text(c, "Latest " + CounterTotals.LIMIT + (calls ? " calls" : " per type"), 9, 272, 18, Color.BLACK);
        }
        c.restoreToCount(save);
    }

    private void timer(Canvas c, int baseline, String label, long seconds) throws IOException {
        ui.text(c, label, 9, baseline, 22, Color.BLACK);
        c.drawBitmap(ui.artwork.icon(62209), 9, baseline + 7, null);
        ui.text(c, CounterTotals.duration(seconds), 41, baseline + 25, 22, Color.BLACK);
    }

}
