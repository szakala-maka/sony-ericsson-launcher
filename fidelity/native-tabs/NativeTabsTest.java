package dev.k770.nativeui;

import android.graphics.Canvas;
import java.nio.file.Files;
import java.nio.file.Paths;

/** Host navigation regression over production NativeTabs and the actual menu.ml. */
public final class NativeTabsTest {
    private static int checks;
    private static OriginalMenu original;
    private static NativeTabs tabs;

    public static void main(String[] args) throws Exception {
        original = OriginalMenu.parse(Files.readAllBytes(Paths.get(args[0])));
        tabs = new NativeTabs(original, new NativeArtwork(), new NativeChrome());
        NativeNavigation nav = new NativeNavigation(original);
        equal(false, tabs.isTabRoot(nav), "home no tabs");
        equal(false, tabs.isTabPage(nav), "home no page");
        String home = nav.saveState();
        tabs.enter(nav);
        equal(false, tabs.switchTab(nav, 1), "home arrow unhandled");
        equal(false, tabs.backToParent(nav), "home back unhandled");
        equal(home, nav.saveState(), "home untouched");
        settings(nav);
        equal(true, tabs.isTabRoot(nav), "settings container");
        equal(false, tabs.isTabPage(nav), "container not page");
        tabs.enter(nav);
        equal("Settings_General_Id", nav.currentMenu().id(), "opens first original tab");
        equal(true, tabs.isTabPage(nav), "general page");
        String[] pages = {"Settings_General_Id", "Settings_Sounds_Id", "Settings_Display_Id",
                "Settings_CallInfo_Id", "Menu_Connectivity"};
        for (int i = 0; i < pages.length; i++) {
            equal(pages[i], nav.currentMenu().id(), "right tab order");
            roundtrip(nav);
            String before = nav.saveState();
            equal(false, tabs.switchTab(nav, 0), "zero ignored");
            equal(before, nav.saveState(), "zero doesn't pop");
            tabs.enter(nav);
            equal(before, nav.saveState(), "enter idempotent on page");
            equal(true, tabs.switchTab(nav, 1), "tab right handled");
        }
        equal(pages[0], nav.currentMenu().id(), "right wraps five");
        equal(true, tabs.switchTab(nav, -1), "tab left handled");
        equal(pages[4], nav.currentMenu().id(), "left wraps five");
        equal(true, tabs.switchTab(nav, Integer.MIN_VALUE), "large delta handles overflow");
        equal(pages[1], nav.currentMenu().id(), "large delta modulo five");
        tabs.switchTab(nav, -1);
        nav.selectIndex(2);
        String selected = nav.selectedEntry().xml.path;
        tabs.switchTab(nav, 1); nav.selectIndex(1);
        tabs.switchTab(nav, -1);
        equal(selected, nav.selectedEntry().xml.path, "general row focus retained");
        tabs.switchTab(nav, 1);
        equal(1, nav.selectedIndex(), "sounds row focus retained");
        tabs.switchTab(nav, -1);
        // Language is a real nested inline menu; its arrows/back must not be stolen.
        select(nav, "Language_Id"); nav.activate();
        equal(false, tabs.isTabPage(nav), "nested menu not tab page");
        String nested = nav.saveState();
        equal(false, tabs.switchTab(nav, 1), "nested right unhandled");
        equal(false, tabs.backToParent(nav), "nested back unhandled");
        tabs.enter(nav);
        equal(nested, nav.saveState(), "nested route untouched");
        nav.back();
        roundtrip(nav);
        equal(true, tabs.backToParent(nav), "immediate tab back handled");
        equal(NativeNavigation.Screen.MAIN, nav.screen(), "settings back reaches grid");
        equal("Settings", nav.selectedEntry().id(), "grid focus retained");
        nav.activate();
        nav.selectIndex(3); tabs.enter(nav);
        equal(pages[3], nav.currentMenu().id(), "selected root index honored");
        tabs.backToParent(nav);
        select(nav, "Messaging"); nav.activate();
        select(nav, "Messaging_Unified_Settings"); nav.activate();
        equal(true, tabs.isTabRoot(nav), "messaging container");
        tabs.enter(nav);
        String[] messaging = {"Messaging_Settings_General_Id", "Messaging_Settings_CB_Id", "Messaging_Settings_Push_Id"};
        for (String id : messaging) {
            equal(id, nav.currentMenu().id(), "messaging original tab order");
            roundtrip(nav); tabs.switchTab(nav, 1);
        }
        equal(messaging[0], nav.currentMenu().id(), "messaging wraps three");
        tabs.backToParent(nav);
        equal("Menu_Messaging_Id", nav.currentMenu().id(), "message back returns list");
        equal("Messaging_Unified_Settings", nav.selectedEntry().id(), "message parent focus retained");
        settings(nav); nav.selectIndex(0); tabs.enter(nav);
        Canvas canvas = new Canvas();
        String beforeDraw = nav.saveState();
        tabs.draw(canvas, nav);
        equal(beforeDraw, nav.saveState(), "drawing read only");
        equal(true, canvas.calls.contains("MENU_GENERAL_SETTINGS_TAB_ICN@2,30"), "measured selected icon");
        equal(true, canvas.calls.contains("MENU_DISPLAY_TAB_INACTIVE_ICN@98,30"), "measured inactive icon");
        tabs.switchTab(nav, -1); canvas.calls.clear(); tabs.draw(canvas, nav);
        equal(true, canvas.calls.contains("MENU_CONNECTIVITY_TAB_ICN@172,30"), "measured right selected icon");
        nav.home();
        try { tabs.draw(canvas, nav); throw new AssertionError("home draw accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
        System.out.println("PASS NativeTabs: " + checks + " checks; host stubs do not validate Android rasterization");
    }

    private static void settings(NativeNavigation nav) {
        nav.openMain(); select(nav, "Settings"); nav.activate();
    }
    private static void select(NativeNavigation nav, String id) {
        for (int i=0; i<nav.entries().size(); i++) if (id.equals(nav.entries().get(i).id())) {
            nav.selectIndex(i); return;
        }
        throw new AssertionError("Original entry missing: " + id);
    }
    private static void roundtrip(NativeNavigation nav) {
        String state=nav.saveState();
        NativeNavigation restored=new NativeNavigation(original); restored.restoreState(state);
        equal(state,restored.saveState(),"state round trip");
        equal(tabs.isTabPage(nav),tabs.isTabPage(restored),"restored page recognized");
        equal(tabs.isTabRoot(nav),tabs.isTabRoot(restored),"restored root recognized");
    }
    private static void equal(Object expected,Object actual,String message) {
        checks++;
        if (expected==null?actual!=null:!expected.equals(actual))
            throw new AssertionError(message+": expected="+expected+" actual="+actual);
    }
}
