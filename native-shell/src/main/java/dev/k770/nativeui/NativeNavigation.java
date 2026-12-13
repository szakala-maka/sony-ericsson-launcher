package dev.k770.nativeui;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Iterator;
import java.util.TreeMap;

/**
 * Native Android navigation over actual menu.ml declarations. This is an explicit
 * Android profile, not the firmware's unresolved visibility or hook engine.
 * Entries, labels, icons and occurrence paths remain original model objects.
 * No Android APIs, resource aliases, synthetic firmware entries or emulation.
 */
public final class NativeNavigation {
    public enum Screen { HOME, MAIN, LIST, APPS }
    public enum Kind { MENU, HANDOFF, APPS, UNRESOLVED }

    public static final class Action {
        public final Kind kind;
        /** Null only for navigation/Android extension actions without an original entry. */
        public final String entryId;
        public final String entryPath;
        /** Exact original internal link text. Empty means an ID-bound firmware hook. */
        public final String internalHook;
        public final String detail;

        private Action(Kind kind, OriginalMenu.Entry entry, String hook, String detail) {
            this.kind = kind;
            this.entryId = entry == null ? null : entry.id();
            this.entryPath = entry == null ? null : entry.xml.path;
            this.internalHook = hook;
            this.detail = detail;
        }
    }

    /** Auditable profile choices, never assertions about unrecovered predicates. */
    public static final class ProfileDecision {
        public final String menuPath;
        public final String entryPath;
        public final String entryId;
        public final boolean included;
        public final boolean observedDesktopProfile;
        public final String reason;

        private ProfileDecision(OriginalMenu.Menu menu, OriginalMenu.Entry entry,
                                boolean included, boolean observed, String reason) {
            this.menuPath = menu.xml.path;
            this.entryPath = entry.xml.path;
            this.entryId = entry.id();
            this.included = included;
            this.observedDesktopProfile = observed;
            this.reason = reason;
        }
    }

    private static final List<String> DESKTOP_DECLARATIONS = Collections.unmodifiableList(Arrays.asList(
            "PlayNow", "OperatorWebPage", "InternetServices", "Entertainment", "Camera", "Messaging",
            "MediaPlayer", "FileManager", "Phonebook", "MenuItem_SetTemporaryAlarm",
            "DesktopCallListLink_Hook_Id", "Calls", "Organizer", "Settings"));

    // Explicit Android service/app integration requests, not recovered firmware implementations.
    private static final List<String> ANDROID_HANDOFFS = Collections.unmodifiableList(Arrays.asList(
            "InternetServices", "Camera", "MediaPlayer", "FileManager", "Phonebook",
            "MenuItem_SetTemporaryAlarm", "Calls", "Msg_WriteNew", "Msg_Inbox",
            "Msg_Email_WriteNew", "Msg_Email_Inbox", "Menu_CalendarMain",
            "Application_Calculator_Id", "MenuItem_Clock_SetTime", "MenuItem_Clock_SetDate"));

    private static final class Frame {
        final Screen screen;
        final OriginalMenu.Menu menu;
        final OriginalMenu.Entry owner;
        final List<OriginalMenu.Entry> entries;
        int selected;

        Frame(Screen screen, OriginalMenu.Menu menu, OriginalMenu.Entry owner,
              List<OriginalMenu.Entry> entries, int selected) {
            this.screen = screen;
            this.menu = menu;
            this.owner = owner;
            this.entries = entries;
            this.selected = selected;
        }
    }

    private final OriginalMenu.Menu main;
    private final Map<String, List<OriginalMenu.Entry>> visible = new HashMap<String, List<OriginalMenu.Entry>>();
    private final Map<String, Integer> selections = new HashMap<String, Integer>();
    private final Map<String, OriginalMenu.Menu> menusByPath = new HashMap<String, OriginalMenu.Menu>();
    private final List<ProfileDecision> decisions;
    private final Deque<Frame> stack = new ArrayDeque<Frame>();
    private Frame current = empty(Screen.HOME);

