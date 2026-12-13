package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Rect;
import dev.k770.nativeui.OriginalSymbolPalette;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.phone.GroupStore.Group;
import dev.k770.nativeui.phone.PhoneData.Contact;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import static dev.k770.nativeui.SonyApp.*;

/** Contacts > Options > Groups. The parent owns permission checks and provider reads. */
final class ContactGroups {
    private enum Page { LIST, MORE, NAME, TEXT_MORE, SYMBOLS, MEMBERS, PICK, REMOVE, DELETE, ERROR }

    // Original Contacts and common action LNG slots.
    private static final int ADD = 2158, ADD_SYMBOL = 2159, CANCEL = 2166, CONTINUE = 2169, DELETE = 2193;
    private static final int DONE = 2194, EDIT = 2196, INFO = 2209, INSERT = 2211, MARK_SEVERAL = 2220;
    private static final int MARK = 2222, MORE = 2232, NO = 2238, OK = 2243, SAVE = 2264, SELECT_LABEL = 2270;
    private static final int SEND_MESSAGE = 2271, UNMARK = 2283, YES = 2291, REMOVE_QUESTION = 2395;
    private static final int DELETE_GROUP = 2396, DELETE_QUESTION = 2397, GROUP_NAME = 2482;
    private static final int RENAME_GROUP = 2483, GROUPS = 2485, CONTACTS = 2514, NEW = 2547, NEW_GROUP = 2548;
    private static final int NO_MATCHES = 2558, NO_NAME = 2559, NOT_FOUND = 3017, UNAVAILABLE = 3018;
    private static final int DUPLICATE_NAME = 5852, NAME_REQUIRED = 8498;

    private final SonyUi ui;
    private final Consumer<Contact> openContact;
    private final Runnable exit;
    private final GroupStore store;
    private final SonyEditor editor = new SonyEditor();
    private final List<Group> groups = new ArrayList<>();
    private final Map<Long, Contact> byId = new HashMap<>();
    private final Map<String, Contact> byKey = new HashMap<>();
    private final List<Contact> choices = new ArrayList<>();
    private final Set<String> marked = new LinkedHashSet<>();
    private boolean marking;
    private Page page;
    private Group group;
    // Row zero is New group (an unsaved draft), member zero is New.
    private int row, member, menu, pick, symbol, notice;

    ContactGroups(SonyUi ui, Consumer<Contact> openContact, Runnable exit) {
        this.ui = ui;
        this.openContact = openContact;
        this.exit = exit;
        store = new GroupStore(ui.activity);
        editor.sentenceCase = true;
        editor.maximum = 64;
    }

    void open(List<Contact> contacts) {
        close();
        try {
            groups.addAll(store.read());
            page = Page.LIST;
            refresh(contacts);
        } catch (IOException damaged) {
            page = Page.ERROR; // Never replace an unreadable store with an empty list.
        }
    }

    void close() {
        page = null;
        groups.clear();
        group = null;
        row = member = notice = 0;
        editor.set("");
        byKey.clear();
        byId.clear();
        choices.clear();
        marked.clear();
        marking = false;
    }

    void refresh(List<Contact> contacts) {
        if (page == null || page == Page.ERROR) return;
        String prior = page == Page.PICK && !choices.isEmpty() ? choices.get(pick).lookup : null;
        byId.clear();
        byKey.clear();
        choices.clear();
        pick = 0;
        for (Contact contact : contacts) {
            String key = contact.lookup;
            if (contact.id <= 0 || key == null || key.isEmpty()) continue;
            byId.put(contact.id, contact);
            // Do not guess which contact an ambiguous key belongs to.
            byKey.put(key, byKey.containsKey(key) ? null : contact);
        }
        for (Contact contact : contacts) {
            if (byKey.get(contact.lookup) == contact) choices.add(contact);
        }
        marked.removeIf(key -> byKey.get(key) == null);
        if (prior != null) {
            Contact current = byKey.get(prior);
            if (current == null) leavePicker();
            else pick = choices.indexOf(current);
        }
        ui.invalidate();
    }

