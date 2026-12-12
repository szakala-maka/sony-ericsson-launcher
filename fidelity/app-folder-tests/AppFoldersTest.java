package dev.k770.nativeui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.zip.CRC32;
import static dev.k770.nativeui.SonyApp.*;

public final class AppFoldersTest {
    private static final String APP = "org.example/org.example.Main";
    private static final String OTHER = "org.example/org.example.Alias";
    private static final class Preferences implements SharedPreferences, SharedPreferences.Editor {
        Object value;
        String pending;
        int writes;
        public String getString(String key, String fallback) {
            check("android-app-folders".equals(key));
            return value == null ? fallback : (String) value;
        }
        public Editor edit() { return this; }
        public Editor putString(String key, String value) {
            check("android-app-folders".equals(key));
            pending = value;
            return this;
        }
        public void apply() { writes++; value = pending; }
    }

    private final Preferences prefs = new Preferences();
    private final SonyUi ui = new SonyUi();
    private AppFolders manager = new AppFolders(ui, prefs);

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }
    private void screen(String expected) throws IOException {
        ui.line = "";
        manager.draw(null);
        if (!ui.line.contains(expected) || !manager.description().contains(expected))
            throw new AssertionError("Expected " + expected + ", got " + ui.line + " / " + manager.description());
    }
    private void keys(int... keys) {
        for (int key : keys) check(manager.key(key, 0, 0));
    }
    private void type(String text) {
        text.codePoints().forEach(cp -> check(manager.key(0, cp, 0)));
    }
    private void recreate() {
        Bundle state = manager.save();
        manager = new AppFolders(ui, prefs);
        manager.restore(state);
    }
    private void integrationKeys() throws IOException {
        manager.open("", APP, "Clock");
        check(!manager.key(END, 0, 0));
        keys(SELECT);
        type("223");
        keys(SELECT, SELECT, SELECT);
        String id = manager.selection();
        check("Bd".equals(manager.name(id)) && manager.contains(id, APP));
        manager.open(id, APP, "Clock");
        keys(SELECT, UP, UP, SELECT, CLEAR, CLEAR);
        type("2");
        check(manager.key(0, '2', 1));
        keys(SELECT);
        screen("2. Open");
        keys(UP, SELECT, BACK);
        screen("2. Delete folder");
        keys(BACK, UP, UP, SELECT);
        check(!manager.visible() && manager.selection().isEmpty() && manager.contains(id, APP));
    }

    private void flow() throws IOException {
        check(!manager.visible() && !manager.key(SELECT, 0, 0));
        manager.open("unknown", APP, "Clock");
        screen("App folders. New folder");
        keys(LSK);
        type("22");
        screen("New folder. Name. B");
        SystemClock.now += 901;
        type("2");
        recreate();
        screen("Name. Ba");
        keys(LEFT, CLEAR);
        type("22");
        keys(RIGHT, SELECT);
        screen("Ba. Add Clock");
        check(!prefs.value.toString().contains("Clock"));
        keys(SELECT);
        screen("Ba. Open");
        keys(LSK);
        String first = manager.selection();
        check(!first.isEmpty() && !manager.visible() && manager.contains(first, APP));
        check(!manager.contains(first, OTHER) && !manager.contains("", APP));
        recreate();
        check(!manager.visible() && first.equals(manager.selection()) && "Ba".equals(manager.name(first)));
        manager.open(first, OTHER, "Clock");
        keys(SELECT, DOWN);
        screen("Ba. Add Clock");
        keys(SELECT, DOWN, DOWN, SELECT);
        screen("Rename folder. Name. Ba");
        keys(CLEAR, CLEAR);
        type("Work");
        recreate();
        keys(SELECT, RSK, BACK);
        check(first.equals(manager.selection()) && "Work".equals(manager.name(first)));
        check(manager.contains(first, OTHER) && manager.contains(first, APP));
        manager.open("", APP, "Clock");
        keys(SELECT, SELECT);
        screen("Enter a folder name");
        keys(BACK);
        type("work");
        keys(LSK);
        screen("Name already in use");
        keys(SELECT, BACK, SELECT);
        type("Play");
        keys(SELECT, SELECT, SELECT);
        String second = manager.selection();
        check(!second.equals(first) && manager.contains(second, APP) && manager.contains(first, APP));
        manager.open(second, APP, "Clock");
        keys(SELECT, DOWN);
        screen("Play. Remove Clock");
        keys(SELECT, BACK, BACK);
        check(second.equals(manager.selection()) && !manager.contains(second, APP) && manager.contains(first, APP));
        manager.open(second, "", "");
        keys(SELECT, DOWN);
        screen("Play. Rename");
        keys(SELECT, CLEAR, RSK, DOWN, SELECT);
        screen("Delete folder \"Play\"?");
        int writes = prefs.writes;
        check(manager.key(SELECT, 0, 1));
        keys(RSK);
        check(writes == prefs.writes && "Play".equals(manager.name(second)));
        keys(SELECT);
        recreate();
        keys(LSK);
        check(manager.name(second).isEmpty() && manager.selection().isEmpty());
        screen("App folders. Work");
        keys(SELECT, SELECT);
        manager.open(first, "", "");
        keys(DOWN);
        screen("All apps");
        keys(SELECT);
        check(!manager.visible() && manager.selection().isEmpty() && manager.contains(first, APP));
    }

    private void disappearing() throws IOException {
        manager.open("", APP, "Clock");
        keys(SELECT);
        type("One");
        keys(SELECT, SELECT, SELECT);
        String id = manager.selection();
        manager.open(id, APP, "Clock");
        keys(SELECT, UP, SELECT);
        Bundle prompt = manager.save();
        Object old = prefs.value;
        AppFolders other = new AppFolders(ui, prefs);
        other.open(id, OTHER, "Alias");
        other.key(SELECT, 0, 0);
        other.key(DOWN, 0, 0);
        other.key(SELECT, 0, 0);
        manager.restore(prompt);
        screen("App folders. One");
        check(manager.contains(id, OTHER));
        keys(SELECT, UP, SELECT);
        other.open(id, APP, "Clock");
        other.key(SELECT, 0, 0);
        other.key(UP, 0, 0);
        other.key(SELECT, 0, 0);
        other.key(LSK, 0, 0);
        int writes = prefs.writes;
        keys(SELECT);
        screen("Folders changed");
        check(manager.selection().isEmpty() && manager.name(id).isEmpty());
        manager.restore(prompt);
        screen("New folder");
        check(writes == prefs.writes);
        manager.open(id, "bad component", "");
        keys(SELECT);
        type("One");
        keys(SELECT);
        screen("One. Open");
        keys(SELECT);
        String replacement = manager.selection();
        check(!id.equals(replacement) && !manager.contains(replacement, APP));
        manager.restore(prompt);
        screen("New folder");
        check("One".equals(manager.name(replacement)));
        manager.open(replacement, APP, "Clock");
        keys(SELECT, DOWN);
        prefs.value = "unknown future version";
        keys(SELECT);
        screen("Can't read folders");
        check("unknown future version".equals(prefs.value) && !old.equals(prefs.value));
        prefs.value = old;
        manager.open(id, APP, "Clock");
        keys(SELECT);
        prefs.value = null;
        keys(SELECT);
        check(!manager.visible() && manager.selection().isEmpty() && manager.name(id).isEmpty());
    }

    private static String signed(String body) {
        CRC32 crc = new CRC32();
        crc.update(body.getBytes(StandardCharsets.UTF_8));
        return "v1:" + Long.toHexString(crc.getValue()) + body;
    }
    private void storage() throws IOException {
        AppFolderStore store = new AppFolderStore();
        AppFolderStore.Folder folder = store.create("Caf\u00e9");
        check(!store.nameError("CAFE\u0301", null).isEmpty());
        check(!store.nameError("All apps", null).isEmpty());
        check(!store.nameError("\u200b", null).isEmpty());
        check(!AppFolderStore.component("a/b/c") && !AppFolderStore.component("a/\ud800"));
        for (int i = 0; i < AppFolderStore.MAX_MEMBERS; i++) folder.members.add(APP + i);
        String valid = store.encode();
        String row = "\n" + folder.id + "\tTest";
        for (Object bad : new Object[] { 3, "", "v2:0", valid.substring(0, valid.length()-1),
                signed(row + row), signed(row + "\t" + APP + "\t" + APP), signed(row + "\tnoflat"),
                signed(valid.substring(valid.indexOf('\n')) + "\t" + OTHER),
                String.join("", Collections.nCopies(65537, "x")) }) {
            prefs.value = bad;
            manager.open("", APP, "Clock");
            screen("Can't read folders");
            keys(SELECT);
            check(!manager.visible() && prefs.writes == 0 && prefs.value == bad);
        }
        prefs.value = valid;
        manager.open(folder.id, OTHER, "Alias");
        keys(SELECT, DOWN, SELECT);
        screen("Folder full");
        check(!manager.contains(folder.id, OTHER) && prefs.writes == 0);
        folder.members.clear();
        String prefix = "a/" + String.join("", Collections.nCopies(500, "x"));
        for (int i = 0; i < 129; i++) folder.members.add(prefix + i);
        prefs.value = store.encode();
        check(prefs.value != null);
        manager.open(folder.id, prefix + "new", "Long");
        keys(SELECT, DOWN, SELECT);
        screen("Folder storage full");
        check(!manager.contains(folder.id, prefix + "new") && prefs.writes == 0);
        folder.members.clear();
        for (int i = 1; i < AppFolderStore.MAX_FOLDERS; i++) store.create("Group " + i);
        prefs.value = store.encode();
        manager.open("", APP, "Clock");
        keys(SELECT);
        screen("Folder limit reached");
        keys(RSK, UP, UP);
        screen("Group 31");
        check(prefs.writes == 0);
    }

    public static void main(String[] args) throws IOException {
        new AppFoldersTest().integrationKeys();
        new AppFoldersTest().flow();
        new AppFoldersTest().disappearing();
        new AppFoldersTest().storage();
        System.out.println("AppFolders host checks passed");
    }
}
