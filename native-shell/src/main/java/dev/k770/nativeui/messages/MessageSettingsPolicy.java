package dev.k770.nativeui.messages;

/** Original route identities and validation for app-local message settings. */
final class MessageSettingsPolicy {
    private MessageSettingsPolicy() {}
    static String labelSymbol(String entry) {
        if ("Msg_Sett_SMS".equals(entry) || "Msg_Sett_SMS_ServiceCentre".equals(entry)) return "MENU_MSG_SMS_SETTINGS_TXT";
        if ("Msg_Sett_Unified_DeliveryReport".equals(entry)) return "MSG_UI_DELIVERY_REPORT_TXT";
        if ("Msg_Sett_VoiceMail".equals(entry)) return "SMS_UI_VOICEMAIL_MENU_SET_VM_NO_TXT";
        // Both original declarations have this ID; their symbols resolve to the same label.
        if ("Msg_Sett_MessageAlert".equals(entry)) return "MENU_MESSAGE_ALERT_TXT";
        return null;
    }
    static boolean handles(String entry) { return labelSymbol(entry) != null; }
    /** null means SmsManager's network/default service centre, never a carrier write. */
    static String serviceCentre(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String number = MessageRules.recipient(value);
        if (number == null) throw new IllegalArgumentException("Enter one service centre phone number, or choose Network default.");
        return number;
    }
    /** Dial-only voicemail prefill permits common *86-style access codes, without URI/pause syntax. */
    static String voicemail(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        String number=value.trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "");
        if(number.length()>64)throw new IllegalArgumentException("Voicemail number is too long.");
        boolean digit=false;
        for(int i=0;i<number.length();i++) {
            char ch=number.charAt(i);
            if(ch>='0'&&ch<='9')digit=true;
            else if(ch!='*'&&ch!='#'&&!(ch=='+'&&i==0))throw new IllegalArgumentException("Enter one voicemail phone number or access code.");
        }
        if(!digit)throw new IllegalArgumentException("Enter one voicemail phone number or access code.");
        return number;
    }
    static String voicemailToDial(String override, String simNumber) {
        String stored=voicemail(override);
        if(stored!=null)return stored;
        try { String sim=voicemail(simNumber); return sim==null?"":sim; }
        catch(IllegalArgumentException ignored) { return ""; }
    }
}
