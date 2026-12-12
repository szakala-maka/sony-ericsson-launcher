package dev.k770.nativeui.idle;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import dev.k770.nativeui.settings.SonyClock;
import android.text.format.DateFormat;
import android.view.KeyEvent;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.PhoneLanguage;
import static dev.k770.nativeui.idle.IdleLabel.*;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** K770 Display settings and foreground-only standby. All rendering uses the launcher LCD. */
public final class SonyIdleApp implements SonyApp {
    private static final String START = "Settings_Greeting_Id", SAVER = "Settings_ScreenSaver_Id",
            CLOCK = "Settings_ClockSize_Id", LINES = "Display_SetLineTags_Id";
    private static final String NONE = "None", TEXT = "Text";
    private static final int PICK = 7820;
    private static final int[] DELAYS = {5, 10, 18, 30, 60};
    private enum Page { ROOT, MORE, DELAY, FOLDERS, GRID, EDIT, PREVIEW, PICKING, LOADING, IMPORT, ERROR }
    private static boolean firstLaunch = true;
    private final SonyUi ui;
    private final PhoneLanguage language;
    private final IdleLabel.Slots slots;
    private final SharedPreferences prefs;
    private final IdlePictures images;
    private final IdleStandby standby;
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Page page = Page.ROOT, from = Page.ROOT;
    private String route = START;
    private IdleLabel error;
    private int row, more, folder, grid, delay, generation;
    private SonyEditor editor;
    private long previewStart, frameTime;
    private IdlePictures.Import pending;
    private boolean destroyed, overlayVisible, fromFiles;

    public SonyIdleApp(SonyUi ui) {
        this.ui = ui;
        language = ui.artwork.language;
        slots = language::slot;
        prefs = ui.activity.getSharedPreferences("sony-idle", Context.MODE_PRIVATE);
        images = new IdlePictures(ui.activity.getApplicationContext());
        // Default is checked on factory settings, but playback needs an explicit choice.
        standby = new IdleStandby(firstLaunch && prefs.contains(START) && !NONE.equals(value(START)));
        firstLaunch = false;
        ink.setTypeface(ui.artwork.regular);
        ink.setFontFeatureSettings("kern=0,liga=0");
    }

    @Override public String appId() { return "idle"; }

    public static boolean supports(String id) {
        return START.equals(id) || SAVER.equals(id) || CLOCK.equals(id) || LINES.equals(id);
    }

    private String value(String id) {
        return prefs.getString(id, START.equals(id) ? IdlePictures.DEFAULT : NONE);
    }

    private String customName() { return START.equals(route) ? "idle-start.png" : "idle-saver.png"; }
    private String line(int i) { return prefs.getString("line" + i, ""); }
    private int visibleLine() { return prefs.getInt("visible", -1); }
    private int delayIndex() { return prefs.getInt("delay", 2); }
    public int clockSize() {
        return prefs.getBoolean("large", false) ? (SonyClock.wide(ui.activity) ? 100 : 75) : 22;
    }

    public boolean drawLargeClock(Canvas c, String time) throws IOException {
        if (!prefs.getBoolean("large", false)) return false;
        largeClock(c, time, frameTime);
        return true;
    }

    private void largeClock(Canvas c, String time, long now) throws IOException {
        boolean wide = SonyClock.wide(ui.activity);
        ink.setColor(ui.artwork.color("Standby_time"));
        ink.setAlpha(96);
        ink.setShadowLayer(1, 0, -1, 0x66000000);
        ink.setTextSize(wide ? 100 : 75);
        ink.setTextScaleX(Math.min(1f, (wide ? 234f : 170f) / ink.measureText(time)));
        c.drawText(time, 3, 286, ink);
        ink.setTextScaleX(1);
        if (!wide) {
            ink.setTextSize(40);
            c.drawText(DateFormat.format("a", now).toString(), 174, 245, ink);
        }
        ink.clearShadowLayer();
    }

    public void drawLineTag(Canvas c) throws IOException {
        int selected = visibleLine();
        if (selected < 0) return;
        String name = line(selected);
        ink.setColor(ui.artwork.color("Standby_operatorname_text"));
        ink.setShadowLayer(1, 1, 1, ui.artwork.color("Standby_operatorname_outline"));
        ink.setTextSize(22);
        ink.setTextScaleX(Math.min(1f, 230f / Math.max(1, ink.measureText(name))));
        c.drawText(name, (240 - ink.measureText(name)) / 2f, 78, ink);
        ink.setTextScaleX(1);
        ink.clearShadowLayer();
    }