    private Contact resolve(String key) {
        Contact sameId = byId.get(group.members.get(key));
        return sameId != null && key.equals(sameId.lookup) ? sameId : byKey.get(key);
    }

    boolean writingKeys() { return page == Page.NAME && notice == 0; }

    private void list(int selection) {
        page = Page.LIST;
        row = selection;
        group = null;
        editor.set("");
    }

    private void name() {
        editor.set(row == 0 ? "" : groups.get(row - 1).name);
        editor.resetCase();
        page = Page.NAME;
    }

    private void saveName() throws IOException {
        String value = editor.text.trim();
        if (value.isEmpty()) { notice = NAME_REQUIRED; return; }
        for (int i = 0; i < groups.size(); i++) {
            if (i + 1 != row && groups.get(i).name.equalsIgnoreCase(value)) {
                notice = DUPLICATE_NAME;
                return;
            }
        }
        if (row == 0) {
            if (group == null) group = new Group(value);
            else group.name = value;
            member = 0;
            page = Page.MEMBERS;
        } else {
            groups.get(row - 1).name = value;
            store.write(groups);
            list(0);
        }
    }

    private void leavePicker() {
        marked.clear();
        marking = false;
        page = Page.MEMBERS;
    }

    private void addMembers() throws IOException {
        for (String key : marked) {
            Contact contact = byKey.get(key);
            if (contact != null) group.members.put(key, contact.id);
        }
        if (row != 0) store.write(groups);
        leavePicker();
    }

    private String selectedKey() {
        return new ArrayList<>(group.members.keySet()).get(member - 1);
    }

    boolean key(int key, int unicode, int repeat) {
        if (page == null) return false;
        if (repeat > 0 && key != UP && key != DOWN &&
                (!writingKeys() || key == BACK || key == LSK || key == RSK || key == SELECT || unicode == '*'))
            return true;
        try {
            handle(key, unicode, repeat);
        } catch (IOException failed) {
            close();
            page = Page.ERROR;
        }
        ui.invalidate();
        return true;
    }

