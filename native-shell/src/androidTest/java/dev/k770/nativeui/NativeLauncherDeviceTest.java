package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Dependency-free device runner. All outgoing activities are intercepted before launch. */
public final class NativeLauncherDeviceTest extends Instrumentation {
    private static final long FIXED_TIME = 1796983500000L;
    private static final String[] MAIN_IDS = {"PlayNow", "InternetServices", "Entertainment",
            "Camera", "Messaging", "MediaPlayer", "FileManager", "Phonebook",
            "MenuItem_SetTemporaryAlarm", "Calls", "Organizer", "Settings"};
    private final StringBuilder log = new StringBuilder();
    private final List<Intent> outgoing = new ArrayList<>();
    private NativeLauncherActivity stage;
    private volatile NativeLauncherActivity recreated;
    private volatile NativeLauncherActivity recreating;
    private volatile CountDownLatch resumed;
    private int checks;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    @Override public void callActivityOnResume(Activity activity) {
        super.callActivityOnResume(activity);
        CountDownLatch waiting = resumed;
        if (waiting != null && activity instanceof NativeLauncherActivity && activity != recreating) {
            recreated = (NativeLauncherActivity) activity;
            waiting.countDown();
        }
    }

    private void check(boolean yes, String message) {
        if (!yes) throw new AssertionError(message);
        checks++;
        log.append("PASS ").append(message).append('\n');
    }

    private interface UiWork { void run() throws Exception; }
    private void ui(UiWork work) {
        final Throwable[] failure = {null};
        runOnMainSync(() -> { try { work.run(); } catch (Throwable ex) { failure[0] = ex; } });
        if (failure[0] != null) throw new AssertionError("UI-thread check failed", failure[0]);
    }

