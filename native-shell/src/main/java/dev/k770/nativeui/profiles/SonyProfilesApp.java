package dev.k770.nativeui.profiles;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Original named profile navigation; all system changes require the visible Apply action. */
public final class SonyProfilesApp implements SonyApp {
    private interface Save { void accept(String value); }
    private static final String[] EDIT_LABELS = {"Ring volume", "Silent mode", "Increasing ring", "Vibrating alert",
        "Key sound", "Divert calls", "Switch to line 1", "Accept calls", "Answering mode", "Profile name", "Accessories"};
    private static final class Item {
        final String label; final Runnable action;
        Item(String label, Runnable action) { this.label = label; this.action = action; }
    }
    private static final class Page {
        String title, body = "", left = "Select", right = "Back";
        final List<Item> items = new ArrayList<>();
        SonyEditor editor; Save save; Runnable accept;
        int selected, scroll;
        boolean root;
        Page(String title) { this.title = title; }
    }
    private final SonyUi ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "sony-profiles"); thread.setDaemon(true); return thread;
    });
    private final ProfileStore store;
    private final ProfileApply.Device device;
    private final Deque<Page> history = new ArrayDeque<>();
    private ProfileModel.Catalog catalog;
    private ProfileApply.Snapshot current;
    private Page page = new Page("Profiles");
    private volatile long epoch;
    private volatile boolean active, destroyed;
    private boolean busy;
    private int selected;

    public SonyProfilesApp(SonyUi ui) {
        this(ui, new ProfileStore(new File(ui.activity.getFilesDir(), "sony-profiles-v1.bin")), new AndroidProfileDevice(ui.activity));
    }
    // Package-private seam for lifecycle/interaction tests; production always uses the public constructor.
    SonyProfilesApp(SonyUi ui, ProfileStore store, ProfileApply.Device device) { this.ui = ui; this.store = store; this.device = device; }
    @Override public String appId() { return "profiles"; }
    public static boolean supports(String id) { return "SelectProfile_Id".equals(id); }
    @Override public boolean open(String id, Bundle arguments) {
        if (!supports(id)) return false;
        if (destroyed) return false;
        active = true; epoch++; history.clear(); selected = 0; load(); return true;
    }
    private String t(String text) {
        try { return ui.text(text); } catch (IOException absent) { return text; }
    }
    private void root() {
        history.clear(); page = new Page(t("Profiles")); page.root = true;
        page.left = t("Select"); page.right = t("More"); page.selected = selected;
        if (catalog != null) for (ProfileModel.Profile profile : catalog.profiles())
            item(page, profile.name.equals(ProfileModel.originalName(profile.id)) ? t(profile.name) : profile.name, () -> review(profile.id));
        ui.invalidate();
    }
    private void push(Page next) { history.push(page); page = next; ui.invalidate(); }
    private void back() {
        if (history.isEmpty()) { leave(); return; }
        page = history.pop(); ui.invalidate();
    }
    private void leave() { pause(); history.clear(); ui.exit(); }
    private static void item(Page page, String label, Runnable action) { page.items.add(new Item(label, action)); }
    private void message(String title, String body) {
        Page next = new Page(title); next.body = body; next.left = t("OK"); next.accept = this::back; push(next);
    }
    private void access() { pause(); ui.open("ShellSetup", new Bundle()); }
    private void denied(String body) {
        Page next = new Page(t("Profiles"));
        next.body = body + "\nAccess enrollment is optional. No failed Apply is retried automatically.";
        next.left = "Access"; next.accept = this::access; push(next);
    }
    private void load() {
        final long ticket = ++epoch;
        busy = true; page = new Page(t("Profiles")); page.body = "Reading device values..."; page.left = ""; ui.invalidate();
        worker.execute(() -> {
            ProfileModel.Catalog loaded = null; ProfileApply.Snapshot observed = null; String error = null;
            try {
                loaded = store.load(); observed = device.read();
                if (loaded == null) {
                    loaded = ProfileModel.Catalog.initial(observed.values, System.currentTimeMillis()); store.save(loaded);
                }
            } catch (Exception failure) { error = detail(failure); }
            final ProfileModel.Catalog result = loaded; final ProfileApply.Snapshot snapshot = observed; final String failure = error;
            main.post(() -> {
                if (!live(ticket)) return;
                busy = false; catalog = result; current = snapshot;
                if (failure != null) {
                    catalog = null; history.clear(); page = new Page(t("Profiles")); page.body = failure;
                    item(page, "Read error", () -> message(t("Profiles"), failure + "\nExisting profile data was preserved. No system changes were made."));
                    item(page, "Retry", this::load); item(page, "Access", this::access); ui.invalidate();
                } else root();
            });
        });
    }
    private boolean live(long ticket) { return active && !destroyed && epoch == ticket; }
    private void more() {
        if (catalog == null) return;
        selected = page.selected; ProfileModel.Profile profile = catalog.profile(selected);
        Page next = new Page(t("More"));
        item(next, t("View and edit"), () -> edit(selected));
        item(next, t("Rename") + (selected == 0 ? " (unavailable)" : ""), () -> rename(selected));
        item(next, t("Reset profiles"), this::resetConfirmation);
        item(next, "Device values", this::refreshCurrent);
        item(next, "Android adaptation", this::about);
        item(next, "Access", this::access);
        next.title = profile.name; push(next);
    }
    private void about() {
        String last = catalog.lastApplied < 0 ? "None" : catalog.profile(catalog.lastApplied).name;
        message("Android adaptation", "Original Sony names and order. The complete firmware defaults are not established.\n" +
            "Initial values for all seven profiles came from this Android device on " +
            java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(catalog.baselineTime)) + ".\n" +
            "Editing or resetting changes local profiles only. Select a profile and press Apply to change the device.\n" +
            "Last verified Apply: " + last + ". This is history; other apps or keys may have changed the device since then.\n" +
            "Ring volume uses Android steps. Call vibration stores Android vibrate_when_ringing, not the haptic setting. " +
            "Android/OEM call behavior may differ. Increasing ring, key sound, call rules and accessory automation are not implemented.");
    }
    private void review(int id) {
        selected = id; ProfileModel.Profile profile = catalog.profile(id);
        Page next = new Page(t("Select profile"));
        next.body = profile.name + "\n" + ProfileModel.describe(profile.values) +
            "\nAndroid adaptation. These are saved values, initially copied from this device; firmware defaults are not known.\n" +
            "Apply changes ringer mode, ring volume and known call vibration separately. It may make incoming calls audible.";
        next.left = "Apply"; next.accept = () -> apply(id); push(next);
    }
    private void edit(int id) {
        ProfileModel.Profile profile = catalog.profile(id); Page next = new Page(t("Edit profile") + ": " + profile.name);
        for (int i = 0; i < EDIT_LABELS.length; i++) {
            final int field = i; String label = t(EDIT_LABELS[i]);
            if (i == 0) label += ": " + profile.values.volume;
            if (i == 1) label += ": " + ProfileModel.modeName(profile.values.mode);
            if (i == 3) label += ": " + (profile.values.vibration < 0 ? "Not reported" : profile.values.vibration == 1 ? t("On") : t("Off"));
            item(next, label, () -> field(id, field));
        }
        item(next, "Android adaptation", this::about); push(next);
    }
    private void field(int id, int field) {
        ProfileModel.Profile profile = catalog.profile(id);
        if (field == 0) {
            editor(t("Ring volume"), Integer.toString(profile.values.volume), true, 5, input -> {
                try {
                    int value = Integer.parseInt(input);
                    if (current == null || value < current.minimum || value > current.maximum)
                        throw new IllegalArgumentException("Use an Android volume step from " + (current == null ? "the device range" : current.minimum + " to " + current.maximum) + ".");
                    persist(catalog.replace(profile.values(profile.values.volume(value))), "Saved ring volume locally. Press Select then Apply to change the device.");
                } catch (IllegalArgumentException error) { message(t("Ring volume"), detail(error)); }
            });
        } else if (field == 1) {
            Page next = new Page(t("Silent mode") + " (Android)");
            for (int mode : new int[]{2, 1, 0}) {
                final int value = mode;
                item(next, ProfileModel.modeName(mode), () -> persist(catalog.replace(profile.values(profile.values.mode(value))),
                    "Saved ringer mode locally. Press Select then Apply to change the device."));
            }
            push(next);
        } else if (field == 3) {
            Page next = new Page(t("Vibrating alert"));
            item(next, t("On"), () -> persist(catalog.replace(profile.values(profile.values.vibration(1))), "Saved call vibration locally. Select then Apply to change the device."));
            item(next, t("Off"), () -> persist(catalog.replace(profile.values(profile.values.vibration(0))), "Saved call vibration locally. Select then Apply to change the device."));
            item(next, "Leave unchanged", () -> persist(catalog.replace(profile.values(profile.values.vibration(-1))), "Call vibration will be left unchanged on Apply."));
            push(next);
        } else if (field == 9) rename(id);
        else message(t(EDIT_LABELS[field]), "This original profile field has no native Android implementation yet. No setting was changed.\n" +
            "Available fields: Ring volume, Silent mode, Vibrating alert and Profile name.");
    }
    private void rename(int id) {
        if (id == 0) { message(t("Profile name"), "The Normal profile name cannot be changed."); return; }
        editor(t("Profile name"), catalog.profile(id).name, false, ProfileModel.MAX_NAME, input -> {
            try { persist(catalog.replace(catalog.profile(id).rename(input)), "Profile name saved locally."); }
            catch (IllegalArgumentException error) { message(t("Profile name"), detail(error)); }
        });
    }
    private void editor(String title, String value, boolean numeric, int maximum, Save save) {
        Page next = new Page(title); next.editor = new SonyEditor(value, numeric); next.editor.maximum = maximum;
        next.left = t("Save"); next.right = t("Cancel"); next.save = save; push(next);
    }
    private void resetConfirmation() {
        Page next = new Page(t("Reset profiles"));
        next.body = "Reset all local profiles?\nRestores the seven original names and the captured Android baseline for every profile. " +
            "Complete firmware defaults are not known. This does not change device settings. Select and Apply a profile separately afterward.";
        next.left = t("Yes"); next.right = t("No"); next.accept = () -> persist(catalog.reset(), "All local profiles reset to the captured Android baseline. Device settings were not changed."); push(next);
    }
    private void persist(ProfileModel.Catalog next, String success) {
        if (busy) return;
        final long ticket = epoch; busy = true; ui.invalidate();
        worker.execute(() -> {
            String error = null; try { store.save(next); } catch (Exception failure) { error = detail(failure); }
            final String failure = error;
            main.post(() -> {
                if (!live(ticket)) return; busy = false;
                if (failure == null) { catalog = next; root(); message(t("Profiles"), success); }
                else message(t("Profiles"), "Could not save profiles. Previous committed data was preserved.\n" + failure);
            });
        });
    }
    private void apply(int id) {
        if (busy) return;
        final long ticket = epoch; final ProfileModel.Catalog source = catalog;
        final ProfileModel.Values requested = source.profile(id).values;
        busy = true; page.body = "Applying...\nSystem changes are not atomic."; ui.invalidate();
        worker.execute(() -> {
            ProfileApply.Result result = ProfileApply.apply(device, requested, () -> live(ticket));
            ProfileModel.Catalog saved = source;
            String report = result.message;
            if (result.success || result.rollbackAttempted && !result.restored) {
                saved = result.success ? source.applied(id) : source.clearApplied();
                try { store.save(saved); }
                catch (Exception failure) { report += "\nDevice result above stands, but local Apply history could not be saved: " + detail(failure); saved = source; }
            }
            final ProfileModel.Catalog retained = saved; final String body = report;
            main.post(() -> {
                if (!live(ticket)) return; busy = false; catalog = retained; current = result.observed; root();
                if (result.accessRequired) denied(body); else message(t("Profiles"), body);
            });
        });
    }
    private void refreshCurrent() {
        if (busy) return;
        final long ticket = epoch; busy = true; ui.invalidate();
        worker.execute(() -> {
            ProfileApply.Snapshot snapshot = null; String error = null;
            try { snapshot = device.read(); } catch (Exception failure) { error = detail(failure); }
            final ProfileApply.Snapshot result = snapshot; final String failure = error;
            main.post(() -> {
                if (!live(ticket)) return; busy = false; current = result;
                message("Device values", failure != null ? failure : ProfileModel.describe(result.values) +
                    "\nRing volume range: " + result.minimum + " to " + result.maximum + ".\nThese are current readback values, not proof of an active named profile.");
            });
        });
    }
    private static String detail(Exception error) { return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage(); }
    @Override public void draw(Canvas canvas) throws IOException {
        if (busy) { ui.message(canvas, page.title, page.body.isEmpty() ? "Please wait..." : page.body, 0, "", t("Back")); return; }
        if (page.editor != null) ui.editor(canvas, page.title, page.editor, page.left, page.right);
        else if (!page.items.isEmpty()) {
            List<String> rows = new ArrayList<>(); for (Item item : page.items) rows.add(item.label);
            ui.list(canvas, page.title, rows, page.selected, page.left, page.right);
        } else ui.message(canvas, page.title, page.body, page.scroll, page.left, page.right);
    }
    @Override public boolean key(int key, int unicode, int repeat) {
        if (destroyed || !active) return true;
        if (key == END) { leave(); return true; }
        if (busy) { if (key == BACK || key == RSK) leave(); return true; }
        // Held/repeated accept keys must not save or Apply a second time.
        boolean accept = (key == LSK || key == SELECT) && repeat == 0;
        if (page.root && (key == RSK || key == MENU) && repeat == 0) more();
        else if (key == BACK || key == RSK) back();
        else if (page.editor != null) {
            if (accept) { page.editor.commit(); page.save.accept(page.editor.text); }
            else page.editor.key(key, unicode, repeat);
        } else if (!page.items.isEmpty()) {
            if (key == UP) page.selected = Math.max(0, page.selected - 1);
            else if (key == DOWN) page.selected = Math.min(page.items.size() - 1, page.selected + 1);
            else if (accept) page.items.get(page.selected).action.run();
            if (page.root) selected = page.selected;
        } else if (accept && page.accept != null) page.accept.run();
        else if (key == UP) page.scroll = Math.max(0, page.scroll - 1);
        else if (key == DOWN) page.scroll = Math.min(Math.max(0, ui.wrap(page.body, 20, 230).size() - 9), page.scroll + 1);
        ui.invalidate(); return true;
    }
    @Override public Bundle save() { Bundle state = new Bundle(); state.putInt("profile", selected); return state; }
    @Override public void restore(Bundle state) {
        selected = state == null ? 0 : Math.max(0, Math.min(ProfileModel.COUNT - 1, state.getInt("profile", 0)));
        active = false; epoch++; history.clear(); catalog = null;
        // Pending Apply, confirmation and editor actions are intentionally never restored.
    }
    @Override public void resume() { if (!active && !destroyed) { active = true; load(); } }
    @Override public void pause() { active = false; epoch++; busy = false; }
    @Override public void destroy() { destroyed = true; pause(); worker.shutdown(); }
}