    public NativeNavigation(OriginalMenu original) {
        if (original == null) throw new IllegalArgumentException("OriginalMenu required");
        main = original.uniqueMenu("MainMenu");
        List<String> actual = new ArrayList<String>();
        for (OriginalMenu.Entry entry : main.entries()) actual.add(entry.id());
        if (!DESKTOP_DECLARATIONS.equals(actual) || !"DesktopTopMenuGFX2".equals(main.layout())
                || main.highlights().size() != 1 || !"4".equals(main.highlights().get(0).text().trim()))
            throw new IllegalArgumentException("Menu does not match the verified 12-cell Android desktop profile");
        List<ProfileDecision> choices = new ArrayList<ProfileDecision>();
        for (OriginalMenu.Menu menu : original.menus()) {
            menusByPath.put(menu.xml.path, menu);
            List<OriginalMenu.Entry> entries = new ArrayList<OriginalMenu.Entry>();
            boolean desktop = main.xml.path.equals(menu.xml.path);
            for (OriginalMenu.Entry entry : menu.entries()) {
                boolean included;
                String reason;
                if (desktop) {
                    included = !"OperatorWebPage".equals(entry.id())
                            && !"DesktopCallListLink_Hook_Id".equals(entry.id());
                    reason = "Observed 12-cell visual profile; PlayNow selected over OperatorWebPage; "
                            + "Calls is visual fallback identity, original Calls hook instance unresolved";
                } else if ("Calls_ManageCalls_Id".equals(menu.id()) && "UINW_SS_CALL_PRIORITY".equals(entry.id())) {
                    included = false;
                    reason = "Four choices without carrier priority in settings-deep-b steps 517 and 533";
                } else if ("Menu_Calls_TimeAndCost_id".equals(menu.id())
                        && "UICLH_MenuItem_CallInfo_CallCost".equals(entry.id())) {
                    included = false;
                    reason = "Only timers, messages and data counters appear in settings-deep-b steps 265 and 271";
                } else if ("Menu_Email_Id".equals(menu.id())
                        && ("Msg_Email_AutoConfig".equals(entry.id()) || "Msg_Email_Debug".equals(entry.id()))) {
                    included = false;
                    reason = "Seven-row Email profile observed in settings-finish-full-shell-06/email-root-actual";
                } else if ("Menu_Messaging_Id".equals(menu.id()) && "Messaging_Settings".equals(entry.id())
                        && containsId(menu.entries(), "Messaging_Unified_Settings")) {
                    included = false;
                    reason = "Android profile chooses original unified settings tabs over duplicate generic Settings; "
                            + "native runtime predicate unverified";
                } else {
                    included = hasName(entry) || !entry.menus().isEmpty();
                    reason = included
                            ? "Original named/inline-branch declaration in source order; native visibility unverified"
                            : "Unpopulated dynamic hook has no original name or inline menu; no invented label";
                }
                choices.add(new ProfileDecision(menu, entry, included, desktop, reason));
                if (included) entries.add(entry);
            }
            visible.put(menu.xml.path, Collections.unmodifiableList(entries));
        }
        decisions = Collections.unmodifiableList(choices);
    }

    public List<OriginalMenu.Entry> desktopEntries(){return visible.get(main.xml.path);}
    public Screen screen() { return current.screen; }
    public boolean emailMenu() { return current.menu != null && "Menu_Email_Id".equals(current.menu.id()); }
    public boolean languageMenu(){return current.menu!=null&&"Menu_Language_Id".equals(current.menu.id());}
    public boolean setupMenu(){return current.menu!=null&&"Menu_SetupWizard_Id".equals(current.menu.id());}
    public boolean countersMenu(){return current.menu!=null&&"Menu_Calls_TimeAndCost_id".equals(current.menu.id());}
    public boolean securityMenu(){
        return current.menu!=null&&("Menu_Security_Id".equals(current.menu.id())||"Menu_Security_Locks_Id".equals(current.menu.id()));
    }
    public OriginalMenu.Menu currentMenu() { return current.menu; }
    public OriginalMenu.Entry currentOwner() { return current.owner; }
    public List<ProfileDecision> profileDecisions() { return decisions; }
    public List<OriginalMenu.Entry> entries() { return current.entries; }
    public int selectedIndex() { return current.selected; }
    public OriginalMenu.Entry selectedEntry() {
        return current.selected < 0 ? null : current.entries.get(current.selected);
    }

