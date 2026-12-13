package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** K770 voice control menus, recording prompts and shared softkeys. */
final class CommandLabels {
    private CommandLabels() {}

    static String text(SonyUi ui, String english) {
        if (english == null || ui == null) return english;
        int id = slot(english);
        if (id < 0) return english;
        try {
            String value = ui.artwork.language.slot(id);
            return value == null || value.trim().isEmpty() ? english : value;
        } catch (IOException | RuntimeException unavailable) {
            return english;
        }
    }

    private static int slot(String key) {
        switch (key) {
            // Accept the original line breaks and single-line versions of these prompts.
            case "Control functions\nthat allow you to\ne.g. answer and\nmake calls by using\nyour "
                    + "voice.":
            case "Control functions that allow you to e.g. answer and make calls by using your "
                    + "voice.": return 3805;
            case "Voice control": return 3806;
            case "Select On to\nhear the name\nof the caller\nwhen the phone\nrings, if you have\nsaved a "
                    + "voice\ncommand for\nthat caller.":
            case "Select On to hear the name of the caller when the phone rings, if you have saved a "
                    + "voice command for that caller.": return 7897;
            case "Play caller name": return 7898;
            case "Delete voice": return 7899;
            case "Delete\nvoice command?":
            case "Delete voice command?": return 7900;
            case "Edit environments": return 7901;
            case "Edit names": return 7902;
            case "Edit commands": return 7903;
            case "No voice\ncommands\nto delete":
            case "No voice commands to delete": return 7904;
            case "Erase all":
            case "Delete all": return 7905;
            case "Delete all voice\ncommands":
            case "Delete all voice commands": return 7906;
            case "First record some commands": return 7907;
            case "Record now?": return 7908;
            case "Magic word\nactivated":
            case "Magic word activated": return 7909;
            case "Magic word tip": return 7910;
            case "Magic word\ndeactivated":
            case "Magic word deactivated": return 7911;
            case "Now select in which\nenvironments to use\nmagic word":
            case "Now select in which environments to use magic word": return 7912;
            case "You can activate\nvoice control\nby saying a word\nor phrase instead\nof pressing "
                    + "and\nholding the\nvolume button\nwhen using certain\naccessories.\nSelect "
                    + "which\naccessories you\nwant to use\nwith your magic\nword by marking\nthe "
                    + "checkboxes,\nand confirm.":
            case "You can activate voice control by saying a word or phrase instead of pressing and "
                    + "holding the volume button when using certain accessories. Select which accessories "
                    + "you want to use with your magic word by marking the checkboxes, and confirm.": return 7913;
            case "Select a long and\nunusual word or\nphrase":
            case "Select a long and unusual word or phrase": return 7914;
            case "Magic word": return 7915;
            case "Standby time\nwill be reduced.\nMagic word\nconsumes extra\nbattery power.":
            case "Standby time will be reduced. Magic word consumes extra battery power.": return 7916;
            case "Edit magic word": return 7917;
            case "New voice": return 7918;
            case "No commands\nrecorded":
            case "No commands recorded": return 7919;
            case "No environment\nselected":
            case "No environment selected": return 7921;
            case "No environments\nselected":
            case "No environments selected": return 7922;
            case "No magic word\nrecorded":
            case "No magic word recorded": return 7923;
            case "Deactivate\nmagic word?":
            case "Deactivate magic word?": return 7924;
            case "No match,\ntry again":
            case "No match, try again": return 7926;
            case "Bluetooth h-free": return 7927;
            case "Car handsfree": return 7928;
            case "Port. handsfree": return 7929;
            case "Speakerphone": return 7930;
            case "Play": return 7931;
            case "Play voice": return 7932;
            case "Listen to your\nrecording":
            case "Listen to your recording": return 7933;
            case "Is it OK?": return 7934;
            case "Replace": return 7935;
            case "Replace voice\ncommand?":
            case "Replace voice command?": return 7936;
            case "Replace voice": return 7937;
            case "Commands exist": return 7938;
            case "Replace?": return 7939;
            case "Magic word\ncommand exists":
            case "Magic word command exists": return 7940;
            case "After the tone,\nsay: ANSWER.":
            case "After the tone, say: ANSWER.": return 7942;
            case "After the tone,\nsay: BUSY.":
            case "After the tone, say: BUSY.": return 7943;
            case "After the tone, say your magic word": return 7944;
            case "Speak now":
            case "Please say the name after the tone": return 7945;
            case "Not activated": return 7947;
            case "Voice dialling\nnot activated":
            case "Voice dialling not activated": return 7948;
            case "Enter settings?": return 7949;
            case "Please wait\nfor the tone":
            case "Please wait for the tone": return 7950;
            case "Please make\nyour recording\nshorter":
            case "Please make your recording shorter": return 7951;
            case "Please speak\nmore quietly":
            case "Please speak more quietly": return 7952;
            case "Please record\nin a quieter\nenvironment":
            case "Please record in a quieter environment": return 7953;
            case "Please speak\nlouder":
            case "Please speak louder": return 7954;
            case "Voice commands": return 7955;
            case "Now record the\ntwo commands\nfor voice\nanswering":
            case "Now record the two commands for voice answering": return 7956;
            case "Deactivate": return 7957;
            case "Activate": return 7958;
            case "Voice answer\nactivated":
            case "Voice answer activated": return 7959;
            case "Answer": return 7960;
            case "Busy": return 7961;
            case "Voice answer\ndeactivated":
            case "Voice answer deactivated": return 7962;
            case "Now select in\nwhich\nenvironments\nto use voice\nanswering":
            case "Now select in which environments to use voice answering": return 7963;
            case "Select Activate to\nbe able to answer\nand reject calls\nwith your voice\nwhen using "
                    + "a\nhandsfree kit.":
            case "Select Activate to be able to answer and reject calls with your voice when using a "
                    + "handsfree kit.": return 7964;
            case "This ringtone cannot be used with voice answer. Select a ringtone in midi or wav "
                    + "format instead.": return 7965;
            case "Deactivate\nvoice answer?":
            case "Deactivate voice answer?": return 7966;
            case "Voice answering":
            case "Voice answer": return 7967;
            case "Voice dialling\nactivated":
            case "Voice dialling activated": return 7968;
            case "Voice dialling\ndeactivated":
            case "Voice dialling deactivated": return 7969;
            case "Voice dialling": return 7970;
            case "Select Activate to\nbe able to make a\ncall by saying a\nname.":
            case "Select Activate to be able to make a call by saying a name.": return 7971;
            case "Record": return 7972;
            case "Voice command\ndeleted":
            case "Voice command deleted": return 7974;
            case "Number already\nhas a\nvoice command":
            case "Number already has a voice command": return 7975;
            case "No more space\nleft for voice\ncommands":
            case "No more space left for voice commands": return 7976;
            case "If you use an accessory, please use the same accessory now to record your voice "
                    + "commands.": return 7977;
            case "Voice command\nsaved":
            case "Voice command saved": return 7978;

            // Contacts, sound recorder and shared actions.
            case "Calling": return 617;
            case "Add": return 2158;
            case "Call": return 2161;
            case "Cancel": return 2166;
            case "Continue": return 2169;
            case "Delete": return 2193;
            case "Done": return 2194;
            case "Edit": return 2196;
            case "Help": return 2204;
            case "Info": return 2209;
            case "Mark": return 2222;
            case "More": return 2232;
            case "No": return 2238;
            case "Off": return 2242;
            case "OK": return 2243;
            case "On": return 2244;
            case "Please wait": return 2250;
            case "Recording": return 2253;
            case "Save": return 2264;
            case "Select": return 2270;
            case "Stop": return 2279;
            case "Unmark": return 2283;
            case "View": return 2288;
            case "Yes": return 2291;
            case "Contacts": return 2379;
            case "Number must be added before voice command can be recorded":
            case "Number must be added before voice command can be recorded ": return 2381;
            case "Delete?": return 2392;
            case "Find": return 2451;
            case "New contact": return 2542;
            case "No matches": return 2558;
            case "not recorded": return 2706;
            case "recorded": return 2707;
            case "Voice command": return 2708;
            case "Voice command:": return 2709;
            case "Voice commands:": return 2710;
            case "Phone number": return 2731;
            case "Back": return 2976;
            case "Options": return 3684;
            case "Operation failed": return 4031;
            case "Confirm": return 5634;
            case "Try again": return 5952;
            case "Record again":
            case "Record new": return 6977;
            default: return -1;
        }
    }
}
