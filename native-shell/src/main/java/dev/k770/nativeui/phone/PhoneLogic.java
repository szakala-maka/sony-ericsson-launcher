package dev.k770.nativeui.phone;

import java.util.Locale;

/** Platform-free telephone input rules. Opening a URI never authorizes a call. */
public final class PhoneLogic {
    private PhoneLogic() {}
    private static final String[] GROUPS={"","","abc","def","ghi","jkl","mno","pqrs","tuv","wxyz"};

    // Row zero is New contact. Search forward once, wrapping through actual contacts only.
    static int jump(int row,int size,int unicode,java.util.function.IntFunction<String> nameAt){
        for(int step=0;step<size;step++){
            int index=(row+step)%size;
            if(!initial(nameAt.apply(index),unicode).isEmpty())return index+1;
        }
        return row;
    }

    // A wrapping hit can land on the same row. A miss must never flash that row's initial.
    static String initial(String name,int unicode){
        if(name==null||name.isEmpty()||unicode<32)return "";
        int key=Character.toLowerCase(unicode),letter=Character.toLowerCase(name.codePointAt(0));
        if(letter!=key&&(key<'2'||key>'9'||GROUPS[key-'0'].indexOf(letter)<0))return "";
        return new String(Character.toChars(Character.toUpperCase(letter)));
    }

    // Only the displayed name and preferred number enter the recipient-free SMS body.
    static String contactText(String name,String number){
        String label=name==null?"":name.trim();
        String value=number==null?"":number.trim();
        if(value.isEmpty()||value.equals(label))return label;
        return label.isEmpty()?value:label+"\n"+value;
    }

    static int contactTop(int index,int selected){
        return 64+32*(index-Math.max(0,selected-5))+(index>selected?26:0);
    }

    static boolean speedDigit(int digit){return digit>=1&&digit<=9;}
    static int speedMove(int digit,int dx,int dy){
        int index=digit-1;
        return 1+(index%3+dx+3)%3+3*((index/3+dy+3)%3);
    }
    static String speedValue(String value){
        String number=dialable(value);
        return hasNumber(number)&&!serviceCode(number)?number:"";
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
