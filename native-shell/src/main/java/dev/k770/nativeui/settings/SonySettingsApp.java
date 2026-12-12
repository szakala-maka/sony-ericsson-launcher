package dev.k770.nativeui.settings;

import android.content.Intent;
import android.graphics.Canvas;
import android.media.RingtoneManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.OriginalMenu;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native Sony LCD settings. No ordinary control redirects to an Android settings application. */
public final class SonySettingsApp implements SonyApp {
    private static final Set<String> ENTRIES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
        "ShellSetup", "Settings_Status_Id", "Settings_Battery_Id", "SelectProfile_Id",
        "Settings_Sounds_RingVolume_Id", "Settings_Sounds_SetRingSignal_Id", "Sound_SetSilentMode_Id",
        "Settings_Sounds_IncreasingRingSignal_Id", "Settings_Vibrator_Id", "Settings_Sounds_SetMessageAlert_Id", "Settings_KeySound_Id",
        "Settings_Brightness_Id", "Settings_ScreenSaver_Id", "Settings_AutoKeylock_Id", "UIPhonelock_Id",
        "MenuItem_Clock_SetTime", "MenuItem_Clock_SetDate", "MenuItem_Clock_SetTimeZone", "MenuItem_Clock_SetDST", "MenuItem_Clock_Nitz",
        "Settings_SetLanguage_Id", "Settings_InputLanguage_Id", "FlightMode_Id",
        "MenuItem_Bt_Activation", "MenuItem_Bt_Visibility", "MenuItem_Bt_MyDevices", "MenuItem_Bt_Connected", "MenuItem_Bt_Handsfree", "MenuItem_Bt_Internet", "MenuItem_Bt_Multilink", "MenuItem_Bt_PhoneName",
        "TechMode", "UINW_NET_NEW_SEARCH", "UINW_NET_SELECT_NET", "UINW_NET_SEARCH_MODE", "UINW_NET_PREFERRED_LIST", "UINW_NET_SYSTEM_MODE_SWITCH",
        "InternetAccount", "UINW_PS_PREF_SERVICE", "UINW_PS_SMS_PREF_BEARER", "UINW_PS_CLOSE_CONNECTION", "WAP_ProfileSettings", "JavaSettings", "Streaming_MediaPlayer"
    )));
    private interface Task { String run() throws Exception; }
    private interface Save { void accept(String value); }
    private static final class Item {
        final String label; final Runnable action;
        Item(String label, Runnable action) { this.label = label; this.action = action; }
    }
    private static final class Page {
        String route, title = "Settings", body = "", left = "Select";
        List<Item> items = new ArrayList<>();
        SonyEditor editor; Save save;
        int selected, scroll, generation, brightness;
        boolean busy;
        Page(String route) { this.route = route; }
    }
    private final SonyUi ui;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "sony-settings"); t.setDaemon(true); return t; });
    private final Deque<Page> history = new ArrayDeque<>();
    private final Map<String, String> originalTitles = new HashMap<>(); // worker only
    private final ShizukuSettings shizuku;
    private final SettingsBackend backend;
    private Page page = new Page("ShellSetup");
    private boolean destroyed, active, reloadAfterBusy;
    private String entry = "ShellSetup";
    public SonySettingsApp(SonyUi ui) {
        this.ui = ui;
        shizuku = new ShizukuSettings(ui.activity, () -> {
            if (active && !destroyed && ("$shizuku".equals(page.route) || "ShellSetup".equals(page.route))) {
                if(page.busy)reloadAfterBusy=true;else reload();
            }
        });
        backend = new SettingsBackend(ui.activity, shizuku);
    }
    @Override public String appId() { return "settings"; }
    public static boolean supports(String id) { return ENTRIES.contains(id); }
    @Override public boolean open(String id, Bundle arguments) {
        if (!supports(id)) return false;
        active = true; entry = id; history.clear(); page = new Page(id); reload(); return true;
    }
    private void push(String route) {
        history.push(page); page = new Page(route); reload();
    }
    private void back() {
        if (history.isEmpty()) { active = false; ui.exit(); return; }
        page = history.pop();
        if (page.editor == null && !"$message".equals(page.route)) reload();
        ui.invalidate();
    }
    private void show(String title, String body) {
        history.push(page); page = new Page("$message"); page.title = title; page.body = body; page.left = "OK"; ui.invalidate();
    }
    private void edit(String title, String value, boolean numeric, int maximum, Save save) {
        history.push(page); page = new Page("$editor"); page.title = title; page.left = "Save";
        page.editor = new SonyEditor(value, numeric); page.editor.maximum = maximum; page.save = save; ui.invalidate();
    }
    private void perform(String title, Task task) {
        history.push(page); Page result = new Page("$message"); page = result;
        result.title = title; result.body = "Applying..."; result.left = ""; result.busy = true; ui.invalidate();
        worker.execute(() -> {
            String body;
            try { body = task.run(); } catch (Exception e) { body = failure(e); }
            final String message = body;
            main.post(() -> { if (destroyed) return; result.body = message; result.left = "OK"; result.busy = false; ui.invalidate(); });
        });
    }
    private static String failure(Exception e) {
        if (e instanceof SecurityException) return "Android denied access.\n" + e.getMessage()
            + "\nUse Access for system-setting/DND/Nearby devices permission, or explicitly connect Shizuku for supported privileged controls.";
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
    private void reload() {
        if (destroyed) return;
        Page target = page; final int generation = ++target.generation;
        target.busy = true; ui.invalidate();
        worker.execute(() -> {
            Page loaded = new Page(target.route);
            try { build(loaded); }
            catch (Exception e) { loaded.title = "Settings"; loaded.body = failure(e); loaded.left = "Retry"; loaded.items.clear(); }
            main.post(() -> {
                if (destroyed || target.generation != generation) return;
                target.brightness=loaded.brightness;
                target.title = loaded.title; target.body = loaded.body; target.items = loaded.items; target.left = loaded.left;
                target.selected = Math.min(target.selected, Math.max(0, target.items.size() - 1)); target.busy = false; ui.invalidate();
                if(reloadAfterBusy&&page==target){reloadAfterBusy=false;reload();}
            });
        });
    }
    private String title(String id) throws IOException {
        if (originalTitles.isEmpty()) {
            try (InputStream input = ui.activity.getAssets().open("sony/fs/tpa/preset/system/menu/menu.ml")) {
                for (OriginalMenu.Entry item : OriginalMenu.parse(input).entries()) {
                    if (!ENTRIES.contains(item.id())) continue;
                    for (OriginalMenu.Label label : item.labels()) if ("name".equals(label.type())) {
                        originalTitles.put(item.id(), label.requireText(ui.artwork.resources)); break;
                    }
                }
            }
            originalTitles.put("ShellSetup", "Access"); originalTitles.put("MenuItem_Bt_Activation", ui.label("MENU_BLUETOOTH_TXT"));
        }
        return originalTitles.containsKey(id) ? originalTitles.get(id) : "Settings";
    }
    private void item(Page p, String label, Runnable action) { p.items.add(new Item(label, action)); }
    private void link(Page p, String label, String route) { item(p, label, () -> push(route)); }
    private void current(Page p, String value) {
        final String observed = value == null || value.isEmpty() ? "Not reported by Android" : value;
        item(p, "Current: " + observed.replace('\n', ' '), () -> show(p.title, observed));
    }
    private void accessLinks(Page p) { link(p, "Access", "ShellSetup"); link(p, "Shizuku", "$shizuku"); }
    private void setting(Page p, String key, String unit, int[] values, String[] labels) {
        current(p, backend.read(key) + unit);
        for (int i = 0; i < values.length; i++) {
            final String value = Integer.toString(values[i]);
            item(p, labels[i], () -> perform(p.title, () -> backend.write(key, value)));
        }
        accessLinks(p);
    }
    private void toggle(Page p, String key) { setting(p, key, "", new int[]{1, 0}, new String[]{"On", "Off"}); }
    private void radio(Page p, String key) {
        current(p, backend.radio(key));
        item(p, "On", () -> confirmRadio(p.title, key, true)); item(p, "Off", () -> confirmRadio(p.title, key, false));
        item(p, "Refresh", this::reload); accessLinks(p);
    }
    private void confirmRadio(String title, String key, boolean value) {
        // Radio writes always require a separate explicit confirmation in the Sony interface.
        history.push(page); Page confirm = new Page("$confirm"); page = confirm; confirm.title = title;
        confirm.body = "Turn " + key + (value ? " on?" : " off?") + "\nThis changes the device connection. Mobile data applies to Android's default data subscription. Airplane mode can affect calls and data.";
        confirm.left = "Yes"; confirm.save = ignored -> perform(title, () -> backend.radio(key, value)); ui.invalidate();
    }
    private void tones(Page p, int type) {
        current(p, backend.ringtone(type));
        for (SettingsBackend.Choice choice : backend.ringtones(type))
            item(p, choice.label, () -> perform(p.title, () -> backend.ringtone(type, choice.value)));
        accessLinks(p);
    }
    private void timeout(Page p, String key) {
        setting(p, key, " ms", new int[]{15000, 30000, 60000, 120000, 300000, 600000, 1800000},
            new String[]{"15 seconds", "30 seconds", "1 minute", "2 minutes", "5 minutes", "10 minutes", "30 minutes"});
    }
    private void build(Page p) throws Exception {
        p.title = p.route.startsWith("$") ? "Settings" : title(p.route);
        switch (p.route) {
            case "ShellSetup":
                p.title = "Access"; current(p, backend.accessInfo());
                item(p, "Modify system settings", () -> enroll("write"));
                item(p, "Do Not Disturb access", () -> enroll("dnd"));
                item(p, "Nearby devices access", () -> enroll("bluetooth"));
                item(p, "Phone status access", () -> enroll("phone"));
                link(p, "Shizuku", "$shizuku"); link(p, "Phone status", "Settings_Status_Id"); break;
            case "$shizuku":
                p.title = "Shizuku"; p.body = shizuku.status(); p.left = shizuku.actionLabel(); break;
            case "Settings_Status_Id": {
                final String snapshot = backend.systemInfo();
                item(p, "System information", () -> show("Phone status", snapshot));
                link(p, "Battery", "Settings_Battery_Id"); link(p, "Wi-Fi", "$wifi"); link(p, "Mobile data", "$data");
                link(p, "Bluetooth", "MenuItem_Bt_Activation"); link(p, "Flight mode", "FlightMode_Id");
                link(p, "Auto-rotate", "$rotate"); link(p, "Screen timeout", "$timeout");
                link(p, "Access", "ShellSetup"); link(p, "Shizuku", "$shizuku"); break;
            }
            case "Settings_Battery_Id": p.body = backend.battery(); p.left = "Refresh"; break;
            case "Settings_Sounds_RingVolume_Id":
                current(p, backend.volume() + "/" + backend.maximumVolume());
                for (int volume = backend.minimumVolume(); volume <= backend.maximumVolume(); volume++) {
                    final int value = volume;
                    item(p, Integer.toString(volume), () -> perform(p.title, () -> backend.volume(value)));
                }
                accessLinks(p); break;
            case "SelectProfile_Id": case "Sound_SetSilentMode_Id":
                current(p, backend.ringer());
                item(p, "Sound", () -> perform(p.title, () -> backend.ringer(2)));
                item(p, "Vibrate", () -> perform(p.title, () -> backend.ringer(1)));
                item(p, "Silent", () -> perform(p.title, () -> backend.ringer(0))); accessLinks(p); break;
            case "Settings_Sounds_SetRingSignal_Id": tones(p, RingtoneManager.TYPE_RINGTONE); break;
            case "Settings_Sounds_SetMessageAlert_Id": tones(p, RingtoneManager.TYPE_NOTIFICATION); break;
            case "Settings_Vibrator_Id":
                current(p, "Vibrate when ringing: " + backend.read("vibrate_when_ringing") + "\nHaptic feedback: " + backend.read("haptic_feedback_enabled") + "\nRinger: " + backend.ringer()
                    + "\nVibration behavior depends on the Android/OEM implementation.");
                link(p, "Vibrate when ringing", "$vibrate"); link(p, "Haptic feedback", "$haptic");
                item(p, "Vibrate only", () -> perform(p.title, () -> backend.ringer(1))); accessLinks(p); break;
            case "$vibrate": p.title = "Vibrate when ringing"; toggle(p, "vibrate_when_ringing"); break;
            case "$haptic": p.title = "Haptic feedback"; toggle(p, "haptic_feedback_enabled"); break;
            case "Settings_KeySound_Id": toggle(p, "sound_effects_enabled"); break;
            case "Settings_Sounds_IncreasingRingSignal_Id":
                p.body = "Android has no supported public or shell setting for the original increasing ring feature. No value has been simulated or changed."; p.left = "OK"; break;
            case "Settings_Brightness_Id":
                try{p.brightness=Math.max(1,Math.min(5,Math.round(Integer.parseInt(backend.read("screen_brightness"))/51f)));}
                catch(NumberFormatException e){p.brightness=3;}
                break;
            case "$displayOptions":
                p.title="Display";
                current(p, "Brightness: " + backend.read("screen_brightness") + "/255\nAutomatic mode: " + backend.read("screen_brightness_mode"));
                link(p, "Brightness level", "$brightness"); link(p, "Automatic brightness", "$brightnessmode");
                link(p, "Screen timeout", "$timeout"); link(p, "Auto-rotate", "$rotate"); accessLinks(p); break;
            case "$brightness":
                p.title = "Brightness";
                setting(p, "screen_brightness", "/255", new int[]{13, 26, 51, 77, 102, 128, 153, 179, 204, 230, 255},
                    new String[]{"5%", "10%", "20%", "30%", "40%", "50%", "60%", "70%", "80%", "90%", "100%"});
                item(p, "About brightness", () -> show(p.title, "Automatic mode can override the brightness level. Turn it off for a fixed level. OEM adaptive/high brightness behavior may differ.")); break;
            case "$brightnessmode": p.title = "Automatic brightness"; toggle(p, "screen_brightness_mode"); break;
            case "$rotate": p.title = "Auto-rotate"; toggle(p, "accelerometer_rotation"); link(p, "Fixed orientation", "$rotation"); break;
            case "$rotation":
                p.title = "Orientation"; setting(p, "user_rotation", "", new int[]{0, 1, 2, 3}, new String[]{"Natural", "90 degrees", "180 degrees", "270 degrees"});
                item(p, "About orientation", () -> show(p.title, "Disable auto-rotate to use a fixed orientation. Android and individual apps may override rotation. The original Sony LCD stays in its portrait layout.")); break;
            case "Settings_ScreenSaver_Id": case "$timeout": p.title = "Screen timeout"; timeout(p, "screen_off_timeout"); break;
            case "Settings_AutoKeylock_Id": case "UIPhonelock_Id":
                current(p, backend.keylock()); link(p, "Lock delay", "$keylock"); accessLinks(p); break;
            case "$keylock":
                p.title = "Lock delay"; setting(p, "lock_screen_lock_after_timeout", " ms", new int[]{0, 5000, 15000, 30000, 60000, 300000},
                    new String[]{"Immediately", "5 seconds", "15 seconds", "30 seconds", "1 minute", "5 minutes"}); break;
            case "MenuItem_Clock_SetTime": case "MenuItem_Clock_SetDate": {
                boolean date = p.route.endsWith("SetDate");
                String value = new SimpleDateFormat(date ? "yyyyMMdd" : "HHmm", Locale.ROOT).format(new Date());
                current(p, value + "\n" + (date ? "Edit as YYYYMMDD" : "Edit as HHMM (24 hour)") + "\nAutomatic time: " + backend.read("auto_time"));
                item(p, "Edit", () -> edit(p.title, value, true, date ? 8 : 4, input -> perform(p.title, () -> backend.clock(input, date))));
                link(p, "Automatic time", "$autotime"); accessLinks(p); break;
            }
            case "MenuItem_Clock_Nitz":
                current(p, "Automatic time: " + backend.read("auto_time") + "\nAutomatic time zone: " + backend.read("auto_time_zone"));
                link(p, "Automatic time", "$autotime"); link(p, "Automatic time zone", "$autozone"); accessLinks(p); break;
            case "$autotime": p.title = "Automatic time"; toggle(p, "auto_time"); break;
            case "$autozone": p.title = "Automatic time zone"; toggle(p, "auto_time_zone"); break;
            case "MenuItem_Clock_SetTimeZone": {
                current(p, TimeZone.getDefault().getID() + "\nAutomatic time zone: " + backend.read("auto_time_zone"));
                List<String> zones = new ArrayList<>(Arrays.asList(TimeZone.getAvailableIDs())); Collections.sort(zones);
                for (String zone : zones) item(p, zone, () -> perform(p.title, () -> backend.zone(zone)));
                accessLinks(p); break;
            }
            case "MenuItem_Clock_SetDST":
                p.body = TimeZone.getDefault().getID() + "\nDaylight saving now: " + (TimeZone.getDefault().inDaylightTime(new Date()) ? "Yes" : "No")
                    + "\nAndroid calculates daylight saving from the selected time zone. A separate DST override is not available."; p.left = "Refresh"; break;
            case "Settings_SetLanguage_Id":
                current(p, backend.appLanguage());
                String[] tags = {"", "en", "de", "es", "fr", "it", "pt", "ro", "pl", "ru", "uk", "tr", "ar", "zh", "ja"};
                for (String tag : tags) item(p, tag.isEmpty() ? "System default" : Locale.forLanguageTag(tag).getDisplayName(Locale.ENGLISH),
                    () -> perform(p.title, () -> backend.appLanguage(tag))); break;
            case "Settings_InputLanguage_Id":
                p.body = "Android input method: " + android.provider.Settings.Secure.getString(ui.activity.getContentResolver(), "default_input_method")
                    + "\nThe Sony multi-tap editor uses its bundled character groups. System keyboard language is controlled by the active input method and cannot be changed through this public API."; p.left = "OK"; break;
            case "FlightMode_Id": radio(p, "airplane"); break;
            case "$wifi": p.title = "Wi-Fi"; radio(p, "wifi"); break;
            case "$data": p.title = "Mobile data"; radio(p, "data"); break;
            case "MenuItem_Bt_Activation": radio(p, "bluetooth"); break;
            case "MenuItem_Bt_Visibility": case "MenuItem_Bt_MyDevices": case "MenuItem_Bt_Connected": case "MenuItem_Bt_Handsfree":
                p.body = backend.bluetoothInfo(); p.left = "Refresh"; break;
            case "MenuItem_Bt_PhoneName": {
                final String name = backend.bluetoothName(); current(p, name);
                item(p, "Edit", () -> edit(p.title, name, false, 64, input -> perform(p.title, () -> backend.bluetoothName(input))));
                accessLinks(p); break;
            }
            case "MenuItem_Bt_Internet": case "MenuItem_Bt_Multilink":
                p.body = "Bluetooth tethering and the original power saving policy are not exposed by supported Android APIs.\n" + backend.radio("bluetooth"); p.left = "Refresh"; break;
            case "InternetAccount": case "WAP_ProfileSettings":
                p.body = backend.apnInfo(); p.left = "Refresh"; break;
            case "UINW_PS_PREF_SERVICE": {
                final String snapshot = backend.networkInfo();
                radio(p, "data"); item(p, "Network information", () -> show(p.title, snapshot)); break;
            }
            case "TechMode": case "UINW_NET_NEW_SEARCH": case "UINW_NET_SELECT_NET": case "UINW_NET_SEARCH_MODE": case "UINW_NET_PREFERRED_LIST": case "UINW_NET_SYSTEM_MODE_SWITCH":
            case "UINW_PS_SMS_PREF_BEARER": case "UINW_PS_CLOSE_CONNECTION": case "JavaSettings": case "Streaming_MediaPlayer":
                p.body = backend.networkInfo() + "\nCarrier selection, bearer preferences, closing other apps' connections and original Java/streaming profiles are not implemented. Android/carrier policy owns these operations."; p.left = "Refresh"; break;
            default: p.body = "This original setting is not supported on Android."; p.left = "OK";
        }
    }
    private void enroll(String type) {
        try { backend.enroll(type); }
        catch (RuntimeException e) { show("Access", failure(e)); }
    }
    @Override public void draw(Canvas canvas) throws IOException {
        if (page.busy) { ui.message(canvas, page.title, "Please wait...", 0, "", ui.text("Back")); return; }
        if(page.brightness>0){
            ui.title(canvas,page.title);
            android.graphics.Paint ink=new android.graphics.Paint();
            ink.setColor(ui.artwork.themedColor("Input",0xffeeebf7));
            canvas.drawRoundRect(1,66,239,284,14,14,ink);
            ink.setColor(ui.artwork.themedColor("Input_popup",0xffd5d5dd));
            canvas.drawRoundRect(1,66,239,116,14,14,ink);canvas.drawRect(1,88,239,116,ink);
            for(int i=1;i<=5;i++){
                ink.setColor(ui.artwork.color("Popup_text"));ink.setAlpha(i<=page.brightness?255:50);
                int x=26+(i-1)*38;canvas.drawRect(x,266-i*19,x+35,266,ink);
            }
            ui.softkeys(canvas,"Save","More");return;
        }
        if (page.editor != null) { ui.editor(canvas, page.title, page.editor, ui.text("Save"), ui.text("Back")); return; }
        if (page.items.isEmpty()) {
            ui.message(canvas, page.title, page.body, page.scroll, page.left, ui.text("Back")); return;
        }
        List<String> labels = new ArrayList<>(); for (Item item : page.items) labels.add(item.label);
        ui.list(canvas, page.title, labels, page.selected, ui.text("Select"), ui.text("Back"));
    }
    @Override public boolean key(int key, int unicode, int repeat) {
        if(!page.busy&&page.brightness>0){
            if(key==UP||key==RIGHT)page.brightness=Math.min(5,page.brightness+1);
            else if(key==DOWN||key==LEFT)page.brightness=Math.max(1,page.brightness-1);
            else if(key==BACK||key==END)back();
            else if(key==RSK||key==MENU)push("$displayOptions");
            else if((key==LSK||key==SELECT)&&repeat==0){
                String value=Integer.toString(51*page.brightness);
                perform(page.title,()->backend.write("screen_brightness",value));
            }
            ui.invalidate();return true;
        }
        if (key == RSK || key == BACK || key == END) { back(); return true; }
        if (page.busy) return true;
        if (page.editor != null) {
            if (key == LSK || key == SELECT) { String value = page.editor.text; Save save = page.save; back(); save.accept(value); }
            else page.editor.key(key, unicode, repeat);
        } else if (page.items.isEmpty()) {
            if (key == UP) page.scroll = Math.max(0, page.scroll - 1);
            else if (key == DOWN) page.scroll++;
            else if (key == LSK || key == SELECT) {
                if ("$confirm".equals(page.route)) { Save action = page.save; back(); action.accept(""); }
                else if ("$shizuku".equals(page.route)) { if (shizuku.connected()) reload(); else shizuku.requestExplicitly(); }
                else if ("$message".equals(page.route) || "OK".equals(page.left)) back();
                else reload();
            }
        } else {
            if (key == UP) page.selected = (page.selected + page.items.size() - 1) % page.items.size();
            else if (key == DOWN) page.selected = (page.selected + 1) % page.items.size();
            else if (key == LSK || key == SELECT) page.items.get(page.selected).action.run();
        }
        ui.invalidate(); return true;
    }
    @Override public void resume() { active = true; if (page.editor == null && !page.route.equals("$message") && !page.route.equals("$confirm")) reload(); }
    @Override public void pause() { active = false; }
    @Override public void destroy() { destroyed = true; active = false; shizuku.destroy(); worker.shutdownNow(); }
    @Override public void activityResult(int request, int result, Intent data) { if (request == SettingsBackend.ENROLL) reload(); }
    @Override public void permissionResult(int request, String[] permissions, int[] grants) {
        if (request == SettingsBackend.BLUETOOTH_PERMISSION || request == SettingsBackend.PHONE_PERMISSION) reload();
    }
    @Override public Bundle save() {
        Bundle state = new Bundle(); state.putString("entry", entry); state.putString("route", page.route); state.putInt("selected", page.selected);
        if (page.editor != null) {
            state.putBundle("editor", page.editor.save()); state.putString("editorTitle", page.title);
            state.putString("editOwner", history.isEmpty() ? entry : history.peek().route);
        }
        return state;
    }
    @Override public void restore(Bundle state) {
        if (state == null) return;
        String id = state.getString("entry", "ShellSetup"); if (!open(id, null)) return;
        // Recreate safe read screens; pending writes/confirmations are never replayed.
        String route = state.getString("route", id);
        if ("$editor".equals(route) && state.getBundle("editor") != null) {
            String owner = state.getString("editOwner", id);
            if ("MenuItem_Clock_SetDate".equals(owner) || "MenuItem_Clock_SetTime".equals(owner)) {
                boolean date = owner.endsWith("SetDate"); String title = state.getString("editorTitle", "Time");
                edit(title, "", true, date ? 8 : 4, input -> perform(title, () -> backend.clock(input, date)));
                page.editor.restore(state.getBundle("editor"));
            } else if ("MenuItem_Bt_PhoneName".equals(owner)) {
                String title = state.getString("editorTitle", "Phone name");
                edit(title, "", false, 64, input -> perform(title, () -> backend.bluetoothName(input)));
                page.editor.restore(state.getBundle("editor"));
            }
            return;
        }
        if (!"$editor".equals(route) && !"$message".equals(route) && !"$confirm".equals(route) && (ENTRIES.contains(route) || SAFE_ROUTES.contains(route))) {
            if (!id.equals(route)) push(route); page.selected = Math.max(0, state.getInt("selected"));
        }
    }
    private static final Set<String> SAFE_ROUTES = new HashSet<>(Arrays.asList("$shizuku", "$wifi", "$data", "$rotate", "$rotation", "$timeout", "$displayOptions", "$brightness", "$brightnessmode", "$keylock", "$vibrate", "$haptic", "$autotime", "$autozone"));
}