    private void handle(int key, int unicode, int repeat) throws IOException {
        boolean accept = key == SELECT || key == LSK;
        boolean cancel = key == BACK || key == RSK;
        int dy = key == UP ? -1 : key == DOWN ? 1 : 0;
        if (notice != 0) {
            if (accept || cancel) notice = 0;
            return;
        }
        switch (page) {
            case ERROR:
                if (cancel || accept) { close(); exit.run(); }
                break;
            case LIST:
                if (key == BACK) { close(); exit.run(); }
                else if (dy != 0) row = cycle(row, dy, groups.size() + 1);
                else if (key == RSK && row > 0) { menu = 0; page = Page.MORE; }
                else if (key == CLEAR && row > 0) page = Page.DELETE;
                else if (accept) {
                    if (row == 0) name();
                    else { group = groups.get(row - 1); member = 0; page = Page.MEMBERS; }
                } else if (unicode >= 32)
                    row = PhoneLogic.jump(row, groups.size(), unicode, i -> groups.get(i).name);
                break;
            case MORE:
                if (cancel) list(row);
                else if (dy != 0) menu = cycle(menu, dy, 3);
                else if (accept && menu == 0) notice = UNAVAILABLE; // No group messaging.
                else if (accept && menu == 1) name();
                else if (accept) page = Page.DELETE;
                break;
            case NAME:
                if (key == BACK) list(row);
                else if (key == RSK) {
                    editor.commit(); menu = 0; page = Page.TEXT_MORE;
                } else if (accept) saveName();
                else if (unicode == '*') editor.cycleCase();
                else if (unicode != 0x2028 && unicode != 0x2029) editor.key(key, unicode, repeat);
                break;
            case TEXT_MORE:
                if (cancel) page = Page.NAME;
                else if (dy != 0) menu = 1 - menu;
                else if (accept && menu == 0) { symbol = 0; page = Page.SYMBOLS; }
                else if (accept) list(row);
                break;
            case SYMBOLS:
                if (cancel) page = Page.NAME;
                else if (accept) {
                    String text = OriginalSymbolPalette.plainText(symbol);
                    if (text == null || "\n".equals(text) || "\u2029".equals(text) || !editor.insertText(text))
                        notice = UNAVAILABLE;
                    else page = Page.NAME;
                } else {
                    int dx = key == LEFT ? -1 : key == RIGHT ? 1 : 0;
                    int columns = OriginalSymbolPalette.COLUMNS;
                    symbol = cycle(symbol / columns, dy, OriginalSymbolPalette.ROWS) * columns
                            + cycle(symbol % columns, dx, columns);
                }
                break;
            case MEMBERS:
                if (key == BACK) {
                    if (row == 0) page = Page.NAME;
                    else list(row);
                } else if (key == RSK) {
                    if (row == 0) { groups.add(group); store.write(groups); }
                    list(row);
                } else if (dy != 0) member = cycle(member, dy, group.members.size() + 1);
                else if (accept && member == 0) { pick = 0; page = Page.PICK; }
                else if (member > 0 && (key == LSK || key == CLEAR)) page = Page.REMOVE;
                else if (member > 0 && key == SELECT) {
                    Contact contact = resolve(selectedKey());
                    if (contact == null) notice = NOT_FOUND;
                    else openContact.accept(contact);
                }
                break;
            case PICK:
                if (key == BACK || (key == RSK && choices.isEmpty())) leavePicker();
                else if (choices.isEmpty()) break;
                else if (dy != 0) pick = cycle(pick, dy, choices.size());
                else if (key == RSK) {
                    if (marking) addMembers();
                    else marking = true;
                } else if (accept) {
                    String lookup = choices.get(pick).lookup;
                    if (!marked.add(lookup)) marked.remove(lookup);
                    if (!marking) addMembers();
                } else if (unicode >= 32)
                    pick = PhoneLogic.jump(pick + 1, choices.size(), unicode, i -> choices.get(i).name) - 1;
                break;
            case REMOVE:
                if (cancel) page = Page.MEMBERS;
                else if (accept) {
                    group.members.remove(selectedKey());
                    if (row != 0) store.write(groups);
                    member = 0;
                    page = Page.MEMBERS;
                }
                break;
            case DELETE:
                if (cancel) list(row);
                else if (accept) {
                    groups.remove(row - 1);
                    store.write(groups);
                    list(0);
                }
                break;
        }
    }

    private static int cycle(int index, int delta, int size) {
        return (index + delta + size) % size;
    }

    private String t(int slot) throws IOException {
        return ui.artwork.language.slot(slot);
    }

    private String display(Contact contact) throws IOException {
        if (contact == null) return t(NOT_FOUND);
        return contact.name.isEmpty() ? t(NO_NAME) : contact.name;
    }

    void draw(Canvas c) throws IOException {
        if (page == null) return;
        if (page == Page.ERROR || notice != 0) {
            ui.message(c, t(GROUPS), t(notice != 0 ? notice : UNAVAILABLE), 0, t(OK), "");
            return;
        }
        switch (page) {
            case NAME:
            case TEXT_MORE:
            case SYMBOLS:
                // pim-followup-01 steps 1016 and 1040, original note-and-pencil context.
                ui.smallEditor(c, t(row == 0 ? NEW_GROUP : RENAME_GROUP), t(GROUP_NAME), editor,
                        t(row == 0 ? CONTINUE : SAVE), t(MORE), 60206);
                if (page == Page.TEXT_MORE) {
                    ui.dimMessages(c);
                    ui.messageMore(c, Arrays.asList(t(ADD_SYMBOL), t(CANCEL)), menu, t(SELECT_LABEL), "");
                } else if (page == Page.SYMBOLS) ui.symbolPalette(c, symbol, t(INSERT), "");
                break;
            case PICK:
                drawPicker(c);
                break;
            case MEMBERS:
            case REMOVE:
                String[] names = new String[group.members.size() + 1];
                int[] icons = new int[names.length];
                names[0] = t(NEW);
                int i = 0;
                for (String key : group.members.keySet()) {
                    Contact contact = resolve(key);
                    names[++i] = display(contact);
                    if (contact != null && !contact.numbers.isEmpty())
                        icons[i] = contact.numbers.get(0).icon();
                }
                ui.securityRows(c, group.name, names, icons, member, t(member == 0 ? ADD : DELETE), t(DONE));
                if (page == Page.REMOVE) confirm(c, names[member], t(REMOVE_QUESTION));
                break;
            case LIST:
            case DELETE:
            case MORE:
                String[] labels = new String[groups.size() + 1];
                labels[0] = t(NEW_GROUP);
                for (int j = 0; j < groups.size(); j++) labels[j + 1] = groups.get(j).name;
                ui.securityRows(c, t(GROUPS), labels, null, row, t(row == 0 ? ADD : EDIT), row == 0 ? "" : t(MORE));
                if (page == Page.MORE) {
                    ui.dimMessages(c);
                    ui.messageMore(c, Arrays.asList(t(SEND_MESSAGE), t(RENAME_GROUP), t(DELETE_GROUP)), menu,
                            t(menu == 0 ? INFO : SELECT_LABEL), "", 1, 1);
                } else if (page == Page.DELETE) confirm(c, labels[row], t(DELETE_QUESTION));
                break;
        }
    }

