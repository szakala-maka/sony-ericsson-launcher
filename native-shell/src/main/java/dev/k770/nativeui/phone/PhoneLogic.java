package dev.k770.nativeui.phone;

import java.util.Locale;

/** Platform-free telephone input rules. Opening a URI never authorizes a call. */
public final class PhoneLogic {
    private PhoneLogic() {}
    private static final String[] GROUPS={"","","abc","def","ghi","jkl","mno","pqrs","tuv","wxyz"};

    // Row zero is New contact. Search forward once, wrapping through actual contacts only.
    static int jump(int row,int size,int unicode,java.util.function.IntFunction<String> nameAt){
        char key=Character.toLowerCase((char)unicode);
        String group=key>='2'&&key<='9'?GROUPS[key-'0']:"";
        for(int step=0;step<size;step++){
            int index=(row+step)%size;
            String name=nameAt.apply(index);
            if(name==null||name.isEmpty())continue;
            char initial=Character.toLowerCase(name.charAt(0));
            if(initial==key||group.indexOf(initial)>=0)return index+1;
        }
        return row;
    }

    // Keep provider order, with Android's super-primary first as the fallback.
    static int preferredIndex(long saved,int size,java.util.function.IntToLongFunction idAt){
        if(saved>=0)for(int i=0;i<size;i++)if(idAt.applyAsLong(i)==saved)return i;
        return size==0?-1:0;
    }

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
