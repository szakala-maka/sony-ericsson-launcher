package dev.k770.nativeui.messages;

/** The raw resource name is stable across APK upgrades. Never persist row numbers. */
final class MessageTones {
    static final int DROPS=7, SILENT=8, DEFAULT=9, OFF=10, MORE=11;
    private static final String[] NAMES={"messageclick","messagealert1","messagealert2",
            "messagealert3","messagealert4","messagealert5","messagealert6","alarm_drops_message",
            "silent",""};
    private MessageTones(){}
    static String name(int row){
        if(row<0||row>DEFAULT)throw new IllegalArgumentException("Invalid message tone");
        return NAMES[row];
    }
    static int lookup(String name){
        for(int i=0;i<NAMES.length;i++)if(NAMES[i].equals(name))return i;
        return DEFAULT;
    }
    static String label(int row){
        switch(row){
            case 0:return "Click";
            case DROPS:return "Drops message";
            case SILENT:return "No sound";
            case DEFAULT:return "Android default";
            case OFF:return "Off";
            case MORE:return "More";
            default:return "Message alert "+row;
        }
    }
}
