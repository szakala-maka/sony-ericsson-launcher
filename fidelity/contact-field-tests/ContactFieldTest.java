package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalPng;
import dev.k770.nativeui.OriginalSymbolTable;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;

public final class ContactFieldTest {
    private static final String[] FIELDS = ("Name:|Mobile:|Home:|Work:|Fax:|Other:|New number:|Email:|"
            + "Web address:|Title:|Company:|Street:|City:|State:|Zip code:|Country:|Info:|Birthday:").split("[|]");
    private static final int[] ART = {60214, 60185, 60184, 60187, 60185, 60186, 60185, 60183,
            60208, 60215, 60213, 60196, 60196, 60196, 60196, 60196, 60196, 60203};
    private static final String[] TYPES = {"Mobile", "Home", "Work", "Fax", "Other"};
    private static final int[] TYPE_ART = {60268, 60259, 60305, 60258, 60272};
    private static final String[] KEYS = ("Contacts|New contact|Contact saved|Save changes?|Delete?|"
            + "Number type|Picture|Ringtone|Voice command|Add|Edit|Save|More|OK|Yes|No|Back|Select|Cancel|"
            + "Delete|Call|Send message|Open contact|Edit contact|Send contact|Default number|Delete contact|"
            + "Options|Speed dial|Groups|Birthday|DD-MMM-YYYY|Open").split("[|]");

