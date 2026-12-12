package dev.k770.nativeui;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.AppFolderStore.Folder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static dev.k770.nativeui.SonyApp.*;

/** Android extension for the launcher's Apps screen. The host owns filtering and status chrome. */
public final class AppFolders {
    private static final String KEY = "android-app-folders";
    private static final String TITLE = "App folders";
    private static final String UNREADABLE = "Can't read folders. Saved data left unchanged.";
    private enum Page { CLOSED, LIST, ACTIONS, CREATE, RENAME, DELETE, UNAVAILABLE }
    private final SonyUi ui;
    private final SharedPreferences prefs;
    private final SonyEditor editor = new SonyEditor();
    private AppFolderStore store;
    private String snapshot;
    private Page page = Page.CLOSED;
    private String selected = "", component = "", label = "", notice = "";
    private int row, action;

    public AppFolders(SonyUi ui, SharedPreferences prefs) {
        this.ui = ui;
        this.prefs = prefs;
        reload();
    }

    private boolean reload() {
        try {
            snapshot = prefs.getString(KEY, null);
            store = AppFolderStore.decode(snapshot);
        } catch (ClassCastException wrongType) {
            store = null;
        }
        if (store != null) return true;
        store = new AppFolderStore();
        return false;
    }

    public void open(String currentFolder, String componentId, String label) {
        dismiss();
        page = reload() ? Page.LIST : Page.UNAVAILABLE;
        selected = store.find(currentFolder) == null ? "" : currentFolder;
        component = AppFolderStore.component(componentId) ? componentId : "";
        this.label = label != null && !label.trim().isEmpty() && label.length() <= 80
                && AppFolderStore.plain(label) ? label.trim() : "app";
        row = selected.isEmpty() ? 1 : 2 + store.folders.indexOf(store.find(selected));
        action = 0;
    }

    public boolean visible() { return page != Page.CLOSED; }

    public void close() {
        if (visible()) {
            reload();
            if (store.find(selected) == null) selected = "";
        }
        dismiss();
    }

    private void dismiss() {
        page = Page.CLOSED;
        notice = component = label = "";
        editor.set("");
    }

    public String selection() { return selected; }

    public String name(String folderId) {
        Folder folder = store.find(folderId);
        return folder == null ? "" : folder.name;
    }

    public boolean contains(String folderId, String componentId) {
        Folder folder = store.find(folderId);
        return folder != null && folder.members.contains(componentId);
    }

    private Folder focus() { return row < 2 ? null : store.folders.get(row - 2); }

    private List<String> rows() {
        List<String> rows = new ArrayList<>();
        rows.add("All apps");
        rows.add("New folder");
        for (Folder folder : store.folders) rows.add(folder.name);
        return rows;
    }

    private List<String> actions() {
        List<String> rows = new ArrayList<>();
        rows.add("Open");
        if (!component.isEmpty())
            rows.add((focus().members.contains(component) ? "Remove " : "Add ") + label);
        rows.add("Rename");
        rows.add("Delete folder");
        return rows;
    }

    private String prompt() {
        return "Delete folder \"" + focus().name + "\"?\nApps will stay installed.";
    }

    private String editTitle() { return page == Page.CREATE ? "New folder" : "Rename folder"; }

    public void draw(Canvas c) throws IOException {
        if (!visible()) return;
        ui.background(c);
        if (!notice.isEmpty()) {
            ui.message(c, TITLE, notice, 0, "OK", "Back");
            return;
        }
        switch (page) {
            case LIST: ui.list(c, TITLE, rows(), row, "Select", "Back"); break;
            case ACTIONS: ui.list(c, focus().name, actions(), action, "Select", "Back"); break;
            case CREATE:
            case RENAME: ui.smallEditor(c, editTitle(), "Name", editor, "Save", "Cancel"); break;
            case DELETE: ui.message(c, TITLE, prompt(), 0, "Yes", "No"); break;
            case UNAVAILABLE: ui.message(c, TITLE, UNREADABLE, 0, "OK", "Back"); break;
            default: break;
        }
    }

    public String description() {
        if (!notice.isEmpty()) return TITLE + ". " + notice;
        switch (page) {
            case LIST: return TITLE + ". " + rows().get(row);
            case ACTIONS: return focus().name + ". " + actions().get(action);
            case CREATE:
            case RENAME: return editTitle() + ". Name. " + editor.text;
            case DELETE: return prompt() + " Yes or No.";
            case UNAVAILABLE: return UNREADABLE;
            default: return "";
        }
    }

    public boolean key(int key, int unicode, int repeat) {
        if (!visible()) return false;
        boolean accept = key == SELECT || key == LSK;
        boolean back = key == BACK || key == RSK;
        if (repeat != 0 && (accept || back || key == END)) return true;
        if (key == END) return false; // Host handles Home.
        if (!notice.isEmpty()) {
            if (accept || back || key == CLEAR) notice = "";
            return true;
        }
        boolean editing = page == Page.CREATE || page == Page.RENAME;
        if (back || (!editing && key == CLEAR && repeat == 0)) {
            switch (page) {
                case RENAME:
                case DELETE: page = Page.ACTIONS; break;
                case CREATE:
                case ACTIONS: page = Page.LIST; break;
                default: close();
            }
        } else if (editing) {
            if (accept) saveName();
            else if (unicode == '*') {
                if (repeat == 0) editor.cycleCase();
            } else if (unicode <= 0 || (Character.isValidCodePoint(unicode)
                    && AppFolderStore.plain(new String(Character.toChars(unicode))))) {
                editor.key(key, unicode, repeat);
            }
        } else if (accept) {
            switch (page) {
                case LIST:
                    if (row == 0) {
                        selected = "";
                        close();
                    } else if (row == 1) {
                        if (store.folders.size() >= AppFolderStore.MAX_FOLDERS) notice = "Folder limit reached.";
                        else edit(Page.CREATE, "");
                    } else {
                        page = Page.ACTIONS;
                        action = 0;
                    }
                    break;
                case ACTIONS: chooseAction(); break;
                case DELETE:
                    store.folders.remove(row - 2);
                    if (persist()) {
                        if (store.find(selected) == null) selected = "";
                        row = Math.min(row, store.folders.size() + 1);
                        page = Page.LIST;
                    }
                    break;
                case UNAVAILABLE: close(); break;
                default: break;
            }
        } else if (key == UP || key == DOWN) {
            int delta = key == UP ? -1 : 1;
            if (page == Page.LIST) row = Math.floorMod(row + delta, store.folders.size() + 2);
            if (page == Page.ACTIONS) action = Math.floorMod(action + delta, actions().size());
        }
        return true;
    }