    // Called only on the UI thread; dispatch both edges to exercise Activity input routing.
    private void key(int code) {
        check(stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code)), "key down handled: " + code);
        check(stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code)), "key up handled: " + code);
    }

    private void character(char value) {
        if (value == '*') { key(KeyEvent.KEYCODE_STAR); return; }
        if (value == '#') { key(KeyEvent.KEYCODE_POUND); return; }
        KeyEvent[] events = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD).getEvents(new char[]{value});
        check(events != null && events.length > 0, "virtual keyboard produces " + value);
        for (KeyEvent event : events) stage.dispatchKeyEvent(event);
    }

    private NativeNavigation nav() { return stage.navigation(); }
    private void main() { stage.home(); key(KeyEvent.KEYCODE_DPAD_CENTER); }
    private void choose(String id) {
        for (int i = 0; i < nav().entries().size(); i++) {
            if (id.equals(nav().entries().get(i).id())) { nav().selectIndex(i); return; }
        }
        throw new AssertionError("Missing original entry " + id);
    }
    private void open(String id) { choose(id); key(KeyEvent.KEYCODE_DPAD_CENTER); }

    private Bitmap frame(String label) {
        stage.originalView.freezeComparison(FIXED_TIME, 0);
        Bitmap bitmap = stage.originalView.copyNativeFrame();
        check(stage.originalView.renderError() == null, label + " renders without resource errors: " + stage.originalView.renderError());
        check(bitmap.getWidth() == 240 && bitmap.getHeight() == 320, label + " uses 240x320 LCD coordinates");
        return bitmap;
    }

    private void render(String label) { Bitmap bitmap = frame(label); bitmap.recycle(); }

    private void export(String name) throws Exception {
        final Bitmap[] bitmap = {null};
        ui(() -> bitmap[0] = frame(name));
        try {
            File directory = getTargetContext().getExternalFilesDir(null);
            check(directory != null, "external files directory available");
            File file = new File(directory, "native-validation-" + name + ".png");
            try (OutputStream stream = new FileOutputStream(file)) {
                check(bitmap[0].compress(Bitmap.CompressFormat.PNG, 100, stream), "PNG encoded: " + name);
            }
            check(file.length() > 0, "PNG exported: " + file.getAbsolutePath());
        } finally { if (bitmap[0] != null) bitmap[0].recycle(); }
    }

    private static String icon(OriginalMenu.Entry entry, String position) {
        for (OriginalMenu.Icon value : entry.icons()) if (position.equals(value.position())) return value.identifier();
        return null;
    }

    private static int original565(int color) {
        // Independent expected transport: original icon red/blue swap, then LCD RGB565 expansion.
        int r = color & 255, g = (color >>> 8) & 255, b = (color >>> 16) & 255;
        return 0xff000000 | ((r >> 3) * 255 / 31 << 16)
                | ((g >> 2) * 255 / 63 << 8) | (b >> 3) * 255 / 31;
    }

    private void iconPixels(Bitmap bitmap, int index, boolean selected, int focus) throws Exception {
        OriginalIcon source = stage.originalView.artwork.resources.icon(icon(nav().entries().get(index), selected ? "selected" : "unselected"));
        int[] pixels = source.copyArgb();
        // Recovered enum13 rectangle constants, deliberately not the production geometry helper.
        int boxX = 9 + (index % 3) * 75 - (selected ? 9 : 0);
        int boxY = 64 + (index / 3) * 55 - (selected ? 8 : 0);
        int x0 = boxX + ((selected ? 91 : 73) - source.width) / 2;
        int y0 = boxY + ((selected ? 69 : 53) - source.height) / 2;
        int coverX = (focus % 3) * 75, coverY = 56 + (focus / 3) * 55;
        int compared = 0;
        for (int y = 0; y < source.height; y++) for (int x = 0; x < source.width; x++) {
            int raw = pixels[y * source.width + x], px = x0 + x, py = y0 + y;
            if ((raw >>> 24) != 255 || px < 0 || px >= 240 || py < 0 || py >= 290) continue;
            if (!selected && px >= coverX && px < coverX + 91 && py >= coverY && py < coverY + 69) continue;
            if (bitmap.getPixel(px, py) != original565(raw))
                throw new AssertionError("Original icon pixel mismatch cell=" + index + " selected=" + selected + " at " + px + "," + py);
            compared++;
        }
        check(compared >= 16, "cell " + index + " " + (selected ? "selected" : "normal") + " original opaque pixels match swapped RGB565: " + compared);
    }

    private void grid() throws Exception {
        check(nav().screen() == NativeNavigation.Screen.HOME, "Activity starts on standby");
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        check(nav().selectedIndex() == 4 && "Messaging".equals(nav().selectedEntry().id()), "original Main4 starts on Messaging");
        check(nav().entries().size() == MAIN_IDS.length, "original 12 visible desktop cells");
        for (int i = 0; i < MAIN_IDS.length; i++) check(MAIN_IDS[i].equals(nav().entries().get(i).id()), "desktop source order " + i + ": " + MAIN_IDS[i]);
        int[] codes = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT};
        int[] deltas = {-3, 3, -1, 1};
        for (int i = 0; i < 12; i++) for (int direction = 0; direction < 4; direction++) {
            nav().selectIndex(i); key(codes[direction]);
            check(nav().selectedIndex() == (i + deltas[direction] + 12) % 12, "grid arrow " + i + "/" + direction);
            render("grid arrow " + i + "/" + direction);
        }
        nav().selectIndex(4);
        Bitmap normal = frame("Main4 pixels");
        try { for (int i = 0; i < 12; i++) if (i != 4) iconPixels(normal, i, false, 4); }
        finally { normal.recycle(); }
        // Give cell4 a turn unselected too, away from the highlight overlap.
        nav().selectIndex(11); normal = frame("cell4 normal pixels");
        try { iconPixels(normal, 4, false, 11); } finally { normal.recycle(); }
        for (int i = 0; i < 12; i++) {
            nav().selectIndex(i); Bitmap selected = frame("selected cell " + i);
            try { iconPixels(selected, i, true, i); } finally { selected.recycle(); }
        }
        nav().selectIndex(4);
        key(KeyEvent.KEYCODE_BACK);
        check(nav().screen() == NativeNavigation.Screen.HOME, "Back from main returns to standby");
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        check(nav().selectedIndex() == 4, "warm main retains focus");
    }

    private void messaging() throws Exception {
        main(); open("Messaging");
        String[][] expected = {
            {"Msg_WriteNew", "Write new", "MESSAGING_MENU_NEW_MESSAGE_ICN"},
            {"Msg_Inbox", "Inbox", "MESSAGING_MENU_UNIFIED_INBOX_ICN"},
            {"Messaging_Email", "Email", "MESSAGING_MENU_EMAIL_ICN"},
            {"RSS_Reader", "RSS reader", "RSS_READER_MENU_ICN"},
            {"Msg_Drafts", "Drafts", "MESSAGING_MENU_UNSENT_ICN"},
            {"Msg_Outbox", "Outbox", "MESSAGING_MENU_OUTBOX_ICN"},
            {"Msg_SentItems", "Sent messages", "MESSAGING_MENU_SENT_ICN"},
            {"Msg_SavedItems", "Saved messages", "MESSAGING_MENU_SAVED_ICN"},
            {"WirelessVillage_Messaging_Menu_Id", "My friends", "MESSAGING_MENU_WV_ICN"},
            {"Msg_VoiceMail", "Call voicemail", "MESSAGING_MENU_VOICEMAIL_ICN"},
            {"Msg_Templates", "Templates", "MESSAGING_MENU_TEMPLATES_ICN"},
            {"Messaging_Unified_Settings", "Settings", "MESSAGING_MENU_ADV_OPTIONS_ICN"}
        };
        check("Menu_Messaging_Id".equals(nav().currentMenu().id()), "Messaging opens its original inline menu");
        check(nav().entries().size() == expected.length, "Messaging profile has exact 12 named entries");
        for (int i = 0; i < expected.length; i++) {
            OriginalMenu.Entry entry = nav().entries().get(i);
            check(expected[i][0].equals(entry.id()) && expected[i][1].equals(stage.originalView.entryName(entry))
                    && expected[i][2].equals(icon(entry, "left")), "exact Messaging ID/English label/icon " + expected[i][0]);
            nav().selectIndex(i); render("Messaging row " + i);
        }
        open("Messaging_Email");
        check("Menu_Email_Id".equals(nav().currentMenu().id()), "Email is a real nested menu");
        String[][] email = {
            {"Msg_Email_WriteNew", "Write new", "EMAIL_MENU_WRITE_NEW_ICN"},
            {"Msg_Email_Inbox", "Inbox", "EMAIL_MENU_INBOX_ICN"},
            {"Msg_Email_Drafts", "Drafts", "EMAIL_MENU_DRAFTS_ICN"},
            {"Msg_Email_Outbox", "Outbox", "EMAIL_MENU_OUTBOX_ICN"},
            {"Msg_Email_SentItems", "Sent email", "EMAIL_MENU_SENT_EMAIL_ICN"},
            {"Msg_Email_SavedItems", "Saved email", "EMAIL_MENU_SAVED_EMAIL_ICN"},
            {"Msg_Email_AutoConfig", "Auto configure", null},
            {"Msg_Email_Settings", "Settings", "EMAIL_MENU_SETTINGS_ICN"},
            {"Msg_Email_Debug", "Debug Menu", null}
        };
        check(nav().entries().size() == email.length, "Email has exact9 original named entries");
        for (int i = 0; i < email.length; i++) {
            OriginalMenu.Entry entry = nav().entries().get(i);
            String actualIcon = icon(entry, "left");
            check(email[i][0].equals(entry.id()) && email[i][1].equals(stage.originalView.entryName(entry))
                    && (email[i][2] == null ? actualIcon == null : email[i][2].equals(actualIcon)),
                    "exact nested Email ID/English label/icon " + email[i][0]);
            nav().selectIndex(i); render("Email row " + i);
        }
        choose("Msg_Email_Drafts"); render("Email Drafts");
        key(KeyEvent.KEYCODE_BACK);
        check("Messaging_Email".equals(nav().selectedEntry().id()), "nested Back retains Messaging Email focus");
        key(KeyEvent.KEYCODE_DPAD_CENTER);
        check("Msg_Email_Drafts".equals(nav().selectedEntry().id()), "reopened Email retains Drafts focus");
        key(KeyEvent.KEYCODE_BACK); key(KeyEvent.KEYCODE_BACK);
        check(nav().screen() == NativeNavigation.Screen.MAIN && nav().selectedIndex() == 4, "Messaging Back restores grid focus4");
    }

    // Render original inline declarations without executing any firmware leaf action.
    // This also checks TabMenu declarations; interactive tab routing is checked separately.
    private void renderTree(Set<String> seen) throws Exception {
        String path = nav().currentMenu().xml.path;
        check(seen.add(path), "unique original inline menu " + nav().currentMenu().id());
        if (nav().entries().isEmpty()) render("empty inline " + path);
        for (int i = 0; i < nav().entries().size(); i++) {
            nav().selectIndex(i); render("inline " + path + " row " + i);
            OriginalMenu.Entry entry = nav().selectedEntry();
            for (int branch = 0; branch < entry.menus().size(); branch++) {
                nav().openChildMenu(branch); renderTree(seen); nav().back();
                check(path.equals(nav().currentMenu().xml.path) && nav().selectedIndex() == i, "inline Back preserves exact occurrence/focus");
            }
        }
    }

    private Intent lastIntent(int before, String label) {
        check(outgoing.size() > before, label + " reaches blocked Android boundary");
        Intent intent = outgoing.get(outgoing.size() - 1);
        check(!Intent.ACTION_CALL.equals(intent.getAction()), label + " never uses ACTION_CALL");
        return intent;
    }

    private void shortcutsAndHandoffs() throws Exception {
        String keys = "123456789*0#";
        for (int i = 0; i < keys.length(); i++) {
            main(); int before = outgoing.size(); character(keys.charAt(i));
            if (i == 2 || i == 4 || i == 10 || i == 11) {
                check(nav().screen() == NativeNavigation.Screen.LIST, "keypad " + keys.charAt(i) + " opens inline menu");
                check(i == 11 || MAIN_IDS[i].equals(nav().currentOwner().id()), "keypad owner " + keys.charAt(i));
                check(outgoing.size() == before, "inline shortcut launches no Android activity");
            } else if (i == 0) {
                check(nav().screen() == NativeNavigation.Screen.MAIN && nav().selectedIndex() == 0 && outgoing.size() == before,
                        "keypad1 retains original unresolved PlayNow entry without invented action");
            } else lastIntent(before, "keypad " + keys.charAt(i));
            render("numeric shortcut " + keys.charAt(i));
        }
        main(); int before = outgoing.size(); open("InternetServices");
        Intent browser = lastIntent(before, "browser");
        Intent selector = browser.getSelector();
        check(browser.hasCategory(Intent.CATEGORY_APP_BROWSER) || selector != null && selector.hasCategory(Intent.CATEGORY_APP_BROWSER), "browser uses Android browser category");
        main(); before = outgoing.size(); open("Camera");
        check(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA.equals(lastIntent(before, "camera").getAction()), "camera opens preview boundary");
        main(); open("Messaging"); before = outgoing.size(); open("Msg_WriteNew");
        Intent sms = lastIntent(before, "SMS composer");
        check(Intent.ACTION_SENDTO.equals(sms.getAction()) && sms.getData() != null && "smsto".equals(sms.getData().getScheme()), "SMS composer uses SENDTO smsto without sending");
        stage.home(); character('1'); character('2'); character('3');
        check("123".equals(stage.number()), "standby numeric input accumulates");
        render("standby number"); before = outgoing.size(); key(KeyEvent.KEYCODE_CALL);
        Intent dial = lastIntent(before, "dialer");
        check(Intent.ACTION_DIAL.equals(dial.getAction()) && "tel".equals(dial.getData().getScheme())
                && "123".equals(dial.getData().getSchemeSpecificPart()), "dialer requests confirmation for exact number");
        key(KeyEvent.KEYCODE_BACK); check(stage.number().isEmpty(), "Back clears pending number");
    }

    private void appsAndOptions() throws Exception {
        stage.home(); key(KeyEvent.KEYCODE_MENU);
        check(stage.options() != null && stage.options().contains("Android apps") && stage.options().contains("Choose Home launcher"), "custom launcher options expose apps and HOME choice");
        render("launcher options");
        key(KeyEvent.KEYCODE_BACK); check(stage.options() == null, "Back closes options");
        main(); open("Organizer"); open("Applications");
        check(nav().screen() == NativeNavigation.Screen.APPS, "original Applications entry opens explicit Android catalog");
        key(KeyEvent.KEYCODE_BACK);
        check("Applications".equals(nav().selectedEntry().id()), "apps Back retains original Applications parent focus");
        main(); open("Entertainment"); open("Games");
        check(nav().screen() == NativeNavigation.Screen.APPS, "original Games entry opens explicit Android catalog");
        key(KeyEvent.KEYCODE_BACK);
        check("Games".equals(nav().selectedEntry().id()), "apps Back retains original Games parent focus");
        stage.home();
        stage.openApps(); stage.refreshApps();
        check(!stage.apps().isEmpty(), "Android catalog contains actual installed launchable apps");
        Set<String> components = new HashSet<>();
        for (NativeAndroidBridge.App app : stage.apps()) {
            ComponentName component = ComponentName.unflattenFromString(app.componentId);
            check(component != null && components.add(app.componentId), "catalog unique component " + app.componentId);
            ActivityInfo info = getTargetContext().getPackageManager().getActivityInfo(component, 0);
            check(info.exported && info.enabled && info.applicationInfo.enabled && !app.label.isEmpty(), "catalog app is installed/enabled/exported " + app.componentId);
        }
        String first = stage.apps().get(stage.appSelection()).componentId;
        render("Android app catalog");
        key(KeyEvent.KEYCODE_SOFT_RIGHT);
        check(stage.options() != null && stage.options().contains("App information") && stage.options().contains("Refresh"), "custom app options use actual catalog");
        key(KeyEvent.KEYCODE_BACK);
        int before = outgoing.size(); key(KeyEvent.KEYCODE_DPAD_CENTER);
        Intent app = lastIntent(before, "Android app launch");
        check(app.getComponent() != null && first.equals(app.getComponent().flattenToString())
                && Intent.ACTION_MAIN.equals(app.getAction()) && app.hasCategory(Intent.CATEGORY_LAUNCHER), "selected installed app handoff preserves exact component");
        character('9'); render("filtered Android apps");
        stage.home();
        check(nav().screen() == NativeNavigation.Screen.HOME && stage.options() == null && stage.number().isEmpty(), "HOME resets options/number and original route");
        key(KeyEvent.KEYCODE_MENU); key(KeyEvent.KEYCODE_DPAD_DOWN); key(KeyEvent.KEYCODE_DPAD_DOWN);
        before = outgoing.size(); key(KeyEvent.KEYCODE_DPAD_CENTER);
        check(android.provider.Settings.ACTION_SETTINGS.equals(lastIntent(before, "Android settings option").getAction()), "settings option requests Android screen only");
        stage.home(); key(KeyEvent.KEYCODE_MENU); key(KeyEvent.KEYCODE_ENDCALL);
        check(nav().screen() == NativeNavigation.Screen.HOME && stage.options() == null, "End key safely closes options to HOME");
        character('7'); key(KeyEvent.KEYCODE_MENU);
        stage.onNewIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        check(nav().screen() == NativeNavigation.Screen.HOME && stage.options() == null && stage.number().isEmpty(), "Android HOME intent resets transient UI safely");
    }

    private void settingsTabs() throws Exception {
        main(); open("Settings");
        String[] menus = {"Settings_General_Id", "Settings_Sounds_Id", "Settings_Display_Id", "Settings_CallInfo_Id", "Menu_Connectivity"};
        check(menus[0].equals(nav().currentMenu().id()), "Settings directly enters original General tab child");
        for (int i = 0; i < menus.length; i++) {
            check(menus[i].equals(nav().currentMenu().id()), "original Settings tab " + i);
            render("Settings tab " + i); key(KeyEvent.KEYCODE_DPAD_RIGHT);
        }
        check(menus[0].equals(nav().currentMenu().id()), "Settings right wraps all five tabs");
        key(KeyEvent.KEYCODE_DPAD_LEFT);
        check(menus[4].equals(nav().currentMenu().id()), "Settings left wraps to Connectivity");
        key(KeyEvent.KEYCODE_BACK);
        check(nav().screen() == NativeNavigation.Screen.MAIN && nav().selectedIndex() == 11, "Back from immediate tab child returns to Settings grid cell");
    }

    private void recreation() throws Exception {
        final String[] saved = {null};
        ui(() -> {
            main(); open("Messaging"); open("Messaging_Email"); choose("Msg_Email_Drafts");
            saved[0] = nav().saveState();
            recreating = stage; recreated = null; resumed = new CountDownLatch(1);
            stage.recreate();
        });
        // Never block the UI thread: Activity recreation/lifecycle callbacks need it.
        check(resumed.await(15, TimeUnit.SECONDS), "replacement Activity resumes within15 seconds");
        stage = recreated; resumed = null;
        waitForIdleSync();
        ui(() -> {
            check(stage != null && stage != recreating, "recreate produces a new Activity instance");
            check(saved[0].equals(nav().saveState()), "Activity recreation preserves exact route and per-menu focus");
            render("recreated nested Email");
            key(KeyEvent.KEYCODE_BACK);
            check("Messaging_Email".equals(nav().selectedEntry().id()), "recreated Back restores Messaging parent focus");
            key(KeyEvent.KEYCODE_BACK);
            check(nav().screen() == NativeNavigation.Screen.MAIN && nav().selectedIndex() == 4, "recreated stack returns to original grid focus");
        });
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        ActivityMonitor blocker = null;
        boolean success = false;
        try {
            stage = (NativeLauncherActivity) startActivitySync(new Intent(getTargetContext(), NativeLauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            // Original resource work runs off the UI thread after a window is published.
            long readyDeadline=android.os.SystemClock.uptimeMillis()+60000;
            while(stage.originalView==null&&android.os.SystemClock.uptimeMillis()<readyDeadline)Thread.sleep(50);
            check(stage.originalView!=null,"original resources load asynchronously with an attached Android window");
            waitForIdleSync();
            // Default ActivityMonitor invokes this for EVERY intent, including selectors and explicit components.
            // Returning a result blocks startActivity/startActivityForResult before Android launches anything.
            blocker = new ActivityMonitor() {
                @Override public ActivityResult onStartActivity(Intent intent) {
                    outgoing.add(new Intent(intent));
                    return new ActivityResult(Activity.RESULT_CANCELED, null);
                }
            };
            addMonitor(blocker);
            ui(this::grid); export("menu");
            ui(() -> stage.home()); export("home");
            ui(this::messaging);
            ui(() -> { main(); open("Messaging"); choose("Msg_WriteNew"); }); export("messaging");
            ui(this::settingsTabs);
            ui(() -> { main(); open("Settings"); }); export("settings");
            ui(() -> {
                main(); Set<String> seen = new HashSet<>(); renderTree(seen);
                check(seen.size() == 38, "all38 original inline menus in current explicit profile render");
            });
            ui(this::shortcutsAndHandoffs); ui(this::appsAndOptions); recreation();
            success = true;
        } catch (Throwable failure) {
            log.append(android.util.Log.getStackTraceString(failure));
        } finally {
            if (blocker != null) removeMonitor(blocker);
            if (stage != null) {
                try { ui(() -> { stage.home(); stage.originalView.stop(); stage.finish(); }); }
                catch (Throwable cleanup) { success = false; log.append("Cleanup failed: ").append(cleanup).append('\n'); }
            }
        }
        result.putString("stream", (success ? "PASS " : "FAIL after ") + checks + " native launcher checks\n" + log
                + "Limits: exact original text raster, complete animation timing, firmware dynamic visibility and physical-handset fidelity remain unproved. Android intents were blocked; receiving apps/actions were not executed.\n");
        result.putInt("checks", checks);
        finish(success ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }
}
