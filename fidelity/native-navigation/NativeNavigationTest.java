package dev.k770.nativeui;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Host tests against the actual recovered document and independent desktop contract. */
public final class NativeNavigationTest {
    private static int checks;
    private static int visited;
    private static OriginalMenu original;

    public static void main(String[] args) throws Exception {
        byte[] source = Files.readAllBytes(Paths.get(args[0]));
        original = OriginalMenu.parse(source);
        equal(true, Arrays.equals(source, Files.readAllBytes(Paths.get(args[2]))), "asset matches recovered menu");
        NativeNavigation nav = new NativeNavigation(original);
        equal(NativeNavigation.Screen.HOME, nav.screen(), "standby");
        equal(-1, nav.selectedIndex(), "standby has no fake entry");
        equal(null, nav.selectedEntry(), "standby selection");
        equal(null, nav.currentTitleSymbol(), "standby title");
        equal(0, nav.entries().size(), "standby no original menu");
        roundtrip(nav);
        equal(NativeNavigation.Kind.MENU, nav.activate().kind, "standby activation opens main");
        equal(4, nav.selectedIndex(), "observed highlight4");
        equal("Messaging", nav.selectedEntry().id(), "initial Messaging");
        List<String> rows = Files.readAllLines(Paths.get(args[1]), StandardCharsets.UTF_8);
        equal(12, rows.size(), "independent contract cells");
        equal(12, nav.entries().size(), "12 cells not14 declarations");
        for (String row : rows) {
            String[] fields = row.split("\t");
            int index = Integer.parseInt(fields[0]);
            nav.selectIndex(index);
            equal(fields[1], nav.selectedEntry().id(), "contract identity");
            equal(fields[2], nav.currentTitleSymbol(), "contract original name resource");
            equal(fields[3], icon(nav.selectedEntry(), "unselected"), "contract normal icon");
            equal(fields[4], icon(nav.selectedEntry(), "selected"), "contract selected icon");
            int[] deltas = {-3, 3, -1, 1};
            for (int i = 0; i < deltas.length; i++) {
                nav.selectIndex(index);
                nav.move(deltas[i]);
                equal(Integer.parseInt(fields[5 + i]), nav.selectedIndex(), "contract arrows/wrap");
            }
        }
        nav.selectIndex(4);
        nav.move(3); equal("Phonebook", nav.selectedEntry().id(), "observed down Contacts");
        nav.move(3); equal("Organizer", nav.selectedEntry().id(), "observed down Organizer");
        nav.move(1); equal("Settings", nav.selectedEntry().id(), "observed right Settings");
        nav.activate();
        equal("SettingsTabMenuId", nav.currentMenu().id(), "original settings tabs");
        equal(Arrays.asList("SettingsTabGeneral_Id", "SettingsTabSounds_Id", "SettingsTabDisplay_Id",
                "SettingsCallInfo_Id", "Connectivity"), ids(nav), "all five original settings tab branches");
        nav.selectIndex(2); nav.activate();
        equal("Settings_Display_Id", nav.currentMenu().id(), "selected tab child menu");
        equal("MENU_DISPLAY_TXT", nav.currentTitleSymbol(), "tab title from original resource");
        roundtrip(nav);
        nav.back(); equal(2, nav.selectedIndex(), "tab parent focus retained");
        nav.back(); equal(11, nav.selectedIndex(), "grid Settings focus retained");
        nav.back(); equal(NativeNavigation.Screen.HOME, nav.screen(), "back to standby");
        nav.openMain(); equal(11, nav.selectedIndex(), "warm main focus retained");
        nav.selectIndex(4); nav.activate();
        equal(true, ids(nav).contains("Messaging_Unified_Settings"), "explicit unified Android profile");
        equal(false, ids(nav).contains("Messaging_Settings"), "no duplicate Settings alternatives");
        equal(false, ids(nav).contains("Messages_OperatorLink1_Hook_Id"), "no fabricated dynamic label");
        nav.selectIndex(0);
        NativeNavigation.Action compose = nav.activate();
        equal(NativeNavigation.Kind.HANDOFF, compose.kind, "compose Android request");
        equal("Msg_WriteNew", compose.entryId, "handoff original ID");
        equal("", compose.internalHook, "ID-bound original internal hook stays empty");
        equal("Menu_Messaging_Id", nav.currentMenu().id(), "handoff leaves route intact");
        nav.home(); nav.openMain(); nav.selectIndex(10); nav.activate(); nav.selectIndex(0);
        equal("Applications", nav.selectedEntry().id(), "original Applications name intact");
        equal(NativeNavigation.Kind.UNRESOLVED, nav.activate().kind, "original Java Applications is not Android APPS");
        String beforeApps = nav.saveState();
        nav.openApps(); nav.openApps();
        equal(NativeNavigation.Screen.APPS, nav.screen(), "explicit Android APPS");
        equal(null, nav.currentTitleSymbol(), "APPS no Sony relabel");
        equal(null, nav.activate().entryId, "APPS no original entry identity");
        equal(NativeNavigation.Kind.APPS, nav.activate().kind, "APPS explicit action kind");
        roundtrip(nav);
        nav.back(); equal(beforeApps, nav.saveState(), "apps back restores original route exactly");
        nav.home(); nav.openMain();
        walk(nav, new HashSet<String>());
        equal(38, visited, "reachable inline menus (two hidden/root branches and generic alternative excluded)");
        profile(nav);
        duplicateIds();
        invalidStates(nav);
        variants(source);
        System.out.println("PASS NativeNavigationTest: " + checks + " checks; " + visited
                + " original inline menus; all desktop cells/arrows, route recreation and profile qualification");
    }

