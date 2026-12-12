package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.provider.CallLog.Calls;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalSymbolTable;
import dev.k770.nativeui.SonyUi;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CallHistoryViewTest {
    private static final String[] NAMES = {"ALL", "MISSED", "OUTGOING", "INCOMING"};
    private static final String[] ENGLISH = {"All", "Missed", "Dialled", "Answered"};
    private static final int[] TITLES = {974, 991, 992, 989};
    private static final int[] TABS = {58860, 58869, 58873, 58863};
    private static final int[] TYPES = {0, 58866, 58872, 58862};

    private static void resources(Path root) throws Exception {
        OriginalSymbolTable text = new OriginalSymbolTable(Files.readAllBytes(root.resolve("linked/text.tbl")), "text");
        OriginalSymbolTable icons = new OriginalSymbolTable(Files.readAllBytes(root.resolve("linked/icons.tbl")), "icons");
        for (int i = 0; i < 4; i++) {
            assert text.primaryId("CL_" + NAMES[i] + "_CALLS_TXT") == TITLES[i];
            String prefix = "CALLS_" + NAMES[i];
            for (int variant = 0; variant < 2; variant++) {
                int id = TABS[i] + variant;
                assert icons.primaryId(prefix + (variant == 0 ? "_TAB_ICN" : "_TAB_INACTIVE_ICN")) == id;
                OriginalIcon art = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + id + ".icn")));
                assert art.width == (variant == 0 ? 65 : 44) && art.height == (variant == 0 ? 35 : 29);
            }
            if (i > 0) {
                assert icons.primaryId(prefix + "_ICN") == TYPES[i];
                OriginalIcon art = OriginalIcon.decode(Files.readAllBytes(root.resolve("bank/" + TYPES[i] + ".icn")));
                assert art.width == 25 && art.height == 25;
            }
        }
        System.out.println("PASS 15 original symbol bindings and 11 bank record sizes");
    }

    private static void touches() {
        for (int i = 0; i < 4; i++) {
            assert CallHistoryView.tabAt(48*i, 28) == i;
            assert CallHistoryView.tabAt(48*i + 47.9f, 60.9f) == i;
        }
        assert CallHistoryView.tabAt(-1, 30) == -1 && CallHistoryView.tabAt(192, 30) == -1;
        assert CallHistoryView.tabAt(12, 27) == -1 && CallHistoryView.tabAt(12, 61) == -1;
        assert CallHistoryView.rowAt(96, 0, 0) == -1;
        for (int count : new int[]{1, 4, 5, 6, 500}) {
            for (int selected = 0; selected < count; selected++) {
                int y = 96;
                assert CallHistoryView.rowAt(y - 1, selected, count) == -1;
                int first = Math.max(0, selected - 4);
                for (int i = first; i < Math.min(count, first + 5); i++) {
                    assert CallHistoryView.rowAt(y, selected, count) == i;
                    y += i == selected ? 58 : 31;
                    assert CallHistoryView.rowAt(y - .1f, selected, count) == i;
                }
                assert CallHistoryView.rowAt(y, selected, count) == -1;
                assert CallHistoryView.rowAt(290, selected, count) == -1;
            }
        }
        System.out.println("PASS tab edges and all row boundaries for 516 selection positions");
    }

    private static Canvas draw(SonyUi ui, CallHistoryView view, long time, int tab,
                               List<PhoneData.Recent> rows, int selected) throws Exception {
        ui.frame(time);
        Canvas c = new Canvas();
        view.draw(c, tab, rows, selected, "one\ntwo", "left", "right");
        assert c.depth == 0;
        assert c.events.contains("title " + ui.slot(TITLES[tab]));
        assert c.events.get(c.events.size()-1).equals("keys left right");
        return c;
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        resources(root);
        touches();
        SonyUi ui = new SonyUi(root);
        CallHistoryView view = new CallHistoryView(ui);
        for (String tag : new String[]{"ar", "az", "ru", "tr", "uk", "en"}) {
            Path pack = root.resolve("fs/tpa/preset/system/language/" + tag + ".lng");
            ui.pack = OriginalLanguage.parse(Files.readAllBytes(pack));
            for (int tab = 0; tab < 4; tab++) {
                assert !ui.slot(TITLES[tab]).isEmpty();
                if (tag.equals("en")) assert ui.slot(TITLES[tab]).equals(ENGLISH[tab]);
                Canvas c = draw(ui, view, -1, tab, Collections.emptyList(), 0);
                assert c.events.contains("empty one") && c.events.contains("empty two");
                assert !c.events.toString().contains("Highlight");
                for (int i = 0; i < 4; i++) {
                    int x = Math.max(0, 48*i - (tab == i ? 11 : 0)) + 2;
                    assert c.events.contains("icon" + (TABS[i] + (tab == i ? 0 : 1)) + " " + x + " 30 255") : c.events;
                }
            }
        }
        System.out.println("PASS 24 localized tab renders with original theme, wrapped empties and supplied keys");

        List<PhoneData.Recent> rows = new ArrayList<>();
        int[] types = {1, 2, 3, 5, 6, 4};
        String longLabel = "Long synthetic label for a scrolling check";
        for (int i = 0; i < 500; i++) {
            rows.add(new PhoneData.Recent(i, i == 1 ? longLabel : "test" + i, "000", types[i%6],
                    i == 0 ? Calls.PRESENTATION_RESTRICTED : Calls.PRESENTATION_ALLOWED, i, 0));
        }
        Canvas c = draw(ui, view, -1, 0, rows, 0);
        assert c.events.contains(ui.slot(997)+" 31 120") && !c.events.toString().contains("test0");
        assert c.events.contains("icon58862 4 100 255") && c.events.contains("icon58872 4 158 255");
        assert c.events.contains("icon58866 4 189 255") && c.events.contains("icon58856 4 220 255");
        assert c.events.contains("date0  time0 31 145");
        c = draw(ui, view, -1, 0, rows, 499);
        assert c.events.contains("rect 232 280 239 290");
        assert c.events.contains("test495 31 120") && c.events.contains("test499 31 244");
        assert c.events.contains("Highlight_small_image/194x58 18 220 255");
        assert !c.events.toString().contains("test494");
        c = draw(ui, view, 0, 0, rows, 1);
        assert c.events.contains("icon58870 50 30 0");
        // The second row is fully transparent on the first frame. Its pan starts when first visible.
        draw(ui, view, 100, 0, rows, 1);
        c = draw(ui, view, 1400, 0, rows, 1);
        assert c.events.contains(longLabel + " 16 151") && c.events.contains("date1  time1 31 176") : c.events;
        c = draw(ui, view, 1500, 0, rows, 2);
        assert c.events.contains("Highlight_small_image/194x58 18 127 255");
        c = draw(ui, view, 1700, 0, rows, 2);
        assert c.events.contains("Highlight_small_image/194x58 18 158 255");
        c = draw(ui, view, 1800, 3, rows, 0);
        assert c.events.contains("translate -222 0");
        c = draw(ui, view, 2100, 3, rows, 0);
        assert c.events.contains("translate 0 0");
        c = draw(ui, view, 2200, 0, rows, 0);
        assert c.events.contains("translate 222 0");
        System.out.println("PASS privacy, row types, 500-row scroll, selected pan, highlight travel and tab wrap");
    }
}