    private void hideOverlay() {
        if (overlayVisible) images.releaseMovie();
        overlayVisible = false;
    }

    public void resetStandby() {
        standby.reset();
        hideOverlay();
    }
    public boolean dismiss() {
        boolean handled = standby.dismiss();
        if (handled) { hideOverlay(); ui.invalidate(); }
        return handled;
    }

    public boolean consumeKey(KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (!down && event.getAction() != KeyEvent.ACTION_UP) return false;
        boolean handled = standby.key(event.getKeyCode(), down, event.getRepeatCount() > 0);
        if (handled) { hideOverlay(); ui.invalidate(); }
        return handled;
    }

    public boolean drawOverlay(Canvas c, boolean eligible, long now) throws IOException {
        frameTime = now; // Use the host frame's AM/PM, including comparison frames.
        long uptime = SystemClock.uptimeMillis();
        long delayMs = NONE.equals(value(SAVER)) ? 0 : DELAYS[delayIndex()] * 1000L;
        IdleStandby.Screen screen = standby.update(eligible, uptime,
                IdlePictures.DEFAULT.equals(value(START)) ? 2210 : 3000, delayMs);
        if (screen == IdleStandby.Screen.HOME) { hideOverlay(); return false; }
        String id = screen == IdleStandby.Screen.STARTUP ? START : SAVER;
        try {
            display(c, id, value(id), standby.elapsed(uptime));
            overlayVisible = true;
            return true;
        } catch (IOException missing) {
            // A missing user image must never lock the user out of standby after restore.
            standby.dismiss();
            if (!value(id).startsWith("idle-")) throw missing;
            prefs.edit().putString(id, NONE).apply();
            return false;
        }
    }

    private void display(Canvas c, String id, String choice, long elapsed) throws IOException {
        if (TEXT.equals(choice)) {
            c.drawColor(Color.BLACK);
            List<String> lines = ui.wrap(prefs.getString(id + "-text", ""), 22, 226);
            int y = 168 - (lines.size() - 1) * 13;
            for (String line : lines) {
                ui.centered(c, line, y, 22, Color.WHITE);
                y += 26;
            }
        } else {
            Bitmap picture = NONE.equals(choice) ? null : images.picture(choice, elapsed);
            c.drawColor(Color.BLACK);
            if (picture != null) IdlePictures.center(c, picture);
        }
    }

    @Override public boolean open(String id, Bundle args) {
        if (!supports(id) || (SAVER.equals(id) && args != null && args.getBoolean("idle-timeout"))) return false;
        standby.dismiss();
        hideOverlay();
        cancelImport();
        route = id;
        fromFiles = args!=null && args.getBoolean("fromFiles");
        page = from = Page.ROOT;
        row = checked();
        folder = more = 0;
        grid = 1;
        delay = delayIndex();
        editor = null;
        if((SAVER.equals(id)||START.equals(id))&&args!=null&&args.getString("uri")!=null)
            loadPicture(Uri.parse(args.getString("uri")));
        return true;
    }

    private int checked() {
        if (CLOCK.equals(route)) return prefs.getBoolean("large", false) ? 1 : 0;
        if (LINES.equals(route)) return Math.max(0, visibleLine());
        String current = value(route);
        if (NONE.equals(current)) return START.equals(route) ? 2 : 1;
        if (TEXT.equals(current)) return START.equals(route) ? 3 : 2;
        return IdlePictures.DEFAULT.equals(current) ? 1 : 0;
    }

    private String title() throws IOException {
        return ui.label(START.equals(route) ? "MENU_GREETING_TXT" : SAVER.equals(route)
                ? "MENU_SCEEEN_SAVER_TXT" : CLOCK.equals(route) ? "LS_CLOCK_SIZE_TXT" : "MENU_LINETAGS_TXT");
    }

    private String t(IdleLabel label) throws IOException {
        return label.resolve(language.english(), slots);
    }

    private IdleLabel[] choices() {
        if (CLOCK.equals(route)) return new IdleLabel[]{SMALL, LARGE};
        return pictureChoices(START.equals(route), TEXT.equals(value(route)));
    }

    private String[] choiceLabels() throws IOException {
        IdleLabel[] options = choices();
        String[] result = new String[options.length];
        for (int i = 0; i < options.length; i++) result[i] = t(options[i]);
        return result;
    }

