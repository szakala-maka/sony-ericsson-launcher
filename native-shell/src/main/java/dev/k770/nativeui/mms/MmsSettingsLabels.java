package dev.k770.nativeui.mms;

import dev.k770.nativeui.SonyUi;
import java.io.IOException;

/** Original picture-message settings and shared softkeys, keyed by exact English text. */
final class MmsSettingsLabels {
    private MmsSettingsLabels() {}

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
            case "Settings": return 3663;
            case "Picture message": return 3659;
            case "Text message": return 3664;
            case "Validity period": return 4928;
            case "1 hour": return 4923;
            case "12 hours": return 4925;
            case "1 day": return 4922;
            case "1 week": return 4924;
            case "Network maximum": return 4927;
            case "Read report": return 3951;
            case "Delivery report": return 4455;
            case "Request reply": return 6700;
            case "On": return 4709;

            case "Auto download": return 3858;
            case "Always": return 3853;
            case "Ask in roaming": return 3854;
            case "Not in roaming": return 3856;
            case "Always ask": return 3852;
            case "Off": return 3857;
            case "Accept messages": return 3846;
            case "Advertisements": return 3908;
            case "Anonymous": return 3909;
            case "None": return 445;

            case "Signature": return 4883;
            case "New signature": return 4862;
            case "No signature": return 4876;
            case "My signature": return 4874;
            case "Edit signature": return 4871;
            case "Delete signature": return 4869;
            case "Delete signature?": return 4870;
            case "Preview": return 4884;
            case "Signature saved": return 4878;
            case "Creation mode": return 3876;
            case "Unlimited": return 3872;
            case "Alert": return 3878;
            case "Limited": return 3875;
            case "Picture scaling": return 3959;
            case "640 x 480": return 3953;
            case "320 x 240": return 3955;
            case "160 x 120": return 3957;
            case "MMS profile": return 3928;
            case "New profile": return 3923;
            case "Profile name:": return 3927;
            case "Message server": return 3978;
            case "Internet profile": return 3987;
            case "Not set": return 6716;

            case "Add": return 2158;
            case "Back": return 2976;
            case "Cancel": return 2166;
            case "Continue": return 2169;
            case "Delete": return 2193;
            case "Done": return 2194;
            case "Edit": return 2196;
            case "Info": return 2209;
            case "Mark": return 2222;
            case "More": return 2232;
            case "No": return 2238;
            case "OK": return 2243;
            case "Save": return 2264;
            case "Save changes?": return 4781;
            case "Saved": return 7008;
            case "Select": return 2270;
            case "Stop": return 2279;
            case "Unmark": return 2283;
            case "Yes": return 2291;
            default: return -1;
        }
    }
}