    /** Resolve only visible XML occurrences. A stale shortcut must never select a neighbour. */
    public OriginalMenu.Entry entryAtPath(String path) {
        for(List<OriginalMenu.Entry> entries:visible.values())
            for(OriginalMenu.Entry e:entries)if(e.xml.path.equals(path))return e;
        return null;
    }

    /** Follow the same connected menu tree used by ordinary keys, without invoking any action. */
    public boolean focusEntry(String path) {
        if(entryAtPath(path)==null)return false;
        String old=saveState();
        openMain();
        for(int depth=0;depth<OriginalMenu.MAX_DEPTH;depth++){
            int index=0;
            for(OriginalMenu.Entry e:entries()){
                if(path.equals(e.xml.path)){selectIndex(index);return true;}
                if(path.startsWith(e.xml.path+"/"))break;
                index++;
            }
            if(index==entries().size())break;
            selectIndex(index);
            int branch=0;
            for(OriginalMenu.Menu menu:availableMenus()){
                if(path.startsWith(menu.xml.path+"/"))break;
                branch++;
            }
            if(branch==availableMenus().size())break;
            openChildMenu(branch);
        }
        restoreState(old);
        return false;
    }

    /** Standby drops the route, retaining per-menu focus for a warm return. */
    public void home() {
        remember();
        stack.clear();
        current = empty(Screen.HOME);
    }

    /** Reopens the main grid; first entry uses observed highlight4, warm entries retain focus. */
    public void openMain() {
        remember();
        stack.clear();
        stack.push(empty(Screen.HOME));
        current = frame(main, null, Screen.MAIN);
    }

    /** Explicit Android extension, with no Sony label/icon/entry identity. */
    public void openApps() {
        if (current.screen == Screen.APPS) return;
        remember();
        stack.push(current);
        current = empty(Screen.APPS);
    }

    public void back() {
        remember();
        current = stack.isEmpty() ? empty(Screen.HOME) : stack.pop();
    }

    /** Caller passes +/-1 horizontally or +/-3 vertically on MAIN; LIST uses +/-1. */
    public void move(int delta) {
        if (current.entries.isEmpty()) return;
        int count = current.entries.size();
        long offset = ((long) current.selected + delta) % count;
        current.selected = (int) (offset < 0 ? offset + count : offset);
        remember();
    }

    /** Zero-based visible index, also suitable for the original main keypad matrix. */
    public void selectIndex(int index) {
        if (index < 0 || index >= current.entries.size()) throw new IndexOutOfBoundsException("Visible index " + index);
        current.selected = index;
        remember();
    }

    /** Original textid only; null for inline text or HOME/APPS, never a friendly substitute. */
    public String currentTitleSymbol() {
        if (current.screen == Screen.MAIN) return symbol(selectedEntry().labels(), "name");
        if (current.menu == null) return null;
        for (OriginalMenu.Label label : current.menu.labels())
            if ("title".equals(label.type())) return label.textId();
        return current.owner == null ? null : symbol(current.owner.labels(), "name");
    }