    private void radios(Canvas c, String title, String[] labels, int checked, int selected, String right) throws IOException {
        int[] icons = new int[labels.length];
        for (int i = 0; i < labels.length; i++) icons[i] = i == checked ? 58914 : 60983;
        ui.choiceRows(c, title, labels, icons, selected, 0, t(SELECT_KEY), right, "");
    }

    @Override public boolean drawsOverStatus() { return page == Page.PREVIEW || page == Page.IMPORT; }

    @Override public void draw(Canvas c) throws IOException {
        switch (page) {
            case ROOT:
                if (LINES.equals(route)) {
                    ui.settingsPairs(c, title(), Arrays.asList(t(LINE_ONE), t(LINE_TWO)),
                            Arrays.asList(line(0), line(1)), row, t(EDIT_KEY), t(visibleLine() == row ? HIDE : SHOW));
                } else radios(c, title(), choiceLabels(), checked(), row, t(CLOCK.equals(route) ? PREVIEW_KEY : MORE_KEY));
                break;
            case MORE:
                ui.list(c, title(), START.equals(route) ? Arrays.asList(t(PREVIEW_ITEM), t(CUSTOM_TEXT)) :
                        Arrays.asList(t(PREVIEW_ITEM), t(CUSTOM_TEXT), t(SCREEN_TIMEOUT), t(DELAY)),
                        more, t(SELECT_KEY), t(BACK_KEY));
                break;
            case DELAY:
                String[] times = new String[DELAYS.length];
                String unit = t(SECONDS);
                for (int i = 0; i < times.length; i++) times[i] = DELAYS[i] + " " + unit;
                radios(c, t(DELAY), times, delayIndex(), delay, t(BACK_KEY));
                break;
            case FOLDERS:
                ui.choiceRows(c, title(), new String[]{t(CAMERA_ALBUM), t(PICTURES)}, new int[]{58928, 58940},
                        folder, 0, t(SELECT_KEY), "", "");
                break;
            case GRID: drawGrid(c); break;
            case EDIT:
                if (LINES.equals(route)) ui.smallEditor(c, title(), t(row == 0 ? LINE_ONE : LINE_TWO), editor, t(SAVE), t(CANCEL));
                else {
                    boolean blank = editor.text.trim().isEmpty();
                    ui.editor(c, blank ? t(ENTER_TEXT) : title(), editor, blank ? "" : t(SAVE), t(CANCEL));
                }
                break;
            case PREVIEW: preview(c); break;
            case IMPORT:
                c.drawColor(Color.BLACK);
                IdlePictures.center(c, pending.picture);
                ui.softkeys(c, t(SELECT_KEY), t(CANCEL));
                break;
            case ERROR: ui.message(c, title(), t(error), 0, t(OK), ""); break;
            default: ui.message(c, title(), t(OPENING), 0, "", t(CANCEL));
        }
    }

    private void drawGrid(Canvas c) throws IOException {
        String[] names={t(FROM_FILE),"Call","Contour","Sony Ericsson","Sony Ericsson"};
        Bitmap[] thumbs=new Bitmap[names.length];
        for(int i=1;i<names.length;i++)thumbs[i]=images.still(IdlePictures.STOCK[i-1]);
        ui.pictureGrid(c,names[grid],grid,names.length,0,thumbs,t(grid==0 ? BACK_KEY : VIEW));
    }

    private void preview(Canvas c) throws IOException {
        long elapsed = SystemClock.uptimeMillis() - previewStart;
        if (CLOCK.equals(route)) {
            long now = System.currentTimeMillis();
            ui.artwork.drawBackground(c, true, elapsed);
            ui.chrome.drawStatus(c, true, now);
            String time = SonyClock.time(ui.activity,now,row!=1);
            if (row == 1) largeClock(c, time, now);
            else {
                ink.setTextSize(22);
                ui.text(c, time, 235 - ink.measureText(time), 255, 22, ui.artwork.color("Standby_time"));
            }
            ui.softkeys(c, t(SELECT_KEY), t(BACK_KEY));
            return;
        }
        String choice;
        if (from == Page.GRID) choice = IdlePictures.STOCK[grid - 1];
        else if (row == 0) choice = checked() == 0 ? value(route) : IdlePictures.STOCK[0];
        else choice = pictureValue(choices()[row]);
        display(c, route, choice, elapsed);
        if (from == Page.GRID) ui.softkeys(c, t(SELECT_KEY), t(BACK_KEY));
    }