    private static OriginalIcon icon(Path assets, int id) throws Exception {
        return OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + id + ".icn")));
    }

    // The full symbol prefixes are unknown. Check the common 24-bit prefix states
    // inferred from the LCD matches against other suffixes in the original table.
    private static void binding(OriginalSymbolTable icons, int prefix, String suffix, int id) {
        int shift = 6 * (suffix.length() % 4);
        int rotated = ((prefix << shift) | (prefix >>> (24 - shift))) & 0xffffff;
        int hash = rotated ^ OriginalSymbolTable.nameHash(suffix);
        ByteBuffer table = ByteBuffer.wrap(icons.originalBytes()).order(ByteOrder.LITTLE_ENDIAN);
        while (table.hasRemaining()) {
            int key = table.getInt(), value = table.getInt();
            if (key == hash && value == id) return;
        }
        throw new AssertionError(suffix + " -> " + id);
    }

    private static void languages(Path assets) throws Exception {
        SonyUi ui = new SonyUi();
        ContactLabels labels = new ContactLabels(ui);
        ContactFieldView view = new ContactFieldView(ui);
        Canvas c = new Canvas();
        OriginalSymbolTable icons = new OriginalSymbolTable(
                Files.readAllBytes(assets.resolve("linked/icons.tbl")), "original icon bank");
        binding(icons, 0xf1291d, "_PHONE_NUMBER_INPUT_ICN", 60185);
        binding(icons, 0xf1291d, "_CONTACT_MOBILE_NUMBER_ICN", 60185);
        binding(icons, 0xf1291d, "_CONTACT_HOME_NUMBER_ICN", 60184);
        binding(icons, 0xf1291d, "_CONTACT_WORK_NUMBER_ICN", 60187);
        binding(icons, 0xf1291d, "_CONTACT_OTHER_NUMBER_ICN", 60186);
        binding(icons, 0xf1291d, "_CONTACT_EMAIL_INPUT_ICN", 60183);
        binding(icons, 0xf1291d, "_URL_ICN", 60208);
        binding(icons, 0xf1591d, "_CONTACT_NAME_ICN", 60214);
        binding(icons, 0xf1591d, "_CONTACT_COMPANY_ICN", 60213);
        binding(icons, 0xf1591d, "_CONTACT_TITLE_ICN", 60215);
        for (int i = 0; i < TYPES.length; i++) {
            String symbol = "HPB_" + TYPES[i].toUpperCase(Locale.ROOT) + "_ICN";
            assert icons.primaryId(symbol) == TYPE_ART[i] : symbol;
            OriginalIcon image = icon(assets, TYPE_ART[i]);
            assert image.width == 25 && image.height == 25;
        }
        for (int id : ART) icon(assets, id);
        for (String tag : new String[]{"en", "ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = OriginalLanguage.parse(Files.readAllBytes(
                    assets.resolve("fs/tpa/preset/system/language/" + tag + ".lng")));
            ui.artwork.language.pack = pack;
            for (String[] group : new String[][]{FIELDS, TYPES, KEYS}) {
                for (String key : group) {
                    ui.artwork.language.last = -1;
                    String actual = labels.t(key);
                    int id = ui.artwork.language.last;
                    assert id >= 0 : key;
                    String original = pack.slot(id).text;
                    if ("en".equals(tag)) {
                        assert key.equals(actual) : key + " = " + actual;
                        assert original.equals("Number type".equals(key) ? "Type:" : key) : id;
                    } else {
                        assert actual.equals(original.trim().isEmpty() ? key : original) : tag + " " + key;
                    }
                }
            }
            for (int i = 0; i < FIELDS.length; i++) {
                SonyEditor edit = new SonyEditor("test", i >= 1 && i <= 6 || i == 14);
                edit.cursor = 2;
                view.editor(c, FIELDS[i], edit, "More");
                assert edit == ui.editor && "test".equals(edit.text) && edit.cursor == 2;
                assert ui.icon == ART[i] && ui.field.equals(labels.t(FIELDS[i])) : FIELDS[i];
                assert ui.title.equals(labels.t("Edit")) && ui.left.equals(labels.t("OK"));
                assert ui.right.equals(labels.t("More"));
            }
            for (int i = 0; i < TYPES.length; i++) {
                view.types(c, i);
                assert ui.title.equals(labels.t("Number type")) && ui.selected == i;
                assert ui.left.equals(labels.t("Select")) && "".equals(ui.right);
                assert Arrays.equals(ui.icons, TYPE_ART);
                for (int n = 0; n < TYPES.length; n++) assert ui.rows[n].equals(labels.t(TYPES[n]));
            }
            view.types(c, 0, "000");
            assert "000".equals(ui.title);
            if ("en".equals(tag)) {
                view.birthday(c, "02-Dec-2026");
                assert c.bitmaps.equals(Arrays.asList("Input_small_image 0 64", "60203 10 80"));
                assert ui.centered.equals(Arrays.asList("02-Dec-2026 204 25", "( DD-MMM-YYYY ) 255 23"));
                assert ui.title.equals("Birthday") && ui.left.equals("OK") && ui.right.isEmpty();
                ui.centered.clear();
                view.birthday(c, "02-12-2026");
                assert ui.centered.equals(Arrays.asList("02-12-2026 204 25"));
            }
        }
        assert labels.t(null) == null && "unmapped".equals(labels.t("unmapped"));
        ui.artwork.language.blank = true;
        assert "Name:".equals(labels.t("Name:"));
        ui.artwork.language.fail = true;
        assert "Other".equals(labels.t("Other"));
        view.editor(c, "Zip code:", new SonyEditor("000", true), "Abc");
        assert "Abc".equals(ui.right) && "OK".equals(ui.left);
        System.out.println("PASS six LNG packs, field editors, picker, birthday, label fallbacks");
    }

    // Match NativeArtwork's LCD channel order and the capture's RGB565 expansion.
    private static int pixel(int rgba) {
        return 0xff000000 | (rgba >>> 3 & 31) * 255 / 31 << 16
                | (rgba >>> 10 & 63) * 255 / 63 << 8 | (rgba >>> 19 & 31) * 255 / 31;
    }

    private static int compare(Path assets, Path frames, int step, int id, int x, int y) throws Exception {
        OriginalIcon art = icon(assets, id);
        int[] pixels = art.copyArgb();
        OriginalPng lcd = OriginalPng.decode(Files.readAllBytes(frames.resolve("step-" + step + ".png")));
        assert lcd.width == 240 && lcd.height == 320;
        int[] screen = lcd.copyArgb();
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) != 255) continue;
            int at = (y + i / art.width) * lcd.width + x + i % art.width;
            assert pixel(pixels[i]) == screen[at] : "Step " + step + " icon " + id + " pixel " + i;
            count++;
        }
        assert count > 100;
        return count;
    }

    private static void lcd(Path assets, Path frames) throws Exception {
        if (!Files.isDirectory(frames)) {
            System.out.println("SKIP private LCDs absent");
            return;
        }
        int count = 0;
        int[][] editors = {{775, 60214}, {792, 60185}, {794, 60185}, {810, 60215}, {820, 60213},
                {826, 60196}, {832, 60196}, {838, 60196}, {844, 60196}, {850, 60196}, {856, 60196},
                {863, 60196}, {868, 60196}, {874, 60196}, {880, 60196}, {974, 60203}};
        for (int[] pair : editors) count += compare(assets, frames, pair[0], pair[1], 10, 80);
        for (int i = 0; i < TYPE_ART.length; i++) {
            count += compare(assets, frames, 796, TYPE_ART[i], 4, 68 + 31 * i);
            if (i > 0) count += compare(assets, frames, 804, TYPE_ART[i], 4, 68 + 31 * (i - 1));
        }
        count += compare(assets, frames, 775, 60323, 128, 76);
        count += compare(assets, frames, 776, 60318, 128, 76);
        count += compare(assets, frames, 794, 60314, 128, 76);
        count += compare(assets, frames, 844, 60314, 128, 76);
        System.out.println("PASS " + count + " opaque original icon pixels on retained LCDs");
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]);
        languages(assets);
        lcd(assets, Paths.get(args[1]));
    }
}