    private void confirm(Canvas c, String subject, String question) throws IOException {
        // Steps 1032 and 1050. Keep the question legible even for a long name.
        ui.dimMessages(c);
        c.drawBitmap(ui.artwork.themeImage("Popup_image"), 13, 41, null);
        c.drawBitmap(ui.artwork.icon(60939), 22, 66, null);
        int color = ui.artwork.color("Popup_text");
        int clip = c.save();
        c.clipRect(19, 162, 221, 280);
        ui.centered(c, subject, 187, 25, color);
        List<String> lines = ui.wrap(question, 25, 194);
        int size = 25;
        if (lines.size() > 2) {
            size = 18;
            lines = ui.wrap(question, size, 194);
        }
        int y = 257 - (lines.size() - 1) * (size + 4);
        for (String line : lines) {
            ui.centered(c, line, y, size, color);
            y += size + 4;
        }
        c.restoreToCount(clip);
        ui.softkeys(c, t(YES), t(NO));
    }

    private void drawPicker(Canvas c) throws IOException {
        if (choices.isEmpty()) {
            ui.message(c, t(CONTACTS), t(NO_MATCHES), 0, "", t(2976));
            return;
        }
        ui.title(c, t(CONTACTS));
        int bottom = 64;
        for (int i = Math.max(0, pick - 5); i < choices.size(); i++) {
            int y = PhoneLogic.contactTop(i, pick);
            boolean focus = i == pick;
            bottom = y + (focus ? 58 : 32);
            if (bottom > 290) break;
            Contact contact = choices.get(i);
            if (focus) c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"), null,
                    new Rect(18, y, 212, bottom), null);
            int color = ui.artwork.color(focus ? "Highlight_text" : "Text");
            int clip = c.save();
            c.clipRect(3, y, 231, bottom);
            if (marking) c.drawBitmap(ui.artwork.icon(marked.contains(contact.lookup) ? 58916 : 58912), 4, y + 4, null);
            ui.text(c, display(contact), marking ? 31 : 4, y + 24, 25, color);
            if (focus && !contact.numbers.isEmpty()) {
                PhoneData.Number number = contact.numbers.get(0);
                c.drawBitmap(ui.artwork.icon(number.icon()), 19, y + 31, null);
                ui.text(c, number.value, 47, y + 49, 22, color);
            }
            c.restoreToCount(clip);
        }
        if (bottom + 17 < 290) {
            int clip = c.save();
            c.clipRect(57, bottom + 17, 175, bottom + 18);
            c.drawColor(ui.artwork.color("Text"));
            c.restoreToCount(clip);
        }
        boolean checked = marked.contains(choices.get(pick).lookup);
        ui.softkeys(c, t(!marking ? SELECT_LABEL : checked ? UNMARK : MARK), t(marking ? DONE : MARK_SEVERAL));
    }
}