    private void chooseAction() {
        Folder folder = focus();
        if (action == 0) {
            selected = folder.id;
            close();
        } else if (action == 1 && !component.isEmpty()) {
            if (!folder.members.remove(component)) {
                if (folder.members.size() >= AppFolderStore.MAX_MEMBERS) {
                    notice = "Folder full.";
                    return;
                }
                folder.members.add(component);
            }
            if (persist()) action = 0;
        } else if (action == actions().size() - 2) {
            edit(Page.RENAME, folder.name);
        } else {
            page = Page.DELETE;
        }
    }

    private void edit(Page target, String name) {
        editor.set(name);
        editor.maximum = AppFolderStore.MAX_NAME;
        editor.sentenceCase = true;
        editor.resetCase();
        page = target;
    }

    private void saveName() {
        editor.commit();
        String name = editor.text.trim();
        Folder folder = focus();
        notice = store.nameError(name, folder);
        if (!notice.isEmpty()) return;
        if (page == Page.CREATE) {
            store.create(name);
            if (!persist()) return;
            row = store.folders.size() + 1;
            action = component.isEmpty() ? 0 : 1;
        } else {
            folder.name = name;
            if (!persist()) return;
            action = 0;
        }
        page = Page.ACTIONS;
    }

    // The launcher writes on its UI thread. Reject stale edits, including a stale delete prompt.
    private boolean persist() {
        String next = store.encode();
        if (next == null) {
            store = AppFolderStore.decode(snapshot);
            notice = "Folder storage full.";
            return false;
        }
        try {
            if (Objects.equals(snapshot, prefs.getString(KEY, null))) {
                prefs.edit().putString(KEY, next).apply();
                snapshot = next;
                return true;
            }
        } catch (ClassCastException wrongType) {
            // Reopen read-only below.
        }
        open(selected, component, label);
        if (page == Page.LIST) notice = "Folders changed. Please try again.";
        return false;
    }

    // Keep only the format/checksum header in saved state, never a second copy of the catalog.
    private String revision() {
        if (snapshot == null || page == Page.UNAVAILABLE) return "";
        int end = snapshot.indexOf('\n');
        return end < 0 ? snapshot : snapshot.substring(0, end);
    }

    public Bundle save() {
        Bundle state = new Bundle();
        state.putString("selected", selected);
        if (!visible()) return state;
        state.putString("page", page.name());
        state.putString("component", component);
        state.putString("label", label);
        state.putString("focus", row < 2 ? (row == 0 ? "all" : "new") : focus().id);
        state.putInt("action", action);
        state.putString("notice", notice);
        if (page == Page.CREATE || page == Page.RENAME) state.putBundle("editor", editor.save());
        if (page == Page.RENAME || page == Page.DELETE || page == Page.ACTIONS)
            state.putString("revision", revision());
        return state;
    }

    public void restore(Bundle state) {
        if (state == null) return;
        open(state.getString("selected", ""), state.getString("component", ""), state.getString("label", ""));
        String saved = state.getString("page", "");
        if (saved.isEmpty()) { close(); return; }
        if (page == Page.UNAVAILABLE) return;
        String id = state.getString("focus", "");
        Folder folder = store.find(id);
        if ("all".equals(id)) row = 0;
        else if ("new".equals(id)) row = 1;
        else if (folder != null) row = 2 + store.folders.indexOf(folder);
        else return; // A vanished folder must never redirect a command to its successor.
        if (folder != null) {
            if (!revision().equals(state.getString("revision", ""))) return;
            action = Math.max(0, Math.min(state.getInt("action", 0), actions().size() - 1));
            if ("ACTIONS".equals(saved)) page = Page.ACTIONS;
            if ("DELETE".equals(saved)) page = Page.DELETE;
            if ("RENAME".equals(saved)) page = Page.RENAME;
        } else if (row == 1 && "CREATE".equals(saved) && store.folders.size() < AppFolderStore.MAX_FOLDERS) {
            page = Page.CREATE;
        }
        if (page == Page.CREATE || page == Page.RENAME) {
            edit(page, folder == null ? "" : folder.name);
            Bundle draft = state.getBundle("editor");
            if (draft != null) {
                String text = draft.getString("text", "");
                if (text.length() <= editor.maximum && AppFolderStore.plain(text)) {
                    editor.restore(draft);
                    editor.maximum = AppFolderStore.MAX_NAME;
                    editor.numeric = editor.hashSeparators = false;
                    editor.sentenceCase = true;
                }
            }
        }
        notice = state.getString("notice", "");
    }
}
