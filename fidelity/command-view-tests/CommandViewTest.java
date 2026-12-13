package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;

public final class CommandViewTest {
    private static final String NUMBER = "+88888888888888888888";
    private final SonyUi ui;
    private final CommandView view;

    private CommandViewTest(String sony) throws Exception {
        ui = new SonyUi(Paths.get(sony));
        view = new CommandView(ui);
    }

    private String t(String key) { return CommandLabels.text(ui, key); }

    private Canvas prompt(String subject, String instruction, int ms, int peak, int lit) throws IOException {
        Canvas c = new Canvas();
        String action = t(ms < 0 ? "Record" : "Stop");
        view.prompt(c, t("Voice command"), subject, instruction, ms, peak, action, t("Cancel"));
        c.finish();
        assert c.keys.equals(action + "/" + t("Cancel")) && ui.heading.equals(t("Voice command"));
        assert c.text.get(0).equals(subject);
        if (ms < 0) {
            assert c.icons.equals(Collections.singletonList(62174));
            assert ui.progress == -1 && c.lcd.getRGB(40, 264) == 0xff000000;
        } else {
            assert c.icons.equals(Arrays.asList(62174, 60458));
            assert ui.progress == Math.min(ms, 4000) && ui.total == 4000;
            for (int i = 0; i < 21; i++) {
                int x = 40 + i * 9;
                assert c.lcd.getRGB(x, 264) == ui.color(i < lit ? "Progress_bar_slider" : "Progress_bar_fill");
                assert c.lcd.getRGB(x + 7, 264) == 0xff000000;
            }
        }
        return c;
    }

    private void menu(int selected, String[] rows, int... icons) throws IOException {
        Canvas c = new Canvas();
        String[] original = rows.clone();
        view.menu(c, t("Voice control"), rows, selected, t("Select"), t("Back"));
        c.finish();
        assert c.keys.equals(t("Select") + "/" + t("Back")) && ui.heading.equals(t("Voice control"));
        assert Arrays.equals(ui.rows, original) && ui.selected == selected;
        assert Arrays.equals(ui.icons, icons) : Arrays.toString(ui.icons) + " " + Arrays.toString(rows);
    }

    private void run() throws Exception {
        prompt(NUMBER, "Repeat the command", -1, 32768, 0);
        prompt(NUMBER, "Speak now", 0, 0, 0);
        prompt("Busy", "Say your command", 3999, -1, 0);
        prompt("Magic word", "Magic word, then name", 4000, 32768, 21);
        prompt("Answer", "Say Answer or Busy", 5000, Integer.MAX_VALUE, 21);
        Canvas longText = prompt(NUMBER, String.join("", Collections.nCopies(64, "Wide")), 1, 8192, 11);
        assert longText.text.size() == 4 && longText.text.get(3).endsWith("...");
        menu(0, new String[0]);
        menu(1, new String[]{"New voice command", "Test", "Delete", "Play", "Other"},
                60118, 60458, 61009, 61024, 0);
        String[] tags = new String[14];
        Arrays.fill(tags, NUMBER);
        int[] icons = new int[tags.length];
        Arrays.fill(icons, 7, 14, 58733);
        menu(13, tags, icons);
        for (String tag : new String[]{"ar", "az", "en", "ru", "tr", "uk"}) {
            ui.locale(tag);
            String[] subjects = {t("Answer"), t("Busy"), t("Magic word"), NUMBER, NUMBER};
            for (int i = 0; i < subjects.length; i++) {
                String instruction = ui.slot(7942 + i);
                Canvas c = prompt(subjects[i], instruction, 2000, 8192, 11);
                String actual = String.join("", c.text.subList(1, c.text.size())).replace(" ", "");
                assert actual.equals(instruction.replace(" ", "").replace("\n", "")) : tag + c.text;
            }
            menu(0, new String[]{t("Voice dialling"), t("Voice answer"), t("Play caller name"),
                    t("Magic word"), t("Delete all")}, 0, 0, 0, 0, 0);
            menu(0, new String[]{t("Answer") + "  " + t("recorded"), t("Busy"), t("Activate"), t("Info")},
                    58733, 58733, 61081, 60239);
            menu(1, new String[]{t("Magic word"), t("Deactivate")}, 58733, 61009);
            menu(1, new String[]{t("On"), t("Off")}, 60983, 58914);
            menu(1, new String[]{t("Record new"), "Test", t("Delete")}, 60118, 60458, 61009);
            menu(0, new String[]{t("Record")}, 60118);
            menu(6, new String[]{"Start", t("Contacts"), t("Enter number"), t("Edit names"),
                    "Volume +  " + t("Off"), "Android voice", t("Info")},
                    60458, 60269, 60268, 60115, 61024, 60458, 60239);
        }
        ui.failId = 60458;
        Canvas c = new Canvas();
        try {
            view.prompt(c, "", NUMBER, "", 0, 0, "", "");
            throw new AssertionError("Missing icon ignored");
        } catch (IOException expected) {
            c.finish();
            assert c.keys == null;
        }
    }

    public static void main(String[] args) throws Exception {
        new CommandViewTest(args[0]).run();
        System.out.println("PASS voice commands, six languages, full numbers, menu delegation, levels and clipping");
    }
}
