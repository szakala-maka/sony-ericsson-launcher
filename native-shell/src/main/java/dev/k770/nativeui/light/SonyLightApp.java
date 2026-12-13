package dev.k770.nativeui.light;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.PhoneLanguage;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.light.LightBackend.State;
import java.io.IOException;

public final class SonyLightApp implements SonyApp {
    private final SonyUi ui;
    private final LightSession session;
    private int selected;

    public SonyLightApp(SonyUi ui) {
        this(ui, new CameraLightBackend(ui.activity));
    }

    public SonyLightApp(SonyUi ui, LightBackend backend) {
        this(ui, backend, LightSession.MINUTE);
    }

    public SonyLightApp(SonyUi ui, LightBackend backend, long timedMillis) {
        this.ui = ui;
        Handler main = new Handler(Looper.getMainLooper());
        session = new LightSession(backend, new LightSession.Timer() {
            public void schedule(Runnable action, long millis) { main.postDelayed(action, millis); }
            public void cancel(Runnable action) { main.removeCallbacks(action); }
        }, timedMillis, ui::invalidate);
    }

    @Override public String appId() { return "light"; }

    @Override public boolean open(String id, Bundle arguments) {
        if (!"Menu_FlashLight".equals(id)) return false;
        session.stop();
        selected = LightSession.TIMED;
        return true;
    }

    @Override public void draw(Canvas canvas) throws IOException {
        PhoneLanguage language = ui.artwork.language;
        String[] rows = {language.slot(5462), language.slot(2244), language.slot(2242)};
        int[] icons = {60983, 60983, 60983};
        icons[session.checked()] = 58914;
        String footer = "";
        if (session.pending()) footer = language.slot(2250);
        else if (session.state() == State.IN_USE) footer = language.slot(296);
        else if (session.state() == State.UNAVAILABLE) footer = language.slot(3018);
        else if (session.state() == State.DENIED) footer = language.slot(5101);
        ui.choiceRows(canvas, ui.label("MENU_FLASH_LIGHT_TXT"), rows, icons, selected, 0,
                language.slot(2270), language.slot(2976), footer);
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        switch (key) {
            case UP: selected = (selected + 2) % 3; break;
            case DOWN: selected = (selected + 1) % 3; break;
            case SELECT: case LSK:
                if (repeat == 0) session.select(selected);
                break;
            case RSK: case BACK:
                if (repeat == 0) { session.stop(); ui.exit(); }
                break;
            case END: session.stop(); return false;
            default: return false;
        }
        return true;
    }

    @Override public void pause() { session.stop(); }
    @Override public void destroy() { session.stop(); }

    @Override public void permissionResult(int request, String[] permissions, int[] grants) {
        if (request != CameraLightBackend.REQUEST_CAMERA) return;
        // The permission dialog can pause the activity. Require another Select even on grant.
        session.permissionResult(permissions.length == 1 && Manifest.permission.CAMERA.equals(permissions[0])
                && grants.length == 1 && grants[0] == PackageManager.PERMISSION_GRANTED);
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putInt("selected", selected);
        return state;
    }

    @Override public void restore(Bundle state) {
        session.stop();
        int row = state == null ? 0 : state.getInt("selected");
        selected = row >= 0 && row <= LightSession.OFF ? row : LightSession.TIMED;
    }
}
