package dev.k770.nativeui.phone;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.phone.PhoneData.Contact;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;

public final class ContactGroupsTest {
    private final SonyUi ui;
    private final SharedPreferences prefs;
    private final List<Contact> opened = new ArrayList<>();
    private int exits;
    private final ContactGroups screen;
    private final Contact first = new Contact(8, "Sample member", "opaque:a/|\u2603");
    private final Contact second = new Contact(9, "Second", "key.b");

    private ContactGroupsTest(SonyUi ui) {
        this.ui = ui;
        prefs = ui.activity.prefs;
        screen = new ContactGroups(ui, opened::add, () -> exits++);
        first.numbers.add(new PhoneData.Number(77, 88, "5550100", 2));
    }

    private void keys(int... keys) throws Exception {
        for (int key : keys) {
            assert screen.key(key, key > 0 ? key : 0, 0);
            screen.draw(new Canvas());
        }
    }

    private List<String> frame(String... expected) throws Exception {
        Canvas c = new Canvas();
        screen.draw(c);
        for (String item : expected) assert c.events.contains(item) : item + " absent from " + c.events;
        return c.events;
    }

    private void run() throws Exception {
        screen.open(Arrays.asList(first, second));
        frame("Groups", "selected New group", "Add/");
        keys(SELECT);
        assert screen.writingKeys();
        frame("New group", "Group name:", "Continue/More");
        keys(LSK);
        frame("You must enter a group name");
        keys(BACK, '2', LSK);
        assert !screen.writingKeys();
        frame("A", "selected New", "Add/Done");
        keys(SELECT);
        frame("Contacts", first.name, "5550100", "60268", "Select/Mark sev.");
        keys(SELECT);
        frame("A", first.name, "selected New");
        assert prefs.writes == 0;
        keys(RSK);
        frame("Groups", "selected New group", "A");
        // Decode the entire preference independently. There are no additional fields
        // for the display name, phone number, number type or provider data row ID.
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(prefs.value)));
        assert in.readInt() == 1 && in.readUTF().equals("A") && in.readInt() == 1;
        assert in.readUTF().equals(first.lookup) && in.readLong() == 8 && in.read() == -1;

        screen.close();
        screen.open(Arrays.asList(first, second));
        keys(DOWN);
        frame("selected A", "Edit/More");
        keys(LSK, DOWN);
        frame("selected " + first.name, "Delete/Done");
        keys(SELECT);
        assert opened.size() == 1 && opened.get(0) == first;
        keys(CLEAR);
        frame("Delete from group?", "Yes/No");
        screen.key(LSK, 0, 1);
        keys(RSK, SELECT);
        assert opened.size() == 2 && prefs.writes == 1;

        Contact reused = new Contact(first.id, "Different person", "other");
        Contact moved = new Contact(83, "Updated", first.lookup);
        screen.refresh(Arrays.asList(reused));
        assert !frame("selected Not found").contains(first.name);
        keys(SELECT);
        frame("Not found", "OK/");
        assert opened.size() == 2 && prefs.writes == 1;
        keys(BACK);
        screen.refresh(Arrays.asList(reused, moved));
        keys(SELECT);
        assert opened.get(2) == moved;
        screen.refresh(Arrays.asList(reused));
        keys(LSK, LSK);
        assert !frame("selected New").contains("Not found");
        keys(RSK, RSK);
        frame("selected Send message", "Rename group", "Delete group", "Info/");
        keys(SELECT);
        frame("Not available");
        keys(BACK, DOWN, SELECT);
        frame("Rename group", "A", "Save/More");
        keys('3', '3', LSK);
        frame("selected New group", "Ae");

        keys(SELECT, 'a', 'E', LSK);
        frame("Group name already exists");
        keys(BACK, BACK, DOWN, SELECT);
        screen.refresh(Arrays.asList(first, second, new Contact(65, "No stable key", null)));
        keys(SELECT, RSK, LSK);
        assert !frame("58916", "58912", "Unmark/Done").contains("No stable key");
        keys(DOWN, SELECT, RSK);
        frame(first.name, second.name);
        keys(SELECT, SELECT); // Selecting the same contact again is idempotent.
        assert new GroupStore(ui.activity).read().get(0).members.size() == 2;
        keys(SELECT, DOWN);
        screen.refresh(Arrays.asList(second, first));
        frame("Select/Mark sev.");
        screen.refresh(Arrays.asList(first));
        frame("selected New", "Add/Done"); // Lost picker focus must not target its successor.
        keys(RSK, CLEAR);
        frame("Ae", "Delete group?", "Yes/No");
        keys(BACK, RSK, UP, SELECT);
        frame("Delete group?");
        keys(LSK);
        assert prefs.value == null;
        keys(BACK);
        assert exits == 1 && !screen.key(SELECT, 0, 0);

        screen.open(Arrays.asList());
        keys(LSK, '2', RSK, SELECT);
        frame("symbol 0");
        keys(SELECT, SELECT, LSK);
        frame("No matches", "/Back");
        keys(BACK, RSK);
        frame("A.");
        keys(DOWN, CLEAR, LSK);
        assert prefs.value == null;
        keys(SELECT, '2', SELECT);
        screen.refresh(Arrays.asList(first));
        keys(SELECT, SELECT, BACK, '3', SELECT);
        frame("Ad", first.name);
        screen.close();
        screen.refresh(Arrays.asList(first));
        assert !screen.writingKeys() && frame().isEmpty() && prefs.value == null;

        screen.open(Arrays.asList(first, second));
        keys(SELECT, '2', SELECT, SELECT, RSK, LSK, DOWN);
        screen.refresh(Arrays.asList(second)); // The first mark disappeared before Done.
        keys(LSK, RSK);
        assert !frame(second.name).contains(first.name);
        keys(RSK, SELECT, '3', SELECT, SELECT, LSK, RSK);
        screen.close();
        screen.open(Arrays.asList(first, second));
        keys(UP, CLEAR, LSK);
        assert !frame("A").contains("D");
        keys(DOWN, SELECT, DOWN, SELECT);
        assert opened.get(opened.size() - 1) == second;
        Contact ambiguous = new Contact(19, "Collision", second.lookup);
        screen.refresh(Arrays.asList(ambiguous, new Contact(18, "Other", second.lookup)));
        frame("selected Not found");
        keys(UP, SELECT);
        frame("No matches");
        keys(BACK, RSK, CLEAR, LSK);
        assert prefs.value == null;

        for (String malformed : Arrays.asList("!", "AAAAAQ==", "AAAAAAA=")) {
            prefs.value = malformed;
            screen.open(Arrays.asList(first));
            frame("Not available");
            keys(SELECT);
            assert malformed.equals(prefs.value);
        }
    }

    public static void main(String[] args) throws Exception {
        OriginalLanguage language = OriginalLanguage.parse(Files.readAllBytes(Paths.get(args[0])));
        new ContactGroupsTest(new SonyUi(language)).run();
        System.out.println("PASS captured Groups flow, preferences, refresh, multiselect, cancellation and closed state");
    }
}
