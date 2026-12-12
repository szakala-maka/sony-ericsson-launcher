package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;

/** Drives the actual controller and editor with host-only I/O/renderer boundaries. */
public final class MessageSettingsLifecycleTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    private static void key(SonyMessagesApp app,int key){app.key(key,0,0);}
    private static void type(SonyMessagesApp app,String text){for(char ch:text.toCharArray())app.key(0,ch,0);}
    public static void main(String[] args)throws Exception {
        MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        SonyUi ui=new SonyUi(file.instance());SonyMessagesApp app=new SonyMessagesApp(ui);app.resume();
        Bundle compose=new Bundle();compose.putString("address","5554");compose.putString("body","Unfinished draft");
        check(app.open("Msg_WriteNew",compose),"native composer opens");app.save();
        eq("Unfinished draft",file.disk.get("draft.body"),"existing composer journal is preserved");
        check(app.open("Msg_Sett_SMS",null),"exact native SMS settings route opens without SMS permission");app.draw(null);
        eq("MENU_MSG_SMS_SETTINGS_TXT",ui.heading,"original Text message symbol is used");eq(2,ui.rows.size(),"only implemented SMS options are offered");
        key(app,SonyApp.LSK);key(app,SonyApp.DOWN);key(app,SonyApp.LSK);app.draw(null);
        check(ui.body.contains("Off"),"delivery toggle confirms Off");check(!new MessageSettings(file.instance()).reports(),"controller persists actual report choice");
        key(app,SonyApp.LSK);key(app,SonyApp.BACK);app.draw(null);eq(2,ui.rows.size(),"Back from report submenu returns to SMS settings");
        key(app,SonyApp.DOWN);key(app,SonyApp.LSK);key(app,SonyApp.DOWN);key(app,SonyApp.LSK);type(app,"+401234");
        Bundle editState=app.save();app.pause();app.destroy();
        SonyUi restoredUi=new SonyUi(file.instance());SonyMessagesApp restored=new SonyMessagesApp(restoredUi);restored.restore(editState);restored.resume();restored.draw(null);
        eq("+401234",restoredUi.editor,"unsaved settings editor survives lifecycle restore");eq("",new MessageSettings(file.instance()).serviceCentre(),"restore never saves settings implicitly");
        eq(0,MessageRepository.sends,"opening/settings/restoring never send");
        key(restored,SonyApp.LSK);eq("+401234",new MessageSettings(file.instance()).serviceCentre(),"explicit Save commits app SMSC");
        eq("5554",file.disk.get("draft.address"),"settings editor does not become message recipient journal");eq("Unfinished draft",file.disk.get("draft.body"),"settings editor does not replace message body journal");
        eq("Unfinished draft",restored.save().getBundle("body").getString("text"),"restored composer body remains separate from settings input");
        key(restored,SonyApp.LSK);key(restored,SonyApp.UP);key(restored,SonyApp.LSK);
        eq("",new MessageSettings(file.instance()).serviceCentre(),"explicit Network default clears only app override");
        check(restored.open("Msg_Sett_SMS_ServiceCentre",null),"connectivity service centre leaf opens");restored.draw(null);check(restoredUi.rows.get(0).contains("Network default"),"direct leaf offers explicit Network default");
        check(restored.open("Msg_Sett_MessageAlert",null),"shared duplicate alert ID opens same native controls");key(restored,SonyApp.DOWN);key(restored,SonyApp.LSK);
        check(!new MessageSettings(file.instance()).alerts(),"alert Off is persisted by controller");
        check(restored.open("Msg_Sett_VoiceMail",null),"original voicemail number setting opens");key(restored,SonyApp.DOWN);key(restored,SonyApp.LSK);type(restored,"*86");key(restored,SonyApp.LSK);
        eq("*86",new MessageSettings(file.instance()).voicemail(),"voicemail editor saves app access code");eq("",restoredUi.opened,"saving voicemail never opens dial or calls");
        check(restored.open("Msg_VoiceMail",null),"Check voicemail opens native page");key(restored,SonyApp.LSK);key(restored,SonyApp.RSK);MessageRepository.drain();
        eq("",restoredUi.opened,"Back immediately cancels pending voicemail navigation before host pause");
        restored.open("Msg_VoiceMail",null);key(restored,SonyApp.LSK);restored.pause();restored.resume();MessageRepository.drain();eq("",restoredUi.opened,"paused lookup cannot reopen Dial after resume");
        restored.open("Msg_VoiceMail",null);key(restored,SonyApp.LSK);MessageRepository.drain();
        eq("Dial",restoredUi.opened,"explicit Check voicemail opens native Dial");eq("*86",restoredUi.arguments.getString("number"),"saved app voicemail is actual Dial prefill");eq(0,MessageRepository.sends,"all settings, restore and voicemail paths perform zero sends");
        restoredUi.opened="";restored.open("Msg_VoiceMail",null);key(restored,SonyApp.LSK);restored.open("Msg_Sett_SMS",null);MessageRepository.drain();eq("",restoredUi.opened,"new route invalidates old voicemail lookup");
        check(!restored.open("Msg_Sett_MMS",null),"MMS is not claimed functional");check(!restored.open("Msg_Email_Settings",null),"email is not claimed functional");
        restored.destroy();
        System.out.println("Messages controller/lifecycle checks passed: "+checks+"; actual modem sends: 0");
    }
}
