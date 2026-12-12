package dev.k770.nativeui.sounds;

import android.view.KeyEvent;
import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.Sequence;

/** Runs without an Android runtime. Android key codes are compile-time constants. */
public final class SoundsHostTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        File root = new File(args[0]);
        String[] assets = root.list();
        check(assets != null, "Missing sound directory");
        Set<String> audio = new HashSet<>(Arrays.asList(assets));
        check(audio.remove("provenance.json") && audio.size() == 55, "Unexpected pack");
        int midi = 0;
        Set<String> labels = new HashSet<>();
        for (String file : audio) {
            check(SoundCatalog.mime(file).startsWith("audio/"), file);
            check(labels.add(SoundCatalog.label(file)), "Duplicate label " + file);
            if (file.endsWith(".mid")) {
                Sequence sequence = MidiSystem.getSequence(new File(root, file));
                check(sequence.getTickLength() > 0 && sequence.getTracks().length > 0, file);
                midi++;
            }
        }
        check(midi == 2, "Both MIDI files must be parsed");
        check(SoundCatalog.route("Msg_Sett_MessageAlert") == null, "Messages owns its own alert");
        check(SoundCatalog.route("Settings_Sounds_RingVolume_Id") == null, "Keep Android ring volume");
        check(SoundCatalog.route("Settings_Sounds_SetRingSignal_Id") == SoundCatalog.RING, "Ringtone");
        check(SoundCatalog.route("Settings_Sounds_SetMessageAlert_Id") == SoundCatalog.ALERT, "Alert");
        check(SoundCatalog.route("Settings_KeySound_Id") == SoundCatalog.KEYS, "Key sound");
        for (SoundCatalog menu : SoundCatalog.values()) {
            List<String> files = menu.files(assets);
            check(files.size() == new HashSet<>(files).size(), "Duplicate entries " + menu);
            if (menu == SoundCatalog.KEYS) {
                check(files.get(0).isEmpty(), "Off by default");
                check(files.get(1).equals("messageclick.3gp"), "Key click");
                check(audio.containsAll(files.subList(1, files.size())), "Missing key assets");
            } else {
                check(new HashSet<>(files).equals(audio), "Incomplete picker " + menu);
            }
        }
        check(SoundCatalog.RING.files(assets).get(0).equals("Sony Ericsson.mid"), "First ringtone");
        for (int i = 1; i <= 6; i++)
            check(SoundCatalog.ALERT.files(assets).get(i - 1).equals("messagealert" + i + ".3gp"), "Alert " + i);
        for (int code : new int[]{KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_7,
                KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4}) {
            check(SonySoundsApp.feedbackKey(code, false, KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_F4), "Key " + code);
        }
        for (int code : new int[]{KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_VOLUME_MUTE,
                KeyEvent.KEYCODE_UNKNOWN}) {
            check(!SonySoundsApp.feedbackKey(code, true, code, code), "System key " + code);
        }
        check(!SonySoundsApp.feedbackKey(KeyEvent.KEYCODE_MEDIA_PLAY, false, 0, 0), "Unmapped media");
        check(SonySoundsApp.feedbackKey(KeyEvent.KEYCODE_A, true, 0, 0), "Typing");
        System.out.println("PASS: sound menus, 55 unique labels, two MIDI sequences, routes and key filters");
    }
}