    private static String pictureValue(IdleLabel option) {
        return option == DEFAULT ? IdlePictures.DEFAULT : option == CUSTOM_TEXT ? TEXT : NONE;
    }

    private static int move(int index, int delta, int count) {
        return (index + delta + count) % count;
    }

    private void navigate(int key) {
        int delta = key == UP || key == LEFT ? -1 : 1;
        switch (page) {
            case ROOT: row = move(row, delta, LINES.equals(route) ? 2 : choices().length); break;
            case MORE: more = move(more, delta, START.equals(route) ? 2 : 4); break;
            case DELAY: delay = move(delay, delta, DELAYS.length); break;
            case FOLDERS: folder = 1 - folder; break;
            case GRID:
                if (key == UP || key == DOWN) grid = grid >= 3 ? grid - 3 : Math.min(grid + 3, 4);
                else grid = move(grid, delta, 5);
                break;
            default: break;
        }
    }

    private void back() {
        if (fromFiles) { cancelImport(); ui.open("FileManager",new Bundle()); return; }
        if (page == Page.PREVIEW) images.releaseMovie();
        switch (page) {
            case ROOT: ui.exit(); break;
            case GRID: page = Page.FOLDERS; break;
            case DELAY: page = Page.MORE; break;
            case FOLDERS: case MORE: page = Page.ROOT; break;
            default: cancelImport(); editor = null; page = from;
        }
    }

    private void edit() {
        from = page;
        boolean line = LINES.equals(route);
        editor = new SonyEditor(line ? line(row) : prefs.getString(route + "-text", ""), false);
        editor.maximum = line ? 16 : 64;
        editor.sentenceCase = true;
        page = Page.EDIT;
    }

    private void saveText() {
        String text = editor.text.trim();
        if (LINES.equals(route)) {
            int active = text.isEmpty() ? (row == visibleLine() ? -1 : visibleLine()) : row;
            prefs.edit().putString("line" + row, text).putInt("visible", active).apply();
            editor = null;
            page = Page.ROOT;
        } else if (!text.isEmpty()) {
            prefs.edit().putString(route + "-text", text).putString(route, TEXT).apply();
            images.forget(customName());
            editor = null;
            page = Page.ROOT;
            row = checked();
            ui.exit();
        }
    }

    private void choose(String name) {
        prefs.edit().putString(route, name).apply();
        if (!name.equals(customName())) images.forget(customName());
        page = Page.ROOT;
        row = checked();
        if (fromFiles) ui.open("FileManager",new Bundle()); else ui.exit();
    }

    private void showPreview() {
        from = page;
        page = Page.PREVIEW;
        previewStart = SystemClock.uptimeMillis();
    }

    private void selectRoot() {
        if (LINES.equals(route)) edit();
        else if (CLOCK.equals(route)) {
            prefs.edit().putBoolean("large", row == 1).apply();
            ui.exit();
        } else if (row == 0) page = Page.FOLDERS;
        else if (choices()[row] == CUSTOM_TEXT) edit();
        else choose(pictureValue(choices()[row]));
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if (key == END) return false;
        boolean ok = key == SELECT || key == LSK;
        if (repeat > 0 && (ok || key == BACK || key == RSK)) return true;
        if (key == BACK || page == Page.ERROR) back();
        else if (page == Page.PREVIEW) {
            if (ok && from == Page.GRID) choose(IdlePictures.STOCK[grid - 1]);
            else if (ok && CLOCK.equals(route)) selectRoot();
            else back();
        } else if (key == RSK) {
            if (page == Page.ROOT) {
                if (CLOCK.equals(route)) showPreview();
                else if (LINES.equals(route)) {
                    if (line(row).isEmpty()) edit();
                    else prefs.edit().putInt("visible", visibleLine() == row ? -1 : row).apply();
                } else { page = Page.MORE; more = 0; }
            } else if (page == Page.GRID && grid != 0) showPreview();
            else back();
        } else if (page == Page.EDIT) {
            if (ok) saveText();
            else if (unicode == '*') { if (repeat == 0) editor.cycleCase(); }
            else editor.key(key, unicode, repeat);
        } else if (key == UP || key == DOWN || key == LEFT || key == RIGHT) navigate(key);
        else if (ok) {
            switch (page) {
                case ROOT: selectRoot(); break;
                case MORE:
                    if (more == 0) showPreview();
                    else if (more == 1) edit();
                    else if (more == 2) {
                        Bundle args = new Bundle();
                        args.putBoolean("idle-timeout", true);
                        ui.open(SAVER, args);
                    } else { page = Page.DELAY; delay = delayIndex(); }
                    break;
                case DELAY:
                    prefs.edit().putInt("delay", delay).apply();
                    page = Page.ROOT;
                    break;
                case FOLDERS:
                    if (folder == 0) pick();
                    else { page = Page.GRID; grid = 1; }
                    break;
                case GRID:
                    if (grid == 0) pick();
                    else choose(IdlePictures.STOCK[grid - 1]);
                    break;
                case IMPORT:
                    if (images.accept(pending, customName())) {
                        pending = null;
                        choose(customName());
                    } else fail(SAVE_FAILED);
                    break;
                default: break;
            }
        }
        ui.invalidate();
        return true;
    }

