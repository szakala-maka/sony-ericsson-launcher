package dev.k770.nativeui;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Plain platform runner: no AndroidX/JUnit, device control, role changes or provider writes. */
public final class SonyShellDeviceTest extends Instrumentation {
    private static final long FIXED_TIME = 1796983500000L;
    private static final String[] MAIN_IDS = {"PlayNow", "InternetServices", "Entertainment",
            "Camera", "Messaging", "MediaPlayer", "FileManager", "Phonebook",
            "MenuItem_SetTemporaryAlarm", "Calls", "Organizer", "Settings"};
    private static final String[] MODULE_IDS = {"phone", "email", "mms", "area", "push", "signature", "messages", "rss", "imaging", "musicdj", "videodj", "jme", "media", "codememo", "organizer", "files", "profiles", "display", "idle", "sounds", "shortcuts", "events", "demo", "keypad", "certificates", "tips", "status", "counters", "light", "bluetooth", "remote", "answer", "connections", "settings"};
    private static final String[] MODULE_CLASSES = {"phone.SonyPhoneApp", "email.SonyEmailApp", "mms.SonyMmsApp", "area.SonyAreaApp", "push.SonyPushApp", "signature.SonySignatureApp", "messages.SonyMessagesApp", "rss.SonyRssApp", "imaging.SonyImagingApp", "musicdj.SonyMusicDjApp", "videodj.SonyVideoDjApp", "jme.SonyJmeApp", "media.SonyMediaApp", "codememo.SonyCodeMemoApp", "organizer.SonyOrganizerApp", "files.SonyFilesApp", "profiles.SonyProfilesApp", "display.SonyDisplayApp", "idle.SonyIdleApp", "sounds.SonySoundsApp", "shortcuts.SonyShortcutsApp", "activity.SonyEventsApp", "demo.SonyDemoApp", "keypad.SonyKeypadApp", "security.SonyCertificatesApp", "tips.SonyTipsApp", "status.SonyStatusApp", "counters.SonyCountersApp", "light.SonyLightApp", "bluetooth.SonyBluetoothApp", "remote.SonyRemoteApp", "answer.SonyAnswerApp", "connections.SonyConnectionsApp", "settings.SonySettingsApp"};
    private static final String[] DENIED = {Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS, Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS,
            Manifest.permission.READ_CALL_LOG, Manifest.permission.WRITE_CALL_LOG, Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_PHONE_STATE, Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.CAMERA};
    private final StringBuilder log = new StringBuilder();
    private final List<Intent> outgoing = new ArrayList<>(); // main thread only
    private final Map<String, Map<String, ?>> preferences = new LinkedHashMap<>();
    private final Map<String, Integer> permissions = new LinkedHashMap<>();
    private final List<String> exports = new ArrayList<>();
    private NativeLauncherActivity stage;
    private volatile NativeLauncherActivity replacement, replacing;
    private volatile CountDownLatch resumed, destroyed;
    private String originalDialer, originalSms;
    private boolean environmentCaptured;
    private int checks, failures;

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }
    @Override public void callActivityOnResume(Activity activity) {
        super.callActivityOnResume(activity);
        CountDownLatch latch = resumed;
        if (latch != null && activity instanceof NativeLauncherActivity && activity != replacing) {
            replacement = (NativeLauncherActivity) activity;
            latch.countDown();
        }
    }
    @Override public void callActivityOnDestroy(Activity activity) {
        super.callActivityOnDestroy(activity);
        CountDownLatch latch = destroyed;
        if (latch != null && activity == stage) latch.countDown();
    }
    private interface Work { void run() throws Exception; }
    private interface Condition { boolean ready() throws Exception; }
    private void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
        log.append("PASS ").append(message).append('\n');
    }
    private void ui(Work work) {
        final Throwable[] error = {null};
        runOnMainSync(() -> { try { work.run(); } catch (Throwable failure) { error[0] = failure; } });
        if (error[0] != null) throw new AssertionError("Main-thread check failed", error[0]);
    }
    private void awaitUi(String label, long timeout, Condition condition) throws Exception {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper())
            throw new AssertionError("A readiness wait must never block the main thread");
        long deadline = SystemClock.uptimeMillis() + timeout;
        final boolean[] ready = {false};
        do {
            ui(() -> ready[0] = condition.ready());
            if (ready[0]) { check(true, label); return; }
            Thread.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Timed out: " + label);
    }
    private void awaitOriginal() throws Exception {
        awaitUi("originalView attached asynchronously within 60 seconds", 60000,
                () -> stage != null && stage.originalView != null && stage.nativeApplications().size() > 0);
    }
    private static Object field(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner); // missing/renamed hooks fail loudly
    }
    private void test(String name, Work work) {
        log.append("TEST ").append(name).append('\n');
        try { ui(() -> stage.home()); work.run(); }
        catch (Throwable failure) {
            failures++;
            log.append("FAIL ").append(name).append('\n').append(android.util.Log.getStackTraceString(failure));
        }
    }
    private String defaultDialer() {
        TelecomManager telecom = getTargetContext().getSystemService(TelecomManager.class);
        return telecom == null ? null : telecom.getDefaultDialerPackage();
    }
    private static boolean equal(Object a, Object b) { return a == null ? b == null : a.equals(b); }
    private void captureEnvironment() {
        Context context = getTargetContext();
        originalDialer = defaultDialer();
        originalSms = Telephony.Sms.getDefaultSmsPackage(context);
        for (String name : DENIED) permissions.put(name, context.checkSelfPermission(name));
        permissions.put(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE,
                context.checkSelfPermission(Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE));
        if (Build.VERSION.SDK_INT >= 33) {
            permissions.put(Manifest.permission.READ_MEDIA_IMAGES, context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES));
            permissions.put(Manifest.permission.READ_MEDIA_VIDEO, context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO));
        }
        environmentCaptured = true;
        check(!context.getPackageName().equals(originalDialer) && !context.getPackageName().equals(originalSms),
                "disposable-device precondition: shell holds neither phone nor SMS role (no role is changed)");
        for (Map.Entry<String, Integer> grant : permissions.entrySet())
            check(grant.getValue() == PackageManager.PERMISSION_DENIED, "denied-permission fixture: " + grant.getKey());
        check(context.getSharedPreferences("sony_native_files", Context.MODE_PRIVATE).getString("tree", null) == null,
                "disposable-device precondition: no real SAF tree enrolled");
        for (String name : new String[]{"sony_messages", "sony-organizer-ui"}) {
            Map<String, Object> copy = new HashMap<>();
            for (Map.Entry<String, ?> item : context.getSharedPreferences(name, Context.MODE_PRIVATE).getAll().entrySet()) {
                Object value = item.getValue();
                if (value instanceof Set<?>) value = new HashSet<>((Set<?>) value);
                copy.put(item.getKey(), value);
            }
            preferences.put(name, copy);
        }
    }
    private void verifyEnvironment() {
        if (!environmentCaptured) return;
        check(equal(originalDialer, defaultDialer()), "default phone unchanged");
        check(equal(originalSms, Telephony.Sms.getDefaultSmsPackage(getTargetContext())), "default SMS unchanged");
        for (Map.Entry<String, Integer> grant : permissions.entrySet())
            check(grant.getValue() == getTargetContext().checkSelfPermission(grant.getKey()), "permission unchanged: " + grant.getKey());
    }
    @SuppressWarnings("unchecked")
    private void restorePreferences() {
        for (Map.Entry<String, Map<String, ?>> snapshot : preferences.entrySet()) {
            SharedPreferences prefs = getTargetContext().getSharedPreferences(snapshot.getKey(), Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit().clear();
            for (Map.Entry<String, ?> item : snapshot.getValue().entrySet()) {
                String key = item.getKey(); Object value = item.getValue();
                if (value instanceof String) editor.putString(key, (String) value);
                else if (value instanceof Boolean) editor.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) editor.putInt(key, (Integer) value);
                else if (value instanceof Long) editor.putLong(key, (Long) value);
                else if (value instanceof Float) editor.putFloat(key, (Float) value);
                else if (value instanceof Set<?>) editor.putStringSet(key, new HashSet<>((Set<String>) value));
                else throw new AssertionError("Unsupported preference type: " + key);
            }
            check(editor.commit(), "restored app-only preference fixture: " + snapshot.getKey());
            check(snapshot.getValue().equals(prefs.getAll()), "app-only preference snapshot matches: " + snapshot.getKey());
        }
    }
    private NativeNavigation nav() { return stage.navigation(); }
    private void key(int code) { key(code, 40); }
    // Both timestamps come from the same press; no KeyEvent(ACTION,code) with zero downTime.
    private void key(int code, long duration) {
        long up = SystemClock.uptimeMillis(), down = up - duration;
        check(stage.dispatchKeyEvent(new KeyEvent(down, down, KeyEvent.ACTION_DOWN, code, 0)), "key down handled " + code);
        check(stage.dispatchKeyEvent(new KeyEvent(down, up, KeyEvent.ACTION_UP, code, 0)), "key up handled " + code + " / " + duration + "ms");
    }
    private void character(char value) {
        if (value == '*') { key(KeyEvent.KEYCODE_STAR); return; }
        if (value == '#') { key(KeyEvent.KEYCODE_POUND); return; }
        KeyEvent[] events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(new char[]{value});
        check(events != null && events.length > 0, "virtual keyboard produces " + value);
        // KeyCharacterMap can include SHIFT; retain its metadata and rebuild coherent times.
        long down = SystemClock.uptimeMillis();
        for (KeyEvent event : events) stage.dispatchKeyEvent(new KeyEvent(down, SystemClock.uptimeMillis(),
                event.getAction(), event.getKeyCode(), event.getRepeatCount(), event.getMetaState(),
                event.getDeviceId(), event.getScanCode(), event.getFlags(), event.getSource()));
    }
    private void mainMenu() { stage.home(); key(KeyEvent.KEYCODE_DPAD_CENTER); }
    private void choose(String id) {
        for (int i = 0; i < nav().entries().size(); i++) if (id.equals(nav().entries().get(i).id())) { nav().selectIndex(i); return; }
        throw new AssertionError("Missing original menu entry: " + id);
    }
    private void enter(String id) { choose(id); key(KeyEvent.KEYCODE_DPAD_CENTER); }
    private SonyApp active(String id) {
        SonyApp app = stage.activeApp();
        check(app != null && id.equals(app.appId()), "active native module: " + id);
        check(stage.helpText().isEmpty(), "no unimplemented-app fallback for " + id);
        return app;
    }
    private void open(String entry, String module) { stage.openSonyApp(entry, new Bundle()); active(module); }
    private Bitmap frame(String label) {
        stage.originalView.freezeComparison(FIXED_TIME, 0);
        Bitmap frame = stage.originalView.copyNativeFrame();
        try {
            check(stage.originalView.renderError() == null, label + " renders without resource errors: " + stage.originalView.renderError());
            check(frame.getWidth() == 240 && frame.getHeight() == 320, label + " uses native 240x320 LCD");
            return frame;
        } catch (Throwable error) { frame.recycle(); throw error; }
    }
    private void render(String label) { Bitmap frame = frame(label); frame.recycle(); }
    private void export(String name) throws Exception {
        final Bitmap[] bitmap = {null};
        ui(() -> bitmap[0] = frame(name));
        try {
            File directory = getTargetContext().getExternalFilesDir(null);
            check(directory != null, "app external-files directory available");
            File target = new File(directory, "native-shell-" + name + ".png");
            try (FileOutputStream stream = new FileOutputStream(target)) {
                check(bitmap[0].compress(Bitmap.CompressFormat.PNG, 100, stream), "PNG encoded: " + target.getName());
            }
            check(target.length() > 0, "screenshot exported: " + target.getAbsolutePath());
            exports.add(target.getAbsolutePath());
        } finally { if (bitmap[0] != null) bitmap[0].recycle(); }
    }
    private void modules() {
        List<SonyApp> modules = stage.nativeApplications();
        check(modules.size() == MODULE_IDS.length, "all registered directly constructed modules present (none silently omitted)");
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < MODULE_IDS.length; i++) {
            SonyApp app = modules.get(i);
            check(ids.add(app.appId()) && MODULE_IDS[i].equals(app.appId()), "module order/id: " + MODULE_IDS[i]);
            check(("dev.k770.nativeui." + MODULE_CLASSES[i]).equals(app.getClass().getName()), "concrete module loaded: " + MODULE_CLASSES[i]);
        }
    }
    private static String icon(OriginalMenu.Entry entry, String position) {
        for (OriginalMenu.Icon icon : entry.icons()) if (position.equals(icon.position())) return icon.identifier();
        throw new AssertionError("Missing original " + position + " icon: " + entry.id());
    }
    private static int original565(int color) {
        int r = color & 255, g = (color >>> 8) & 255, b = (color >>> 16) & 255;
        return 0xff000000 | ((r >> 3) * 255 / 31 << 16) | ((g >> 2) * 255 / 63 << 8) | (b >> 3) * 255 / 31;
    }
    private void iconPixels(Bitmap bitmap, int index, boolean selected, int focus) throws Exception {
        OriginalIcon source = stage.originalView.artwork.resources.icon(icon(nav().entries().get(index), selected ? "selected" : "unselected"));
        int[] pixels = source.copyArgb();
        // Independent recovered enum13 constants, deliberately not OriginalDesktopGeometry.
        int boxX = 9 + (index % 3) * 75 - (selected ? 9 : 0), boxY = 64 + (index / 3) * 55 - (selected ? 8 : 0);
        int x0 = boxX + ((selected ? 91 : 73) - source.width) / 2, y0 = boxY + ((selected ? 69 : 53) - source.height) / 2;
        int coverX = (focus % 3) * 75, coverY = 56 + (focus / 3) * 55, compared = 0;
        for (int y = 0; y < source.height; y++) for (int x = 0; x < source.width; x++) {
            int raw = pixels[y * source.width + x], px = x0 + x, py = y0 + y;
            if ((raw >>> 24) != 255 || px < 0 || px >= 240 || py < 0 || py >= 290) continue;
            if (!selected && px >= coverX && px < coverX + 91 && py >= coverY && py < coverY + 69) continue;
            if (bitmap.getPixel(px, py) != original565(raw)) throw new AssertionError("Original icon pixel mismatch cell=" + index + " selected=" + selected + " at " + px + "," + py);
            compared++;
        }
        check(compared >= 16, "cell " + index + " " + (selected ? "selected" : "normal") + " original opaque pixels match RGB565: " + compared);
    }
    private void grid() throws Exception {
        check(nav().screen() == NativeNavigation.Screen.HOME, "HOME starts on standby");
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        check(nav().selectedIndex() == 4 && "Messaging".equals(nav().selectedEntry().id()), "original initial focus is Main4 Messaging");
        check(nav().entries().size() == 12, "original desktop has 12 cells");
        for (int i = 0; i < 12; i++) check(MAIN_IDS[i].equals(nav().entries().get(i).id()), "original desktop order " + i);
        int[] arrows = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
        int[] deltas = {-3, 3, -1, 1};
        for (int cell = 0; cell < 12; cell++) for (int direction = 0; direction < 4; direction++) {
            nav().selectIndex(cell); key(arrows[direction]);
            check(nav().selectedIndex() == (cell + deltas[direction] + 12) % 12, "all48 arrows: " + cell + "/" + direction);
            render("grid " + cell + "/" + direction);
        }
        nav().selectIndex(4); Bitmap normal = frame("normal icons");
        try { for (int cell = 0; cell < 12; cell++) if (cell != 4) iconPixels(normal, cell, false, 4); }
        finally { normal.recycle(); }
        nav().selectIndex(11); normal = frame("normal Messaging icon");
        try { iconPixels(normal, 4, false, 11); } finally { normal.recycle(); }
        for (int cell = 0; cell < 12; cell++) {
            nav().selectIndex(cell); Bitmap selected = frame("selected icon " + cell);
            try { iconPixels(selected, cell, true, cell); } finally { selected.recycle(); }
        }
        key(KeyEvent.KEYCODE_ESCAPE);
        check(nav().screen() == NativeNavigation.Screen.HOME, "Escape from grid returns to standby");
    }
    private void renderTree(Set<String> seen) throws Exception {
        String path = nav().currentMenu().xml.path;
        check(seen.add(path), "unique original inline menu " + nav().currentMenu().id());
        render("inline " + path);
        for (int row = 0; row < nav().entries().size(); row++) {
            nav().selectIndex(row); render("inline " + path + "/" + row);
            OriginalMenu.Entry entry = nav().selectedEntry();
            for (int branch = 0; branch < entry.menus().size(); branch++) {
                nav().openChildMenu(branch); renderTree(seen); nav().back();
                check(path.equals(nav().currentMenu().xml.path) && nav().selectedIndex() == row, "inline Back preserves occurrence/focus");
            }
        }
    }
    private void originalMenus() throws Exception {
        mainMenu(); Set<String> seen = new HashSet<>(); renderTree(seen);
        check(seen.size() == 38, "all38 original inline menus render without executing leaf actions");
    }
    private void awaitSettings() throws Exception {
        awaitUi("native settings worker completes", 15000,
                () -> !((Boolean) field(field(active("settings"), "page"), "busy")));
    }
    private void appSurfaces() throws Exception {
        String[][] routes = {
            {"Calls", "phone", "phone"}, {"Phonebook", "phone"}, {"Dial", "phone"},
            {"Msg_Inbox", "messages", "messages"}, {"Msg_Drafts", "messages"}, {"Msg_Outbox", "messages"},
            {"Msg_SentItems", "messages"}, {"Msg_SavedItems", "messages"}, {"Msg_Templates", "messages"}, {"Msg_VoiceMail", "messages"},
            {"Camera", "imaging"}, {"InternetServices", "imaging"}, {"PlayNow", "imaging"}, {"RSS_Reader", "rss"}, {"PictureEditor", "imaging"}, {"MusicRecognition", "imaging"},
            {"MediaPlayer", "media", "music"}, {"MediaPlayer_Video", "media"}, {"FMRadio", "media"}, {"SoundRecorder", "media"}, {"LatestPicture", "media"},
            {"Menu_ViewNotes", "organizer", "tools"}, {"Menu_ViewAllToDos", "organizer"}, {"Application_Calculator_Id", "organizer"},
            {"Menu_CalendarMain", "organizer"}, {"Menu_StopWatch", "organizer"}, {"Menu_Timer", "organizer"},
            {"MenuItem_SetTemporaryAlarm", "organizer"}, {"Menu_CodeWallet", "codememo"},
            {"FileManager", "files", "files"}, {"ShellSetup", "settings", "settings"},
            {"Settings_Status_Id", "status"}, {"UICLH_MenuItem_CallInfo_CallTime","counters"}, {"UICLH_MenuItem_CallInfo_SMSCounter","counters"}, {"UINW_PS_DATA_COUNTERS","settings"}, {"SetupWizard_Id", "settings"}, {"ReadyToRun", "settings"}, {"Settings_SetLanguage_Id", "settings"}, {"Settings_Brightness_Id", "settings"},
            {"Settings_Background_Id", "display"}, {"Display_SetTheme_Id", "display"},
            {"Settings_Greeting_Id", "idle"}, {"Settings_ScreenSaver_Id", "idle"},
            {"Settings_ClockSize_Id", "idle"}, {"Display_SetLineTags_Id", "idle"},
            {"Settings_KeySound_Id", "sounds"}, {"Settings_Sounds_SetRingSignal_Id", "sounds"}, {"Settings_Sounds_SetMessageAlert_Id", "messages"},
            {"Settings_RightNow_Id", "events"}, {"DemoMode_Id", "demo"}, {"SetShortcuts_Id", "shortcuts"}, {"FlightMode_Id", "settings"}, {"MenuItem_Bt_Activation", "settings"}, {"Menu_FlashLight", "light"}, {"MenuItem_Bt_MyDevices", "bluetooth"}, {"MenuItem_Bt_HID", "remote"}, {"Settings_AnswerMode_Id", "answer"}, {"UINW_SS_CALL_WAITING", "connections"}, {"InternetAccount", "settings"}
        };
        final Set<String> originalIds = new HashSet<>();
        try (InputStream input = getTargetContext().getAssets().open("sony/fs/tpa/preset/system/menu/menu.ml")) {
            for (OriginalMenu.Entry entry : OriginalMenu.parse(input).entries()) originalIds.add(entry.id());
        }
        for (String[] route : routes) {
            check("Dial".equals(route[0]) || "ShellSetup".equals(route[0]) || originalIds.contains(route[0]), "route backed by original menu: " + route[0]);
            ui(() -> { stage.home(); open(route[0], route[1]); });
            if ("settings".equals(route[1])) awaitSettings();
            ui(() -> { active(route[1]); render(route[0]); });
            if (route.length > 2) export(route[2]);
        }
        // Check real menu activation too, rather than only direct module entry routing.
        ui(() -> { mainMenu(); enter("Messaging"); enter("Msg_Inbox"); active("messages"); render("Messaging > Inbox"); });
        ui(() -> { mainMenu(); enter("MediaPlayer"); active("media"); render("main > Music"); });
        ui(() -> { mainMenu(); enter("FileManager"); active("files"); render("main > Files"); });
        ui(() -> { mainMenu(); enter("Phonebook"); active("phone"); render("main > Contacts"); });
        ui(() -> { mainMenu(); enter("MenuItem_SetTemporaryAlarm"); active("organizer"); render("main > Alarms"); });
        ui(() -> { mainMenu(); enter("Camera"); active("imaging"); render("main > Camera boundary"); });
        ui(() -> { mainMenu(); enter("Settings"); check(stage.activeApp() == null && nav().screen() == NativeNavigation.Screen.LIST, "Settings retains original tabs"); render("original Settings tabs"); });
    }
    private void deniedSurfaces() throws Exception {
        ui(() -> {
            open("Dial", "phone");
            active("phone").activityResult(7702, Activity.RESULT_CANCELED, null);
            check(((String) field(active("phone"), "notice")).contains("Default phone was not changed"), "denied phone role explains that role was not changed");
            render("phone role denied");
            active("phone").permissionResult(7701, new String[]{Manifest.permission.READ_CONTACTS}, new int[]{PackageManager.PERMISSION_DENIED});
            check(((String) field(active("phone"), "notice")).contains("Permission was not granted"), "phone denied permission has a visible explanation");
            render("phone permission denied");
            stage.home(); open("Msg_Inbox", "messages");
            check(((String) field(active("messages"), "problem")).contains("Allow SMS access"), "SMS denied-read status is explicit");
            render("SMS access denied");
            stage.home(); open("MediaPlayer", "media");
            check(((String) field(active("media"), "status")).contains("Allow access"), "music denied-read status is explicit");
            active("media").permissionResult(7730, new String[]{Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE}, new int[]{PackageManager.PERMISSION_DENIED});
            check(((String) field(active("media"), "status")).contains("permission denied"), "media denied-result status is explicit");
            render("media denied result");
            stage.home(); open("FileManager", "files");
        });
        awaitUi("files permission status finishes loading", 10000,
                () -> !((Boolean) field(field(active("files"), "session"), "loading")));
        ui(() -> {
            check(field(field(active("files"), "session"), "tree") == null, "files stay at unenrolled-folder status");
            render("SAF permission absent");
        });
    }
    private void mapping() throws Exception {
        ui(() -> {
            int before = outgoing.size();
            key(KeyEvent.KEYCODE_MENU);
            active("phone");
            check(stage.options() == null, "short physical MENU82 opens native Calls, never shell options");
            check(outgoing.size() == before || onlyPermissionIntents(before), "Calls never redirects to Android DIAL");
            check(((Integer) field(active("phone"), "page")) == 3 || ((Integer) field(active("phone"), "page")) == 9,
                    "standby MENU opens Calls history or its denied-access notice");
            render("short MENU Calls");
            stage.home(); character('1'); character('2'); character('3');
            check("123".equals(stage.number()), "standby physical digits accumulate");
            key(KeyEvent.KEYCODE_SOFT_RIGHT);
            check(stage.standbyDial.visible()&&"123".equals(stage.number()),"standby More retains number");
            key(KeyEvent.KEYCODE_BACK);key(KeyEvent.KEYCODE_DEL);
            check("12".equals(stage.number()) && nav().screen() == NativeNavigation.Screen.HOME, "Clear deletes one digit");
            key(KeyEvent.KEYCODE_BACK);
            check(stage.number().isEmpty(), "single BACK is navigation: clears entire pending number");
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            key(KeyEvent.KEYCODE_BACK, 649);
            check(nav().screen() == NativeNavigation.Screen.HOME, "BACK navigates away from the grid");
            key(KeyEvent.KEYCODE_DPAD_CENTER); enter("Messaging"); enter("Messaging_Email"); choose("Msg_Email_Drafts");
            check(nav().emailMenu() && nav().entries().size()==7, "observed seven-row Email menu");
            stage.right();
            check(!stage.helpText().isEmpty() && stage.helpTitle().equals("Drafts"), "Email Info resolves the selected original help label");
            render("Email Drafts Info");
            stage.back();
            check(stage.helpText().isEmpty() && "Msg_Email_Drafts".equals(nav().selectedEntry().id()), "closing Email Info preserves focus");
            key(KeyEvent.KEYCODE_BACK);
            check("Messaging_Email".equals(nav().selectedEntry().id()), "single BACK pops nested original route");
            key(KeyEvent.KEYCODE_ESCAPE);
            check(nav().screen() == NativeNavigation.Screen.MAIN && nav().selectedIndex() == 4, "Escape performs Back navigation to retained grid focus");
            stage.home(); open("Dial", "phone"); character('4'); character('5');
            key(KeyEvent.KEYCODE_SOFT_RIGHT);
            check("4".equals(active("phone").save().getBundle("dial").getString("text")), "dedicated right softkey clears a dial digit");
            key(KeyEvent.KEYCODE_BACK);
        });
        awaitUi("single BACK exits native dial without dialing", 3000, () -> stage.activeApp() == null);
        // Restore a local-only composer fixture; no recipient provider or send APIs are touched.
        ui(() -> {
            open("Msg_WriteNew", "messages");
            Bundle saved = active("messages").save();
            saved.putString("page", "BODY"); saved.putBundle("number", new SonyEditor("5550100", true).save());
            saved.putBundle("body", new SonyEditor("Local test draft", false).save()); saved.putLong("draft_id", -1);
            active("messages").restore(saved);
            key(KeyEvent.KEYCODE_BACK);
            check("EXIT_CHOOSER".equals(active("messages").save().getString("page")), "single Back opens draft exit choices");
            key(KeyEvent.KEYCODE_BACK);
            check("BODY".equals(active("messages").save().getString("page")), "Back cancels exit without losing the draft");
            key(KeyEvent.KEYCODE_SOFT_RIGHT);
            check("BODY_MORE".equals(active("messages").save().getString("page")), "right softkey reaches composer More");
            key(KeyEvent.KEYCODE_ESCAPE);
            check("BODY".equals(active("messages").save().getString("page")), "Escape returns to the message");
            key(KeyEvent.KEYCODE_MENU);
            check("RECIPIENT_CHOOSER".equals(active("messages").save().getString("page")), "short MENU continues to Send to");
            key(KeyEvent.KEYCODE_DPAD_UP);
            key(KeyEvent.KEYCODE_DPAD_CENTER);
            check("NUMBER".equals(active("messages").save().getString("page")), "enter phone number retains the fixture");
            key(KeyEvent.KEYCODE_MENU);
            check("SEND_REVIEW".equals(active("messages").save().getString("page")), "OK opens review");
            render("displayed Send review before holding MENU");
            SonyApp app = active("messages");
            Bundle before = app.save(); int outgoingBefore = outgoing.size();
            long up = SystemClock.uptimeMillis(), down = up - 700;
            stage.dispatchKeyEvent(new KeyEvent(down, down, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 0));
            check("SEND_REVIEW".equals(app.save().getString("page")) && stage.options() == null, "MENU down defers LSK/Send and shell options");
            stage.dispatchKeyEvent(new KeyEvent(down, down + 650, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU, 1, 0,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, KeyEvent.FLAG_LONG_PRESS));
            check("SEND_REVIEW".equals(app.save().getString("page")), "held MENU repeat never activates Send");
            stage.dispatchKeyEvent(new KeyEvent(down, up, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MENU, 0));
            check(stage.options() != null && stage.options().contains("Choose Home launcher"), "long MENU opens launcher options");
            check("SEND_REVIEW".equals(app.save().getString("page")) && !((Boolean) field(app, "sending")), "long MENU never triggers messages LSK Send");
            check(outgoing.size() == outgoingBefore, "long MENU starts no send/role/permission activity");
            check(equal(before.getBundle("body").getString("text"), app.save().getBundle("body").getString("text")), "long MENU preserves draft body");
            render("held MENU options over composer"); key(KeyEvent.KEYCODE_ESCAPE);
            check(stage.options() == null && stage.activeApp() == app, "Escape closes options and retains app");
            stage.home(); key(KeyEvent.KEYCODE_MENU, 650);
            check(stage.options() != null && stage.activeApp() == null, "650ms MENU on standby opens options without first opening Calls");
            key(KeyEvent.KEYCODE_BACK);
            check(stage.options() == null, "single BACK closes options");
        });
    }
    private boolean onlyPermissionIntents(int from) {
        for (int i = from; i < outgoing.size(); i++) if (!"android.content.pm.action.REQUEST_PERMISSIONS".equals(outgoing.get(i).getAction())) return false;
        return true;
    }
    private void editor() throws Exception {
        SonyEditor editor = new SonyEditor();
        check(editor.key(0, '2', 0) && "a".equals(editor.text), "multi-tap 2 starts a");
        editor.key(0, '2', 0); check("b".equals(editor.text), "multi-tap repeated 2 cycles b");
        editor.key(0, '2', 0); check("c".equals(editor.text), "multi-tap repeated 2 cycles c");
        editor.key(0, '2', 0); check("2".equals(editor.text), "multi-tap cycle includes digit");
        editor.key(0, '2', 0); check("a".equals(editor.text), "multi-tap wraps group");
        editor.key(0, '3', 0); check("ad".equals(editor.text), "different multi-tap key commits previous character");
        editor.commit(); editor.key(0, '3', 0); check("add".equals(editor.text), "explicit commit starts new same-key character");
        Thread.sleep(950); editor.key(0, '3', 0); check("addd".equals(editor.text), "multi-tap timeout starts new character");
        editor.set(""); editor.key(0, 'A', 0); editor.key(0, 'z', 0); editor.key(0, 0x00e9, 0);
        check("Az\u00e9".equals(editor.text), "direct alpha input preserves case and accented characters");
        editor.key(SonyApp.LEFT, 0, 0); editor.key(0, 'X', 0);
        check("AzX\u00e9".equals(editor.text) && editor.cursor == 3, "direct alpha inserts at physical cursor");
        editor.key(SonyApp.CLEAR, 0, 0); check("Az\u00e9".equals(editor.text) && editor.cursor == 2, "CLEAR deletes before cursor");
        editor.set("A"); editor.key(0, 0x1f642, 0); editor.key(0, 'B', 0);
        check("A\ud83d\ude42B".equals(editor.text) && editor.cursor == 4, "supplementary Unicode input inserts intact surrogate pair");
        editor.key(SonyApp.LEFT, 0, 0); check(editor.cursor == 3, "LEFT crosses ASCII character");
        editor.key(SonyApp.LEFT, 0, 0); check(editor.cursor == 1, "LEFT crosses complete surrogate pair");
        editor.key(SonyApp.RIGHT, 0, 0); check(editor.cursor == 3, "RIGHT crosses complete surrogate pair");
        editor.key(SonyApp.CLEAR, 0, 0); check("AB".equals(editor.text) && editor.cursor == 1, "CLEAR removes complete surrogate pair");
        editor.set(""); editor.key(SonyApp.CLEAR, 0, 0); check(editor.text.isEmpty() && editor.cursor == 0, "CLEAR on empty input is safe");
        SonyEditor numeric = new SonyEditor("", true);
        numeric.key(0, '2', 0); numeric.key(0, '2', 0); numeric.key(0, '+', 0);
        check("22+".equals(numeric.text) && !numeric.key(0, 'a', 0), "numeric mode inserts literal digits and rejects letters");
        editor.set("abcd"); editor.cursor = 2; editor.maximum = 123;
        SonyEditor restored = new SonyEditor(); restored.restore(editor.save());
        check("abcd".equals(restored.text) && restored.cursor == 2 && restored.maximum == 123 && !restored.numeric, "editor Bundle recreation preserves text/cursor/mode/limit");
        editor.set(""); editor.key(0, '2', 0); restored.restore(editor.save()); restored.key(0, '2', 0);
        check("aa".equals(restored.text), "restoring editor commits transient multi-tap state");
        restored.restore(numeric.save()); check(restored.numeric && "22+".equals(restored.text), "numeric mode survives recreation");
    }
    private void english() throws Exception {
        OriginalLanguage raw;
        try (InputStream input = getTargetContext().getAssets().open("sony/fs/tpa/preset/system/language/en.lng")) { raw = OriginalLanguage.read(input); }
        final OriginalResources[] resolver = {null};
        ui(() -> resolver[0] = stage.originalView.artwork.resources);
        check(raw.resourceCount() == 8898, "raw actual compressed LNG has 8898 resources");
        Map<String, Integer> lowest = new LinkedHashMap<>();
        for (int slot = 0; slot < raw.resourceCount(); slot++) {
            String text = raw.slot(slot).text;
            if (!lowest.containsKey(text)) lowest.put(text, slot);
        }
        long started = SystemClock.elapsedRealtime();
        for (Map.Entry<String, Integer> row : lowest.entrySet()) {
            int slot = resolver[0].englishSlot(row.getKey());
            if (slot != row.getValue() || !row.getKey().equals(raw.slot(slot).text)) throw new AssertionError("Fast English index differs from actual LNG at slot " + row.getValue());
        }
        check(lowest.size() > 5000, "fast English lookup verifies all unique original words/phrases and lowest duplicate slots: " + lowest.size());
        log.append("INFO full English index verification ms=").append(SystemClock.elapsedRealtime() - started).append('\n');
        String[] known = {"Calls", "Menu", "Select", "Back", "Open", "More", "Call", "Clear", "Flight mode", "Info",
                "Messaging", "Write new", "Inbox", "Email", "RSS reader", "Drafts", "Outbox", "Sent messages", "Saved messages", "My friends", "Call voicemail", "Templates", "Settings"};
        ui(() -> {
            for (String word : known) check(word.equals(stage.originalView.original(word)) && word.equals(raw.slot(resolver[0].englishSlot(word)).text), "known original English label: " + word);
        });
        for (String absent : new String[]{"__definitely_absent_sony_shell_test__", " Calls", "Calls ", "cAlLs"}) {
            boolean rejected = false;
            try { resolver[0].englishSlot(absent); } catch (FileNotFoundException expected) { rejected = true; }
            check(rejected, "English lookup rejects absent/non-exact text: " + absent);
        }
    }
    private void recreate() throws Exception {
        ui(() -> { replacing = stage; replacement = null; resumed = new CountDownLatch(1); stage.recreate(); });
        check(resumed.await(15, TimeUnit.SECONDS), "replacement Activity resumes within15 seconds");
        check(replacement != null && replacement != replacing, "recreation creates a replacement Activity");
        stage = replacement; resumed = null;
        awaitOriginal();
        ui(this::modules);
    }
    private void recreation() throws Exception {
        final String[] savedRoute = {null};
        ui(() -> { mainMenu(); enter("Messaging"); enter("Messaging_Email"); choose("Msg_Email_Drafts"); savedRoute[0] = nav().saveState(); });
        recreate();
        ui(() -> {
            check(savedRoute[0].equals(nav().saveState()), "recreation preserves full nested route and every menu focus");
            render("recreated original Email route"); key(KeyEvent.KEYCODE_ESCAPE);
            check("Messaging_Email".equals(nav().selectedEntry().id()), "recreated Back restores original parent focus");
            stage.home(); mainMenu(); enter("Messaging"); choose("Msg_WriteNew");
            stage.activate(); SonyApp app = active("messages"); Bundle state = app.save();
            SonyEditor number = new SonyEditor("5550100", true), body = new SonyEditor("Unsaved \ud83d\ude42 draft", false); body.cursor = 8;
            state.putString("page", "BODY"); state.putBundle("number", number.save()); state.putBundle("body", body.save()); state.putLong("draft_id", -1);
            app.restore(state); savedRoute[0] = nav().saveState(); render("unsaved native message draft");
        });
        recreate();
        ui(() -> {
            Bundle state = active("messages").save();
            check(savedRoute[0].equals(nav().saveState()), "active-app recreation preserves original parent route");
            check("BODY".equals(state.getString("page")), "active composer page survives Activity recreation");
            check("5550100".equals(state.getBundle("number").getString("text")), "draft recipient survives Activity recreation");
            check("Unsaved \ud83d\ude42 draft".equals(state.getBundle("body").getString("text")) && state.getBundle("body").getInt("cursor") == 8,
                    "unsaved draft text/surrogates/cursor survive Activity recreation");
            render("recreated native composer");
            key(KeyEvent.KEYCODE_MENU, 650); check(stage.options() != null, "options available before HOME reset");
            callActivityOnNewIntent(stage, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
            check(stage.activeApp() == null && stage.options() == null && stage.number().isEmpty() && stage.helpText().isEmpty()
                    && nav().screen() == NativeNavigation.Screen.HOME, "HOME intent resets active app/options/input/route to standby");
            render("HOME reset");
        });
    }
    private void boundaries() {
        boolean imagingSeen = false;
        for (Intent intent : outgoing) {
            check(!Intent.ACTION_DIAL.equals(intent.getAction()) && !Intent.ACTION_SENDTO.equals(intent.getAction())
                    && !Intent.ACTION_CALL.equals(intent.getAction()), "no legacy Android DIAL/SENDTO/CALL redirect: " + intent.getAction());
            ComponentName component = intent.getComponent();
            if (component != null && component.getClassName().startsWith("dev.k770.nativeui.imaging.")) {
                check(getTargetContext().getPackageName().equals(component.getPackageName()), "imaging boundary is explicit own-package native Activity");
                imagingSeen = true;
            }
        }
        check(imagingSeen, "imaging native Activity boundaries observed and blocked before hardware/browser launch");
    }
    @Override public void onStart() {
        ActivityMonitor blocker = null;
        try {
            captureEnvironment();
            blocker = new ActivityMonitor() {
                @Override public ActivityResult onStartActivity(Intent intent) {
                    ComponentName component = intent.getComponent();
                    if (component != null && getTargetContext().getPackageName().equals(component.getPackageName())
                            && NativeLauncherActivity.class.getName().equals(component.getClassName())) return null;
                    outgoing.add(new Intent(intent));
                    return new ActivityResult(Activity.RESULT_CANCELED, null);
                }
            };
            addMonitor(blocker);
            stage = (NativeLauncherActivity) startActivitySync(new Intent(getTargetContext(), NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            awaitOriginal();
            // Loading succeeds only if every registered constructor succeeded; incomplete registration is fatal.
            ui(this::modules);
            test("original desktop and original icon pixels", () -> ui(this::grid));
            test("all original inline menus", () -> ui(this::originalMenus));
            test("native modules and menu routes", this::appSurfaces);
            test("role/permission denied surfaces", this::deniedSurfaces);
            test("physical Qin MENU/BACK and held-send protection", this::mapping);
            test("SonyEditor physical input and saved state", this::editor);
            test("raw original LNG versus fast English mapping", this::english);
            test("route and active draft recreation, HOME reset", this::recreation);
            test("native-only activity boundaries", () -> ui(this::boundaries));
        } catch (Throwable failure) { failures++; log.append("FAIL setup\n").append(android.util.Log.getStackTraceString(failure)); }
        finally {
            // Keep the blocker installed through pause/destroy. Restoring prefs earlier would let
            // message pause/save overwrite the original draft with the test draft afterwards.
            try {
                if (replacement != null && replacement != stage && !replacement.isDestroyed()) stage = replacement;
                if (stage != null && !stage.isDestroyed()) {
                    destroyed = new CountDownLatch(1);
                    ui(() -> { stage.home(); if (stage.originalView != null) stage.originalView.stop(); stage.finish(); });
                    check(destroyed.await(10, TimeUnit.SECONDS), "test Activity destroyed before fixture restoration");
                }
            } catch (Throwable failure) { failures++; log.append("FAIL lifecycle cleanup\n").append(android.util.Log.getStackTraceString(failure)); }
            try { restorePreferences(); } catch (Throwable failure) { failures++; log.append("FAIL preference cleanup\n").append(android.util.Log.getStackTraceString(failure)); }
            try { verifyEnvironment(); } catch (Throwable failure) { failures++; log.append("FAIL environment cleanup\n").append(android.util.Log.getStackTraceString(failure)); }
            if (blocker != null) removeMonitor(blocker);
        }
        Bundle result = new Bundle();
        result.putInt("checks", checks); result.putInt("failures", failures);
        result.putStringArrayList("screenshots", new ArrayList<>(exports));
        result.putString("stream", (failures == 0 ? "PASS " : "FAIL ") + checks + " checks; " + failures + " failing groups\n" + log
                + "Limits: no actual calls/SMS, camera/browser/photo launch, playback/recording, alarm writes, provider mutations, permission grants or system-setting writes. Handset timing, real service fixtures and exact font raster fidelity require separate validation.\n");
        finish(failures == 0 ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }
}
