package dev.k770.nativeui.status;

import android.content.Context;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Bundle;
import android.os.StatFs;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalMenu;
import dev.k770.nativeui.OriginalSymbolTable;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;
import static android.net.NetworkCapabilities.*;
import java.nio.file.*;
import java.util.*;

public final class StatusHostTest {
    private static int checks;
    private static void check(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }
    private static void press(SonyStatusApp app, int... keys) {
        for (int key : keys) check(app.key(key, 0, 0), "Unconsumed key " + key);
    }

    public static void main(String[] args) throws Exception {
        Path sony = Paths.get(args[0]);
        String entry = "Settings_Status_Id";
        OriginalMenu menu = OriginalMenu.parse(Files.readAllBytes(sony.resolve("fs/tpa/preset/system/menu/menu.ml")));
        check(menu.elementsById(entry).size() == 1, "unique original entry");
        check("MENU_PHONE_STATUS_TXT".equals(menu.elementsById(entry).get(0).labels().get(0).textId()), "title symbol");
        SonyUi ui = new SonyUi();
        Path languages = sony.resolve("fs/tpa/preset/system/language");
        ui.pack = OriginalLanguage.parse(Files.readAllBytes(languages.resolve("en.lng")));
        for (String tag : Arrays.asList("ar", "az", "ru", "tr", "uk")) {
            OriginalLanguage pack = OriginalLanguage.parse(Files.readAllBytes(languages.resolve(tag + ".lng")));
            for (int id : new int[]{3693, 6993, 6995, 6998, 7001, 7003})
                check(!pack.slot(id).text.isEmpty(), tag + " status slot " + id);
        }
        ui.symbols = new OriginalSymbolTable(Files.readAllBytes(sony.resolve("linked/text.tbl")), "MAIN");
        Canvas canvas = new Canvas();
        SonyStatusApp app = new SonyStatusApp(ui);
        check("status".equals(app.appId()), "app ID");
        check(!app.open(null, null) && !app.open("Settings_Battery_Id", null), "exact ID only");
        check(app.open(entry, null), "entry accepted");
        Context context = ui.activity;
        context.network.caps.transports.add(TRANSPORT_WIFI);
        app.resume();
        app.draw(canvas);
        check("Phone status".equals(ui.title) && "OK/More".equals(ui.softkeys), "heading and softkeys");
        check(canvas.fill && canvas.border && canvas.shadow, "panel geometry");
        check(ui.lines.equals(Arrays.asList("Profile: Normal", "Model: K770i", "Phone memory:", "15 MB free", "Battery: 72%")), "048 fixture");
        app.key(SELECT, 0, 1);
        check(ui.exits == 0, "ignore repeats");
        press(app, RSK);
        app.draw(canvas);
        check(ui.options.equals(Arrays.asList("Details", "Settings", "Refresh")) && ui.selection == 0, "More");
        press(app, LSK);
        app.draw(canvas);
        check("Details".equals(ui.title) && ui.lines.get(0).equals("Network: Wi-Fi"), "network detail");
        press(app, BACK, RSK, UP);
        context.battery.level = 1;
        context.battery.scale = 3;
        context.audio.mode = 1;
        press(app, SELECT);
        app.draw(canvas);
        check(ui.lines.contains("Battery: 33%") && ui.lines.contains("Profile: Vibrate"), "refresh and round");
        press(app, RSK, DOWN);
        Bundle state = app.save();
        check(state.size() == 3, "navigation fields only");
        app = new SonyStatusApp(ui);
        app.restore(state);
        context.audio.mode = 0;
        app.resume();
        app.draw(canvas);
        check(ui.selection == 1 && ui.lines.contains("Profile: Silent"), "restore and resample");
        press(app, SELECT);
        check(entry.equals(ui.opened) && ui.arguments.getBoolean("statusControls"), "settings handoff");
        check(!app.open(ui.opened, ui.arguments), "no routing loop");
        app.open(entry, null);
        app.resume();
        press(app, RSK, BACK);
        check(ui.exits == 0, "dismiss More");
        press(app, LSK);
        check(ui.exits == 1, "OK closes");
        context.battery.level = 4;
        check(AndroidStatus.read(context).percent == -1, "level exceeds scale");
        context.battery.scale = 0;
        check(AndroidStatus.read(context).percent == -1, "invalid scale");
        context.battery.scale = 4;
        check(AndroidStatus.read(context).percent == 100, "full");
        context.battery.level = 0;
        check(AndroidStatus.read(context).percent == 0, "empty");
        context.battery.present = false;
        check(AndroidStatus.read(context).percent == -1, "absent battery");
        context.network.caps.transports.add(TRANSPORT_VPN);
        check("VPN".equals(AndroidStatus.read(context).network), "VPN takes priority");
        context.network.caps = null;
        check(AndroidStatus.read(context).network == null, "unavailable capabilities");
        context.network.active = null;
        check("Offline".equals(AndroidStatus.read(context).network), "no default network");
        context.denied = true;
        AndroidStatus unavailable = AndroidStatus.read(context);
        check(unavailable.network == null && unavailable.profile == null && unavailable.percent == -1 &&
            unavailable.freeBytes == 15_000_000, "independent failures");
        StatFs.free = -1;
        Build.MODEL = null;
        app.restore(null);
        app.resume();
        app.draw(canvas);
        check(!ui.lines.contains("Battery: 0%") && ui.lines.contains("Not available"), "unknowns");
        Build.MODEL = String.join("", Collections.nCopies(300, "M"));
        context.denied = false;
        context.battery.present = true;
        app.resume();
        app.draw(canvas);
        check(ui.lines.size() == 9, "bound long model");
        for (int i = 0; i < 50; i++) app.key(DOWN, 0, 1);
        app.draw(canvas);
        check(ui.lines.get(8).equals("Battery: 0%"), "last wrapped line reachable");
        press(app, BACK);
        check(ui.exits == 2, "Back closes");
        System.out.println("PASS Phone status host checks: " + checks);
    }
}