    private static void walk(NativeNavigation nav, Set<String> seen) throws Exception {
        String path = nav.currentMenu().xml.path;
        equal(true, seen.add(path), "unique original occurrence reached");
        visited++;
        List<OriginalMenu.Entry> source = nav.currentMenu().entries();
        int sourceIndex = -1;
        for (int i = 0; i < nav.entries().size(); i++) {
            nav.selectIndex(i);
            OriginalMenu.Entry entry = nav.selectedEntry();
            int occurrence = -1;
            for (int j = 0; j < source.size(); j++) if (source.get(j).xml == entry.xml) occurrence = j;
            equal(true, occurrence > sourceIndex, "direct original branch order, no global flattening");
            sourceIndex = occurrence;
            roundtrip(nav);
            String snapshot = nav.saveState();
            if (entry.menus().isEmpty()) {
                NativeNavigation.Action action = nav.activate();
                equal(entry.id(), action.entryId, "original action ID");
                equal(entry.xml.path, action.entryPath, "original action occurrence");
                equal(true, action.kind == NativeNavigation.Kind.HANDOFF || action.kind == NativeNavigation.Kind.UNRESOLVED,
                        "leaf never invents inline menu/apps");
                equal(snapshot, nav.saveState(), "leaf activation preserves route");
            } else {
                equal(1, entry.menus().size(), "actual document single direct child");
                equal(NativeNavigation.Kind.MENU, nav.activate().kind, "inline activation");
                equal(entry.menus().get(0).xml.path, nav.currentMenu().xml.path, "exact direct child occurrence");
                walk(nav, seen);
                nav.back();
                equal(path, nav.currentMenu().xml.path, "back exact parent occurrence");
                equal(i, nav.selectedIndex(), "back exact parent selection");
            }
        }
        // Verify child selection memory when revisiting an already visited menu.
        if (!nav.entries().isEmpty()) {
            int previous = nav.selectedIndex();
            nav.move(1); nav.move(-1);
            equal(previous, nav.selectedIndex(), "list movement roundtrip");
        }
    }

