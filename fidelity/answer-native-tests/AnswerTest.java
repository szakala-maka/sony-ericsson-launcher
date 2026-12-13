package dev.k770.nativeui.answer;

import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Context;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.telecom.Call;
import android.telecom.TelecomManager;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalSymbolTable;
import dev.k770.nativeui.SonyUi;
import java.awt.Font;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.EnumSet;
import static dev.k770.nativeui.SonyApp.*;

public final class AnswerTest {
    private static final String MODE = "Settings_AnswerMode_Id", PLAY = "VoiceControl_CallerIdPlayBack_Id";
    private static final String NAME = "Zöe O’Neil";
    private final SonyUi ui = new SonyUi();
    private final Context context = ui.activity;
    private final SonyAnswerApp app = new SonyAnswerApp(ui);
    private final CallerAnnouncer announcer = new CallerAnnouncer(context);

    private void resources(Path sony) throws Exception {
        ui.font = Font.createFont(Font.TRUETYPE_FONT, sony.resolve(
                "fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        OriginalSymbolTable symbols = new OriginalSymbolTable(
                Files.readAllBytes(sony.resolve("linked/text.tbl")), "packaged MAIN text hashes");
        assert symbols.primaryId("MENU_ANSWERING_MODE_TXT") == 3495;
        assert symbols.primaryId("MENU_ANY_KEY_ANSWERING_TXT") == 3496;
        assert symbols.primaryId("MENU_AUTO_ANSWERING_TXT") == 3500;
        assert symbols.primaryId("VC_CALLER_ID_PLAYBACK_TXT") == 7898;
        assert symbols.primaryId("VC_CALLER_ID_PLAYBACK_HLP") == 7897;
        assert symbols.primaryId("GUI_ON_TXT") == 2244;
        assert symbols.primaryId("GUI_OFF_TXT") == 2242;
        assert symbols.primaryId("GUI_SELECT_SK") == 2270;
        for (String tag : new String[]{"ar", "az", "ru", "tr", "uk", "en"}) {
            ui.pack = OriginalLanguage.parse(Files.readAllBytes(
                    sony.resolve("fs/tpa/preset/system/language/" + tag + ".lng")));
            for (int id : new int[]{39, 3495, 3496, 3500, 7898, 2244, 2242, 2270})
                assert !ui.slot(id).trim().isEmpty() : tag + " " + id;
            assert app.open(MODE, null);
            app.draw(null);
            assert ui.title.equals(ui.slot(3495)) && ui.row == 0;
            assert Arrays.equals(ui.labels, new String[]{ui.slot(39), ui.slot(3496), ui.slot(3500)});
            assert Arrays.equals(ui.icons, new int[]{58914, 60983, 60983});
            if (tag.equals("en")) {
                assert ui.title.equals("Answering mode");
                assert Arrays.equals(ui.labels, new String[]{"Normal", "Any key", "Automatic"});
                assert ui.slot(2270).equals("Select");
            }
            assert app.open(PLAY, null);
            app.draw(null);
            assert ui.title.equals(ui.slot(7898)) && ui.row == 1;
            assert Arrays.equals(ui.labels, new String[]{ui.slot(2244), ui.slot(2242)});
            assert Arrays.equals(ui.icons, new int[]{60983, 58914});
            if (tag.equals("en")) {
                assert ui.title.equals("Play caller name");
                assert Arrays.equals(ui.labels, new String[]{"On", "Off"});
                assert ui.slot(7897).contains("saved a voice");
                assert String.join(" ", ui.notes).contains("offline voice");
            }
        }
        System.out.println("PASS MAIN symbols, labels and radio rows in six original LNG packs");
    }

    private void keys() throws Exception {
        assert "answer".equals(app.appId()) && !app.open(null, null) && !app.open("Settings", null);
        assert !SonyAnswerApp.anyKey(context) && !SonyAnswerApp.playName(context);
        app.open(MODE, null);
        app.key(DOWN, 0, 0);
        app.key(SELECT, 0, 1);
        app.draw(null);
        assert ui.row == 1 && ui.icons[0] == 58914 && ui.exits == 0;
        app.key(DOWN, 0, 0);
        app.draw(null);
        assert ui.row == 0;
        app.key(UP, 0, 0);
        app.key(BACK, 0, 0);
        assert ui.exits == 1 && context.prefs.values.isEmpty();
        app.open(MODE, null);
        app.key(DOWN, 0, 0);
        app.key(LSK, 0, 0);
        assert ui.exits == 2 && SonyAnswerApp.anyKey(context);
        app.open(MODE, null);
        app.draw(null);
        assert ui.row == 1 && ui.icons[1] == 58914;
        Bundle bad = app.save();
        bad.putInt("row", 2);
        app.restore(bad);
        app.draw(null);
        assert ui.row == 1;
        app.open(PLAY, null);
        app.key(UP, 0, 0);
        Bundle pending = app.save();
        app.key(RSK, 0, 0);
        assert !SonyAnswerApp.playName(context);
        SonyAnswerApp restored = new SonyAnswerApp(ui);
        restored.restore(pending);
        restored.draw(null);
        assert ui.title.equals("Play caller name") && ui.row == 0 && ui.icons[1] == 58914;
        restored.key(SELECT, 0, 0);
        assert SonyAnswerApp.playName(context) && SonyAnswerApp.anyKey(context);
        app.open(MODE, null);
        app.key(UP, 0, 0);
        app.key(SELECT, 0, 0);
        assert !SonyAnswerApp.anyKey(context) && SonyAnswerApp.playName(context);
        assert context.prefs.values.size() == 2;
        System.out.println("PASS explicit choices, Back, repeat, restore, isolated preferences");
    }

    private void blocked() {
        Call call = new Call();
        for (String rejected : new String[]{null, "", "   ", "Unknown", "Withheld", "Private number",
                "+1 (555) 0100", "Home 5", "Ada\u0661", "\uff11\uff12", "tel:123", "A\nB", "...", "a@b"})
            announcer.update(call, rejected);
        announcer.update(null, NAME);
        AudioManager audio = context.getSystemService(AudioManager.class);
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        KeyguardManager lock = context.getSystemService(KeyguardManager.class);
        TelecomManager telecom = context.getSystemService(TelecomManager.class);
        context.permission = -1; announcer.update(call, NAME); context.permission = 0;
        context.denied = true; announcer.update(call, NAME); context.denied = false;
        lock.device = true; announcer.update(call, NAME); lock.device = false;
        lock.keyguard = true; announcer.update(call, NAME); lock.keyguard = false;
        telecom.dialer = "other"; announcer.update(call, NAME); telecom.dialer = "test";
        audio.mode = 0; announcer.update(call, NAME);
        audio.mode = 1; announcer.update(call, NAME); audio.mode = AudioManager.RINGER_MODE_NORMAL;
        audio.muted = true; announcer.update(call, NAME); audio.muted = false;
        audio.volume = 0; announcer.update(call, NAME); audio.volume = 3;
        for (int filter : new int[]{0, 2, 3, 4}) {
            notifications.filter = filter;
            announcer.update(call, NAME);
        }
        notifications.filter = NotificationManager.INTERRUPTION_FILTER_ALL;
        for (Class<?> service : Arrays.asList(AudioManager.class, NotificationManager.class,
                KeyguardManager.class, TelecomManager.class)) {
            Object value = context.services.remove(service);
            announcer.update(call, NAME);
            context.services.put(service, value);
        }
        call.state = 4; announcer.update(call, NAME); call.state = Call.STATE_RINGING;
        call.details.handle = TelecomManager.PRESENTATION_RESTRICTED; announcer.update(call, NAME);
        call.details.handle = TelecomManager.PRESENTATION_ALLOWED;
        call.details.display = TelecomManager.PRESENTATION_RESTRICTED; announcer.update(call, NAME);
        call.details = null; announcer.update(call, NAME);
        assert TextToSpeech.instances == 0 && TextToSpeech.requests == 0;
        System.out.println("PASS opt-in, names, access, presentation, lock, DND and ringer gates");
    }

    private TextToSpeech pending(Object token) {
        int instances = TextToSpeech.instances;
        announcer.update(token, NAME);
        assert TextToSpeech.instances == instances + 1;
        return TextToSpeech.latest;
    }

    private void lifecycle() {
        TextToSpeech stale = pending(new Call());
        announcer.update(null, "");
        stale.init.onInit(0);
        assert stale.stopped && stale.released && Handler.timer == null;
        TextToSpeech failed = pending(new Call());
        failed.init.onInit(-1);
        assert failed.released;
        TextToSpeech net = pending(new Call());
        net.voice = Voice.CLOUD;
        net.voices = EnumSet.of(Voice.CLOUD, Voice.DOWNLOAD);
        net.init.onInit(0);
        assert net.released;
        TextToSpeech fallback = pending(new Call());
        fallback.voice = Voice.CLOUD;
        fallback.refuseSelection = true;
        fallback.init.onInit(0);
        assert fallback.released;
        TextToSpeech revoked = pending(new Call());
        context.permission = -1;
        revoked.init.onInit(0);
        context.permission = 0;
        assert revoked.released;
        Call restricted = new Call();
        TextToSpeech changed = pending(restricted);
        restricted.details.handle = TelecomManager.PRESENTATION_RESTRICTED;
        changed.init.onInit(0);
        assert changed.released && TextToSpeech.requests == 0;
        Call waiting = new Call();
        TextToSpeech lost = pending(waiting);
        announcer.update(waiting, "");
        lost.init.onInit(0);
        assert lost.released && TextToSpeech.requests == 0;
        TextToSpeech abandoned = pending(new Call());
        for (int i = 0; i < 50; i++) Handler.tick();
        abandoned.init.onInit(0);
        assert abandoned.released && TextToSpeech.requests == 0;

        Call first = new Call();
        announcer.update(first, "");
        TextToSpeech local = pending(first);
        announcer.update(first, NAME);
        local.voice = Voice.CLOUD;
        local.init.onInit(0);
        local.init.onInit(0);
        announcer.update(first, NAME);
        assert NAME.equals(local.request) && !local.stopped && TextToSpeech.requests == 1;
        KeyguardManager lock = context.getSystemService(KeyguardManager.class);
        lock.keyguard = true;
        Handler.tick();
        lock.keyguard = false;
        assert local.stopped && local.released;
        Call other = new Call();
        TextToSpeech next = pending(other);
        local.listener.onDone("caller");
        next.init.onInit(0);
        assert NAME.equals(next.request) && !next.stopped;
        announcer.update(other, "");
        assert next.stopped && next.released;
        int previous = TextToSpeech.instances;
        announcer.update(first, NAME);
        announcer.update(other, NAME);
        assert previous == TextToSpeech.instances && TextToSpeech.requests == 2;

        TextToSpeech playing = pending(new Call());
        playing.init.onInit(0);
        announcer.update(null, "");
        assert playing.stopped && playing.released;
        TextToSpeech complete = pending(new Call());
        complete.init.onInit(0);
        complete.listener.onDone("caller");
        assert complete.released && Handler.timer == null;
        TextToSpeech disabled = pending(new Call());
        disabled.init.onInit(0);
        app.open(PLAY, null);
        app.key(DOWN, 0, 0);
        app.key(SELECT, 0, 0);
        Handler.tick();
        assert disabled.stopped && !SonyAnswerApp.playName(context);
        app.open(PLAY, null);
        app.key(UP, 0, 0);
        app.key(SELECT, 0, 0);
        TextToSpeech delayed = pending(new Call());
        previous = TextToSpeech.instances;
        announcer.close();
        delayed.init.onInit(0);
        announcer.update(new Call(), NAME);
        assert delayed.released && delayed.request == null && Handler.timer == null;
        assert TextToSpeech.instances == previous && TextToSpeech.requests == 5;
        System.out.println("PASS silent double, offline selection, stale callbacks, cancellation and token identity");
    }

    public static void main(String[] args) throws Exception {
        AnswerTest test = new AnswerTest();
        test.resources(Paths.get(args[0]));
        test.announcer.update(new Call(), NAME);
        test.keys();
        test.blocked();
        test.lifecycle();
    }
}