    public Action activate() {
        if (current.screen == Screen.HOME) {
            openMain();
            return new Action(Kind.MENU, null, null, "MainMenu");
        }
        if (current.screen == Screen.APPS)
            return new Action(Kind.APPS, null, null, "Explicit Android application extension; caller owns app list");
        OriginalMenu.Entry entry = selectedEntry();
        if (entry == null) return new Action(Kind.UNRESOLVED, null, null, "No selected original entry");
        List<OriginalMenu.Menu> branches = entry.menus();
        if (branches.size() == 1) return openChildMenu(0);
        if (branches.size() > 1)
            return new Action(Kind.UNRESOLVED, entry, null, "Multiple original inline menus; select an explicit branch");
        List<OriginalMenu.Link> links = entry.links();
        if (links.size() != 1 || !"internal".equals(links.get(0).type()))
            return new Action(Kind.UNRESOLVED, entry, null, "Original link form has no Android integration");
        String hook = links.get(0).declaredTarget();
        // Only the observed ID-bound declaration form may request these Android integrations.
        if (hook.isEmpty() && ANDROID_HANDOFFS.contains(entry.id()))
            return new Action(Kind.HANDOFF, entry, hook, "Explicit Android handoff request; original internal implementation unresolved");
        return new Action(Kind.UNRESOLVED, entry, hook, "Original firmware internal hook has no implemented native action");
    }

    /** All direct child menus, preserving source order and duplicate IDs by occurrence path. */
    public List<OriginalMenu.Menu> availableMenus() {
        OriginalMenu.Entry entry = selectedEntry();
        return entry == null ? Collections.<OriginalMenu.Menu>emptyList() : entry.menus();
    }

    public Action openChildMenu(int branchIndex) {
        OriginalMenu.Entry entry = selectedEntry();
        List<OriginalMenu.Menu> branches = availableMenus();
        if (branchIndex < 0 || branchIndex >= branches.size())
            throw new IndexOutOfBoundsException("Original child menu index " + branchIndex);
        OriginalMenu.Menu menu = branches.get(branchIndex);
        remember();
        stack.push(current);
        current = frame(menu, entry, Screen.LIST);
        return new Action(Kind.MENU, entry, null, menu.id());
    }

    /** Versioned Activity-recreation state, using occurrence paths, never ambiguous IDs. */
    public String saveState() {
        remember();
        StringBuilder result = new StringBuilder("NativeNavigation:1");
        for (Iterator<Frame> it = stack.descendingIterator(); it.hasNext();) appendFrame(result, it.next());
        appendFrame(result, current);
        for (Map.Entry<String, Integer> saved : new TreeMap<String, Integer>(selections).entrySet())
            result.append("\nS\t").append(saved.getKey()).append('\t').append(saved.getValue());
        return result.toString();
    }

    /** Invalid or disconnected routes throw without changing current navigation. */
    public void restoreState(String state) {
        if (state == null || state.length() > 65536) throw new IllegalArgumentException("Invalid navigation state size");
        String[] lines = state.split("\n", -1);
        if (lines.length < 2 || !"NativeNavigation:1".equals(lines[0]))
            throw new IllegalArgumentException("Unsupported navigation state");
        List<Frame> frames = new ArrayList<Frame>();
        Map<String, Integer> restored = new HashMap<String, Integer>();
        boolean savedSelections = false;
        for (int line = 1; line < lines.length; line++) {
            String[] fields = lines[line].split("\t", -1);
            if (fields.length == 3 && "S".equals(fields[0])) {
                savedSelections = true;
                int selected = stateIndex(fields[2]);
                validateIndex(fields[1], selected);
                if (restored.put(fields[1], selected) != null)
                    throw new IllegalArgumentException("Duplicate saved selection");
            } else if (fields.length == 5 && "F".equals(fields[0]) && !savedSelections) {
                if (frames.size() >= OriginalMenu.MAX_DEPTH) throw new IllegalArgumentException("Route too deep");
                Screen screen;
                try { screen = Screen.valueOf(fields[1]); }
                catch (RuntimeException ex) { throw new IllegalArgumentException("Unknown screen", ex); }
                int selected = stateIndex(fields[4]);
                Frame previous = frames.isEmpty() ? null : frames.get(frames.size() - 1);
                Frame frame;
                if (screen == Screen.HOME || screen == Screen.APPS) {
                    if (!fields[2].isEmpty() || !fields[3].isEmpty() || selected != -1
                            || (screen == Screen.HOME && previous != null)
                            || (screen == Screen.APPS && (previous == null || previous.screen == Screen.APPS)))
                        throw new IllegalArgumentException("Invalid HOME/APPS route");
                    frame = empty(screen);
                } else {
                    validateIndex(fields[2], selected);
                    OriginalMenu.Menu menu = menusByPath.get(fields[2]);
                    OriginalMenu.Entry owner = null;
                    if (screen == Screen.MAIN) {
                        if (previous == null || previous.screen != Screen.HOME || frames.size() != 1
                                || !main.xml.path.equals(fields[2]) || !fields[3].isEmpty())
                            throw new IllegalArgumentException("Invalid main route");
                    } else {
                        if (previous == null || previous.selected < 0 || previous.menu == null)
                            throw new IllegalArgumentException("Missing parent menu");
                        owner = previous.entries.get(previous.selected);
                        boolean directChild = false;
                        for (OriginalMenu.Menu child : owner.menus())
                            if (fields[2].equals(child.xml.path)) directChild = true;
                        if (!owner.xml.path.equals(fields[3]) || !directChild)
                            throw new IllegalArgumentException("Disconnected original menu route");
                    }
                    frame = new Frame(screen, menu, owner, visible.get(fields[2]), selected);
                }
                frames.add(frame);
            } else throw new IllegalArgumentException("Invalid navigation state record");
        }
        if (frames.isEmpty() || frames.get(0).screen != Screen.HOME)
            throw new IllegalArgumentException("Missing standby root");
        // Check all saved frame selections before committing the replacement state.
        for (Frame frame : frames) if (frame.menu != null) {
            Integer saved = restored.get(frame.menu.xml.path);
            if (saved != null && saved != frame.selected)
                throw new IllegalArgumentException("Conflicting saved selection");
            restored.put(frame.menu.xml.path, frame.selected);
        }
        selections.clear();
        selections.putAll(restored);
        stack.clear();
        for (int i = 0; i < frames.size() - 1; i++) stack.push(frames.get(i));
        current = frames.get(frames.size() - 1);
    }