    private static void profile(NativeNavigation nav) {
        equal(309, nav.profileDecisions().size(), "every declaration has qualified decision");
        int desktop = 0, hidden = 0;
        for (NativeNavigation.ProfileDecision decision : nav.profileDecisions()) {
            equal(true, decision.reason.length() > 0, "decision evidence/qualification");
            if (decision.observedDesktopProfile) desktop++;
            if (!decision.included) hidden++;
        }
        equal(14, desktop, "only desktop observation is promoted");
        equal(true, hidden > 2, "unpopulated hooks excluded without synthetic text");
        try { nav.entries().clear(); throw new AssertionError("mutable view"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }

    private static void roundtrip(NativeNavigation nav) {
        String saved = nav.saveState();
        NativeNavigation copy = new NativeNavigation(original);
        copy.restoreState(saved);
        equal(saved, copy.saveState(), "Activity state byte roundtrip");
        equal(nav.screen(), copy.screen(), "restored screen");
        equal(nav.selectedIndex(), copy.selectedIndex(), "restored selection");
        equal(ids(nav), ids(copy), "restored original entries");
        equal(nav.currentTitleSymbol(), copy.currentTitleSymbol(), "restored title resource");
        // Compare every Back transition from the restored stack against a separate saved copy.
        NativeNavigation expected = new NativeNavigation(original);
        expected.restoreState(saved);
        for (int depth = 0; expected.screen() != NativeNavigation.Screen.HOME && depth < 128; depth++) {
            expected.back(); copy.back();
            equal(expected.saveState(), copy.saveState(), "recreated back-stack roundtrip");
        }
    }

    private static void invalidStates(NativeNavigation nav) {
        nav.home(); nav.openMain(); nav.selectIndex(11); nav.activate();
        String valid = nav.saveState();
        String[] invalid = {null, "", "NativeNavigation:2", valid + "\n", valid.replace("\t11\n", "\t9999\n"),
                valid.replace("/mml", "/unknown"), valid.replace("\tLIST\t", "\tAPPS\t"),
                "NativeNavigation:1\nF\tHOME\t\t\t-1\nF\tHOME\t\t\t-1",
                valid + "\nS\tunknown-path\t0", valid + "\nS\t" + nav.currentMenu().xml.path + "\t99999"};
        for (String bad : invalid) {
            try { nav.restoreState(bad); throw new AssertionError("accepted bad state: " + bad); }
            catch (IllegalArgumentException expected) { checks++; }
            equal(valid, nav.saveState(), "failed restoration is atomic");
        }
        for (int index : new int[]{-1, 5, Integer.MAX_VALUE}) {
            try { nav.selectIndex(index); throw new AssertionError("accepted invalid index"); }
            catch (IndexOutOfBoundsException expected) { checks++; }
        }
        nav.home(); nav.openMain(); nav.selectIndex(4); nav.move(Integer.MIN_VALUE);
        equal(8, nav.selectedIndex(), "integer-safe wrap");
    }

    private static void duplicateIds() {
        NativeNavigation nav = new NativeNavigation(original);
        nav.openMain(); nav.selectIndex(11); nav.activate();
        choose(nav, "Connectivity"); nav.activate();
        choose(nav, "DataCom_Settings"); nav.activate();
        equal("Menu_DataComSettings", nav.currentMenu().id(), "first duplicate menu ID");
        String firstPath = nav.currentMenu().xml.path;
        nav.selectIndex(3); nav.back();
        choose(nav, "Settings_Wap_Options"); nav.activate();
        equal("Menu_DataComSettings", nav.currentMenu().id(), "second duplicate menu ID");
        equal(false, firstPath.equals(nav.currentMenu().xml.path), "duplicate menus retain separate occurrences");
        nav.selectIndex(1);
        String saved = nav.saveState();
        NativeNavigation recreated = new NativeNavigation(original);
        recreated.restoreState(saved);
        equal(nav.currentMenu().xml.path, recreated.currentMenu().xml.path, "recreation keeps second duplicate occurrence");
        equal(1, recreated.selectedIndex(), "recreated second duplicate focus");
        recreated.back(); choose(recreated, "DataCom_Settings"); recreated.activate();
        equal(firstPath, recreated.currentMenu().xml.path, "revisit exact first duplicate occurrence");
        equal(3, recreated.selectedIndex(), "first duplicate warm focus survives recreation");
        recreated.back(); choose(recreated, "Settings_Wap_Options"); recreated.activate();
        equal(1, recreated.selectedIndex(), "second duplicate focus independent");
        recreated.home(); roundtrip(recreated);
        NativeNavigation homeCopy = new NativeNavigation(original);
        homeCopy.restoreState(recreated.saveState()); homeCopy.openMain();
        equal(11, homeCopy.selectedIndex(), "recreated standby retains main warm focus");
    }

    private static void choose(NativeNavigation nav, String entryId) {
        for (int i = 0; i < nav.entries().size(); i++)
            if (entryId.equals(nav.entries().get(i).id())) { nav.selectIndex(i); return; }
        throw new AssertionError("Expected direct original entry " + entryId);
    }

    private static void variants(byte[] source) throws Exception {
        String xml = new String(source, StandardCharsets.UTF_8);
        String branched = xml.replace("<menu id=\"Menu_Entertainment_Id\">",
                "<menu id=\"Alternate\"><label type=\"title\"><text>Original inline title</text></label>"
                + "<element id=\"ForeignHook\"><label type=\"name\"><text>Original inline name</text></label>"
                + "<link type=\"internal\">unimplemented-exact-hook</link></element></menu>"
                + "<menu id=\"Menu_Entertainment_Id\">");
        NativeNavigation nav = new NativeNavigation(OriginalMenu.parse(branched.getBytes(StandardCharsets.UTF_8)));
        nav.openMain(); nav.selectIndex(2);
        equal(2, nav.availableMenus().size(), "multiple original child menus exposed");
        equal(NativeNavigation.Kind.UNRESOLVED, nav.activate().kind, "no guessed branch precedence");
        equal(NativeNavigation.Screen.MAIN, nav.screen(), "unresolved branch leaves route");
        nav.openChildMenu(0);
        equal("Alternate", nav.currentMenu().id(), "explicit first branch source order");
        equal(null, nav.currentTitleSymbol(), "inline original title has no invented textid");
        NativeNavigation.Action hook = nav.activate();
        equal(NativeNavigation.Kind.UNRESOLVED, hook.kind, "unknown original hook not executed");
        equal("unimplemented-exact-hook", hook.internalHook, "internal hook bytes preserved");
        nav.back(); nav.openChildMenu(1);
        equal("Menu_Entertainment_Id", nav.currentMenu().id(), "explicit second branch source order");
        NativeNavigation branchCopy = new NativeNavigation(OriginalMenu.parse(branched.getBytes(StandardCharsets.UTF_8)));
        branchCopy.restoreState(nav.saveState());
        equal(nav.saveState(), branchCopy.saveState(), "multiple-branch occurrence route recreation");
        try {
            new NativeNavigation(OriginalMenu.parse(xml.replace("id=\"PlayNow\"", "id=\"UnknownProfile\"")
                    .getBytes(StandardCharsets.UTF_8)));
            throw new AssertionError("unverified desktop silently accepted");
        } catch (IllegalArgumentException expected) { checks++; }
    }

    private static String icon(OriginalMenu.Entry entry, String position) {
        for (OriginalMenu.Icon icon : entry.icons()) if (position.equals(icon.position())) return icon.identifier();
        return null;
    }

    private static List<String> ids(NativeNavigation nav) {
        List<String> result = new ArrayList<String>();
        for (OriginalMenu.Entry entry : nav.entries()) result.add(entry.id());
        return result;
    }

    private static void equal(Object expected, Object actual, String label) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
    }
}
