package dev.k770.nativeui.phone;

import java.util.Locale;

/** Platform-free telephone input rules. Opening a URI never authorizes a call. */
public final class PhoneLogic {
    private PhoneLogic() {}
    public static String dialable(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch >= '0' && ch <= '9' || ch == '*' || ch == '#' || ch == '+' && out.length() == 0
                    || ch == ',' || ch == ';') out.append(ch);
            else if (ch == 'p' || ch == 'P') out.append(',');
            else if (ch == 'w' || ch == 'W') out.append(';');
            else if (!Character.isWhitespace(ch) && "()-./".indexOf(ch) < 0) return "";
        }
        if (out.length() > 128) return "";
        return out.toString();
    }
    public static boolean hasNumber(String value) {
        if(value==null)return false;
        for (int i = 0; i < value.length(); i++) if (Character.isDigit(value.charAt(i))) return true;
        return false;
    }
    public static boolean serviceCode(String number) { return number.indexOf('*') >= 0 || number.indexOf('#') >= 0; }
    public static String duration(long seconds) {
        seconds = Math.max(0, seconds);
        return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }
    public static String callType(int type) {
        switch (type) { case 1:return "Answered"; case 2:return "Dialled"; case 3:return "Missed calls";
            case 4:return "Voicemail"; case 5:return "Rejected"; case 6:return "Blocked"; default:return "Calls"; }
    }
}
