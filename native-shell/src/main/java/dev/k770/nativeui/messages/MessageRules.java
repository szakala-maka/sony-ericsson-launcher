package dev.k770.nativeui.messages;

/** Platform-free validation and multipart result reduction. */
public final class MessageRules {
    private MessageRules() {}
    public static String recipient(String input) {
        if (input == null) return null;
        String s=input.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "");
        if (s.length()<1 || s.length()>32) return null;
        int start=s.charAt(0)=='+' ? 1 : 0;
        if (start==s.length()) return null;
        for(int i=start;i<s.length();i++) if(s.charAt(i)<'0'||s.charAt(i)>'9') return null;
        return s;
    }
    public static boolean canSend(String address,String body) {
        if(recipient(address)==null||body==null||body.length()>4000)return false;
        for(int i=0;i<body.length();){int cp=body.codePointAt(i);if(!Character.isWhitespace(cp)&&!Character.isSpaceChar(cp))return true;i+=Character.charCount(cp);}
        return false;
    }
    /** 0 pending, 1 complete, -1 failed. A failed part always wins. */
    public static int aggregate(int[] parts) {
        if(parts==null||parts.length==0)return 0;
        boolean pending=false;
        for(int p:parts){if(p<0)return -1;if(p==0)pending=true;}
        return pending?0:1;
    }
    public static String sentError(int result,int radioError) {
        String s;
        switch(result) {
            case 1:s="Message failed";break;
            case 2:s="Radio is off";break;
            case 3:s="Invalid message data";break;
            case 4:s="No service";break;
            case 5:s="Message limit reached";break;
            case 6:s="Fixed dialing restriction";break;
            case 7:s="Short code not allowed";break;
            case 8:s="Short code blocked";break;
            case 9:s="Radio unavailable";break;
            case 10:s="Network rejected message";break;
            case 11:s="Invalid message arguments";break;
            case 12:s="SMS service unavailable";break;
            case 13:s="Not enough memory";break;
            case 14:s="Invalid message format";break;
            case 15:s="SMS system error";break;
            case 16:s="Modem error";break;
            case 17:s="Network error";break;
            case 19:s="Invalid message center";break;
            case 20:s="Sending is not allowed";break;
            case 22:s="SMS resources unavailable";break;
            case 32:s="Default SMS app unavailable";break;
            default:s="Message failed ("+result+")";
        }
        return radioError==0?s:s+"; radio "+radioError;
    }
}