    private void validateIndex(String path, int selected) {
        List<OriginalMenu.Entry> entries = visible.get(path);
        if (entries == null || (entries.isEmpty() ? selected != -1 : selected < 0 || selected >= entries.size()))
            throw new IllegalArgumentException("Unknown menu path or invalid saved selection");
    }

    private static int stateIndex(String value) {
        try { return Integer.parseInt(value); }
        catch (NumberFormatException ex) { throw new IllegalArgumentException("Invalid saved index", ex); }
    }

    private static void appendFrame(StringBuilder result, Frame frame) {
        result.append("\nF\t").append(frame.screen).append('\t')
                .append(frame.menu == null ? "" : frame.menu.xml.path).append('\t')
                .append(frame.owner == null ? "" : frame.owner.xml.path).append('\t').append(frame.selected);
    }

    private Frame frame(OriginalMenu.Menu menu, OriginalMenu.Entry owner, Screen screen) {
        List<OriginalMenu.Entry> entries = visible.get(menu.xml.path);
        Integer previous = selections.get(menu.xml.path);
        int selected = entries.isEmpty() ? -1 : previous == null ? (screen == Screen.MAIN ? 4 : 0) : previous;
        return new Frame(screen, menu, owner, entries, selected);
    }

    private void remember() {
        if (current.menu != null) selections.put(current.menu.xml.path, current.selected);
    }

    private static Frame empty(Screen screen) {
        return new Frame(screen, null, null, Collections.<OriginalMenu.Entry>emptyList(), -1);
    }

    private static String symbol(List<OriginalMenu.Label> labels, String type) {
        for (OriginalMenu.Label label : labels) if (type.equals(label.type())) return label.textId();
        return null;
    }

    private static boolean hasName(OriginalMenu.Entry entry) {
        for (OriginalMenu.Label label : entry.labels())
            if ("name".equals(label.type()) && (label.textId() != null || !label.inlineTexts().isEmpty())) return true;
        return false;
    }

    private static boolean containsId(List<OriginalMenu.Entry> entries, String id) {
        for (OriginalMenu.Entry entry : entries) if (id.equals(entry.id())) return true;
        return false;
    }
}