    private void cancelImport() {
        generation++;
        if (pending != null) {
            pending.file.delete();
            pending = null;
        }
    }

    private void fail(IdleLabel message) {
        error = message;
        page = Page.ERROR;
        ui.invalidate();
    }

    private void pick() {
        from = page;
        page = Page.PICKING;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try {
            ui.activity.startActivityForResult(intent, PICK);
        } catch (RuntimeException unavailable) {
            fail(PICK_FAILED);
        }
    }

    @Override public void activityResult(int request, int result, Intent data) {
        if (request != PICK || destroyed || page != Page.PICKING) return;
        Uri uri = data == null ? null : data.getData();
        if (result != Activity.RESULT_OK || uri == null) {
            page = from;
            ui.invalidate();
            return;
        }
        loadPicture(uri);
    }

    private void loadPicture(Uri uri) {
        int token = ++generation;
        page = Page.LOADING;
        Context app = ui.activity.getApplicationContext();
        worker.execute(() -> {
            try {
                IdlePictures.Import ready = IdlePictures.read(app, uri);
                main.post(() -> {
                    if (destroyed || generation != token) { ready.file.delete(); return; }
                    pending = ready;
                    page = Page.IMPORT;
                    ui.invalidate();
                });
            } catch (IOException | RuntimeException error) {
                main.post(() -> {
                    if (!destroyed && generation == token) fail(OPEN_FAILED);
                });
            }
        });
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putBoolean("fromFiles",fromFiles);
        state.putString("route", route);
        state.putString("page", page.name());
        state.putString("from", from.name());
        state.putInt("row", row);
        state.putInt("folder", folder);
        state.putInt("grid", grid);
        state.putInt("more", more);
        state.putInt("delay", delay);
        if (page == Page.EDIT) state.putBundle("editor", editor.save());
        if (page == Page.IMPORT) state.putString("pending", pending.file.getName());
        if (page == Page.ERROR) state.putString("error", error.english);
        return state;
    }

    @Override public void restore(Bundle state) {
        if (state == null || !open(state.getString("route"), null)) return;
        from = Page.valueOf(state.getString("from", "ROOT"));
        page = Page.valueOf(state.getString("page", "ROOT"));
        row = state.getInt("row");
        folder = state.getInt("folder");
        grid = state.getInt("grid", 1);
        fromFiles=state.getBoolean("fromFiles");
        more = state.getInt("more");
        delay = state.getInt("delay", delayIndex());
        switch (page) {
            case PREVIEW: previewStart = SystemClock.uptimeMillis(); break;
            case EDIT:
                editor = new SonyEditor();
                editor.restore(state.getBundle("editor"));
                break;
            case ERROR:
                error = OPEN_FAILED;
                for (IdleLabel label : new IdleLabel[]{SAVE_FAILED, PICK_FAILED, MISSING})
                    if (label.english.equals(state.getString("error"))) error = label;
                break;
            case LOADING: page = from; break; // Released URI. Allow the user to select it again.
            case IMPORT:
                try { pending = images.restore(state.getString("pending", "")); }
                catch (IOException missing) { fail(MISSING); }
                break;
            default: break;
        }
    }

    @Override public void pause() { images.releaseMovie(); }

    @Override public void destroy() {
        destroyed = true;
        if (!ui.activity.isChangingConfigurations()) cancelImport();
        worker.shutdownNow();
        images.releaseMovie();
        resetStandby();
    }
}
