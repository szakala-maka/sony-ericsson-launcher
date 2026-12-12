package dev.k770.nativeui.sounds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Stable asset names are the saved values. Row positions change between the three menus. */
enum SoundCatalog {
    KEYS("Settings_KeySound_Id", "MENU_KEYSOUND_TXT",
            "", "messageclick.3gp", "discreet.3gp", "camerafocus.3gp", "notification.3gp"),
    ALERT("Settings_Sounds_SetMessageAlert_Id", "MENU_MESSAGE_ALERT_TXT",
            "messagealert1.3gp", "messagealert2.3gp", "messagealert3.3gp", "messagealert4.3gp",
            "messagealert5.3gp", "messagealert6.3gp", "notification.3gp", "discreet.3gp"),
    RING("Settings_Sounds_SetRingSignal_Id", "MENU_RING_SIGNALS_TXT",
            "Sony Ericsson.mid", "MusicDJ demo.mid", "Wonderful alarm.m4a",
            "STARTUP_SOUND_SEMC.mp3", "phoneopen1.3gp", "phoneopen2.3gp", "phoneopen3.3gp");

    static final String DIRECTORY = "sony/sounds/";
    final String entry, title;
    final List<String> favorites;

    SoundCatalog(String entry, String title, String... names) {
        this.entry = entry;
        this.title = title;
        favorites = Collections.unmodifiableList(Arrays.asList(names));
    }

    static SoundCatalog route(String entry) {
        for (SoundCatalog menu : values()) if (menu.entry.equals(entry)) return menu;
        return null;
    }

    List<String> files(String[] assets) {
        List<String> result = new ArrayList<>(favorites);
        if (this != KEYS) {
            List<String> rest = new ArrayList<>();
            for (String file : assets) {
                if (mime(file) != null && !result.contains(file)) rest.add(file);
            }
            Collections.sort(rest, String.CASE_INSENSITIVE_ORDER);
            result.addAll(rest);
        }
        return result;
    }

    static String mime(String file) {
        switch (file.substring(file.lastIndexOf('.') + 1)) {
            case "3gp": return "audio/3gpp";
            case "amr": return "audio/amr";
            case "mid": return "audio/midi";
            case "mp3": return "audio/mpeg";
            case "m4a": return "audio/mp4";
            default: return null;
        }
    }

    static String label(String file) {
        if (file.isEmpty()) return "Off";
        if ("STARTUP_SOUND_SEMC.mp3".equals(file)) return "Startup";
        String stem = file.substring(0, file.lastIndexOf('.'));
        if (stem.contains(" ")) return stem;
        stem = stem.replace("messagealert", "message alert").replace("messageclick", "message click")
                .replace("phoneopen", "phone open").replace("camerashutter", "shutter").replace("camera", "camera ")
                .replace("bestpic", "BestPic").replace("battery", " battery")
                .replace("_rer", " (RER)").replace("prevideoring", "pre-video ring")
                .replace("buddy", "buddy ").replace("sport", "sport ").replace("ptt", "PTT ")
                .replace("floor", "floor ").replace("speaknow", "speak now")
                .replace("retrysuccess", "retry success").replaceAll("([1-6])", " $1");
        return Character.toUpperCase(stem.charAt(0)) + stem.substring(1);
    }
}
