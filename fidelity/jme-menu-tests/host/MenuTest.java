package dev.k770.nativeui.jme;

import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileInputStream;
import java.lang.reflect.Field;
import javax.imageio.ImageIO;

public final class MenuTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void press(SonyJmeApp menu, int... keys) {
        for (int key : keys) check(menu.key(key, 0, 0), "unhandled " + key);
    }

    private static void state(SonyJmeApp menu, int row, int page, int option) {
        Bundle saved = menu.save();
        check(saved.getInt("selected") == row && saved.getInt("page") == page
                && saved.getInt("option") == option, "expected row/page/option " + row + "/" + page + "/" + option);
    }

    private static void routes(String entry, String... ids) {
        SonyUi ui = new SonyUi();
        SonyJmeApp menu = new SonyJmeApp(ui);
        check("jme".equals(menu.appId()) && !menu.open("Unknown", null), "identity");
        Bundle returning = new Bundle();
        returning.putBoolean("android-return", true);
        check(menu.open(entry, returning), "return");
        state(menu, ids.length == 3 ? 2 : 0, 0, 0);
        menu.open(entry, null);
        press(menu, UP);
        state(menu, ids.length - 1, 0, 0);
        press(menu, DOWN);
        for (int i = 0; i < ids.length; i++) {
            state(menu, i, 0, 0);
            press(menu, RSK, SELECT);
            state(menu, i, 2, 0);
            press(menu, BACK, DOWN, LSK);
            state(menu, i, 2, 1);
            Bundle saved = menu.save();
            menu = new SonyJmeApp(ui);
            menu.restore(saved);
            state(menu, i, 2, 1);
            press(menu, RSK, BACK);
            state(menu, i, 0, 0);
            saved = menu.save();
            menu.open("Games", null);
            menu.restore(saved);
            state(menu, i, 0, 0);
            menu.key(SELECT, 0, 1);
            menu.key(LSK, 0, 2);
            check(ui.activity.launches + ui.drawers == i && ui.exits == 0, "unexpected launch or exit");
            press(menu, i == 1 ? LSK : SELECT);
            check(ui.activity.launches + ui.drawers == i + 1, "one dispatch");
            if (ids[i] == null) check(ui.drawers == 1, "Android apps");
            else check(ui.activity.last.target == JmeActivity.class
                    && ids[i].equals(ui.activity.last.suite), "wrong suite");
            press(menu, DOWN);
        }
        press(menu, BACK);
        check(ui.exits == 1, "exit");
        Bundle bad = menu.save();
        bad.putInt("selected", ids.length);
        bad.putInt("page", 20);
        menu.restore(bad);
        state(menu, 0, 0, 0);
    }

    private static void match(BufferedImage icon, BufferedImage frame, int x, int y, boolean bank) {
        long error = 0;
        int samples = 0;
        for (int j = 0; j < icon.getHeight(); j++) {
            for (int i = 0; i < icon.getWidth(); i++) {
                int pixel = icon.getRGB(i, j);
                if ((pixel >>> 24) < (bank ? 235 : 255)) continue;
                int actual = frame.getRGB(x + i, y + j);
                for (int shift = 0; shift <= 16; shift += 8) {
                    int component = (pixel >>> (bank ? 16 - shift : shift)) & 255;
                    error += Math.abs(component - ((actual >>> shift) & 255));
                    samples++;
                }
            }
        }
        check(samples > 300 && error < 4L * samples, "icon mismatch at " + x + "," + y);
        System.out.printf("(%d,%d) mean absolute channel error %.2f%n", x, y, error / (double)samples);
    }

    public static void main(String[] args) throws Exception {
        routes("Games", "fotoquest", "solitaire");
        routes("Applications", "facewarp", "photomate", null);
        System.out.println("Routes, wraps, More, restore, return, repeat guard and Back passed");
        Field suites = SonyJmeApp.class.getDeclaredField("SUITES");
        suites.setAccessible(true);
        ImageIO.setUseCache(false);
        File artifacts = new File(args[1]);
        BufferedImage apps = ImageIO.read(new File(artifacts, "native-offline-final/second/05-application-list.png"));
        BufferedImage games = ImageIO.read(new File(artifacts, "native-offline-fotoquest/first/07-games-list.png"));
        File bank = new File(artifacts, "android-launcher/resource-linker/linked-v2/icons");
        match(ImageIO.read(new File(bank, "58934.png")), apps, 4, 68, true);
        match(ImageIO.read(new File(bank, "59910.png")), games, 4, 99, true);
        SuiteListing[] entries = (SuiteListing[])suites.get(null);
        for (int i = 0; i < entries.length; i++) {
            SuiteListing item = entries[i];
            BufferedImage frame = i < 2 ? apps : games;
            int y = i % 2 == 0 ? 103 : 134;
            File jar = new File(args[0], item.id + "/suite.jar");
            boolean[] found = {false};
            String info = item.read(new FileInputStream(jar), png -> {
                BufferedImage image = ImageIO.read(png);
                found[0] = image != null && image.getWidth() == 16 && image.getHeight() == 16;
                if (found[0]) match(image, frame, 31, y, false);
            });
            check(found[0] && info.startsWith(item.name + "\nVersion ") && !info.contains("null")
                    && info.contains("MIDP-") && info.contains("CLDC-"), item.id);
            System.out.println("16x16 icon and " + info.replace('\n', ' '));
        }
    }
}
