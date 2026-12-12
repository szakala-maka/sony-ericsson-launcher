package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/** Actual composer controller with in-memory I/O boundaries; no Android/device/modem execution. */
public final class MessageComposeLifecycleTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    private static void key(SonyMessagesApp app,int key){app.key(key,0,0);}
    private static void type(SonyMessagesApp app,String text){for(char ch:text.toCharArray())app.key(0,ch,0);}
    public static void main(String[] args)throws Exception {
        MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        file.disk.put("draft.address","5554");file.disk.put("draft.body","Earlier unfinished SMS");file.disk.put("draft.id",-1L);
        SonyUi ui=new SonyUi(file.instance());SonyMessagesApp app=new SonyMessagesApp(ui);app.resume();
        Map<String,Object> before=new HashMap<>(file.disk);
        check(app.open("Msg_WriteNew",null),"local original leaf opens");app.draw(null);
        eq("popup",ui.profile,"Write new uses recovered shared popup renderer");
        eq("MENU_MSG_WRITE_NEW_MESSAGE_TXT",ui.heading,"chooser title uses original Write new symbol");
        eq(Arrays.asList("Text message","Picture msg","Voice message","Email"),ui.rows,"four observed choices retained in original order");
        check(Arrays.equals(new int[]{60504,60776,60847,60749},ui.icons),"chooser uses measured visible-equivalent original icon IDs");
        eq("Select",ui.left,"observed chooser LSK");eq("",ui.right,"no invented chooser RSK label");
        app.save();app.pause();app.resume();eq(before,file.disk,"opening/saving/pausing chooser does not touch previous SMS journal");
        eq(0,MessageRepository.archiveCalls,"opening chooser alone does not archive SMS");
        for(int choice=1;choice<4;choice++){
            app.open("Msg_WriteNew",null);for(int i=0;i<choice;i++)key(app,SonyApp.DOWN);key(app,SonyApp.LSK);app.draw(null);
            eq("message",ui.profile,"unsupported original choice has native explanation "+choice);
            check(ui.body.contains("not available"),"unsupported choice is explicit "+choice);
            eq(before,file.disk,"unsupported choice preserves previous journal "+choice);
            key(app,SonyApp.LSK);app.draw(null);eq("popup",ui.profile,"unavailable notice returns to chooser "+choice);eq(choice,ui.selected,"unavailable notice preserves selection "+choice);
        }
        key(app,SonyApp.LSK);Bundle unsupportedState=app.save();
        SonyUi restoredUi=new SonyUi(file.instance());SonyMessagesApp restored=new SonyMessagesApp(restoredUi);restored.restore(unsupportedState);restored.resume();restored.draw(null);
        eq("popup",restoredUi.profile,"restore from unavailable choice safely returns to chooser");eq(3,restoredUi.selected,"restore retains unsupported choice selection");eq(before,file.disk,"restoring chooser never overwrites SMS journal");
        key(restored,SonyApp.BACK);eq(1,restoredUi.exits,"Back closes local chooser");eq(before,file.disk,"canceling chooser preserves journal");
        restored.open("Msg_WriteNew",null);key(restored,SonyApp.LSK);restored.draw(null);
        eq("messageEditor",restoredUi.profile,"Text message enters recovered full body editor first");eq("",restoredUi.heading,"body has no invented title");eq("",restoredUi.editor,"new SMS body starts empty");
        eq("Continue",restoredUi.left,"body uses observed Continue LSK");eq("More",restoredUi.right,"body uses observed More RSK");
        check(restored.save().getBundle("body").getBoolean("sentenceCase"),"SMS opts into observed sentence-case multi-tap mode");check(restored.save().getBundle("body").getBoolean("hashSeparators"),"SMS opts into source-backed hash separator mode");
        eq(1,MessageRepository.archived.size(),"starting Text message archives previous journal only after explicit choice");eq("Earlier unfinished SMS",MessageRepository.archived.get(0).body,"previous unfinished body preserved separately");eq("5554",MessageRepository.archived.get(0).address,"previous unfinished recipient preserved separately");
        type(restored,"Local body");key(restored,SonyApp.LEFT);Bundle bodyState=restored.save();
        eq("",bodyState.getBundle("number").getString("text"),"local body entry does not require or reuse previous recipient");
        SonyUi bodyUi=new SonyUi(file.instance());SonyMessagesApp bodyApp=new SonyMessagesApp(bodyUi);bodyApp.restore(bodyState);bodyApp.resume();bodyApp.draw(null);
        eq("messageEditor",bodyUi.profile,"body lifecycle restore does not reopen type chooser");eq("Local body",bodyUi.editor,"body content survives restore");eq(9,bodyApp.save().getBundle("body").getInt("cursor"),"body cursor survives restore");eq(0,MessageRepository.sends,"type choice/body/restore never dispatch");
        key(bodyApp,SonyApp.LSK);bodyApp.draw(null);eq("list",bodyUi.profile,"Continue opens full Send to list");eq("Send to",bodyUi.heading,"observed recipient chooser title");eq(Arrays.asList("Enter phone no.","Contacts look-up"),bodyUi.rows,"observed recipient chooser choices");eq(1,bodyUi.selected,"Contacts look-up is selected by default as captured");eq("Select",bodyUi.left,"recipient chooser Select softkey");eq("",bodyUi.right,"recipient chooser has no invented right softkey label");
        key(bodyApp,SonyApp.LSK);bodyApp.draw(null);check(bodyUi.body.contains("not available"),"missing contacts picker is explicit");key(bodyApp,SonyApp.LSK);bodyApp.draw(null);eq(1,bodyUi.selected,"contacts notice returns to same recipient selection");
        Bundle recipientState=bodyApp.save();SonyUi recipientUi=new SonyUi(file.instance());SonyMessagesApp recipientApp=new SonyMessagesApp(recipientUi);recipientApp.restore(recipientState);recipientApp.resume();recipientApp.draw(null);eq("Send to",recipientUi.heading,"recipient chooser survives restore without sending");eq(1,recipientUi.selected,"recipient selection survives restore");eq("Local body",recipientApp.save().getBundle("body").getString("text"),"recipient chooser retains composed text");key(recipientApp,SonyApp.BACK);recipientApp.draw(null);eq("messageEditor",recipientUi.profile,"Back from recipient chooser returns to body review");
        key(bodyApp,SonyApp.UP);key(bodyApp,SonyApp.LSK);bodyApp.draw(null);eq("smallEditor",bodyUi.profile,"Enter phone no. uses observed small numeric input profile");eq("Phone number",bodyUi.heading,"observed numeric editor title");eq("Number:",bodyUi.body,"observed numeric editor field label");eq("OK",bodyUi.left,"numeric confirmation uses observed OK label");eq("More",bodyUi.right,"numeric editor uses observed More label");eq(60185,bodyUi.icons[0],"numeric entry uses recovered phone context icon");check(bodyApp.save().getBundle("number").getBoolean("numeric"),"recipient remains a numeric editor");eq(0,MessageRepository.sends,"Continue/contact lookup/numeric entry do not send");
        Bundle external=new Bundle();external.putString("body","External body only");bodyApp.open("Msg_WriteNew",external);bodyApp.draw(null);
        eq("messageEditor",bodyUi.profile,"external body-only prefill bypasses type chooser");eq("External body only",bodyUi.editor,"external text is actual editor prefill");eq("Local body",MessageRepository.archived.get(1).body,"external composer archives previous local body");
        Bundle externalState=bodyApp.save();eq("",externalState.getBundle("number").getString("text"),"missing external address stays empty");
        SonyUi externalUi=new SonyUi(file.instance());SonyMessagesApp externalApp=new SonyMessagesApp(externalUi);externalApp.restore(externalState);externalApp.resume();externalApp.draw(null);
        eq("messageEditor",externalUi.profile,"external composer restore remains in review editor");eq("External body only",externalUi.editor,"external body survives restore");
        Bundle recipientOnly=new Bundle();recipientOnly.putString("address","5556");externalApp.open("Msg_WriteNew",recipientOnly);externalApp.draw(null);
        eq("messageEditor",externalUi.profile,"recipient-only external prefill also starts in body editor");eq("",externalUi.editor,"recipient-only prefill has empty body");eq("5556",externalApp.save().getBundle("number").getString("text"),"external recipient retained for later review");
        externalApp.open("Msg_WriteNew",new Bundle());externalApp.draw(null);eq("popup",externalUi.profile,"empty arguments are local chooser navigation");
        MessageSettingsTest.Preferences modeFile=new MessageSettingsTest.Preferences();SonyUi modeUi=new SonyUi(modeFile.instance());SonyMessagesApp modeApp=new SonyMessagesApp(modeUi);modeApp.open("Msg_WriteNew",null);key(modeApp,SonyApp.LSK);
        modeApp.key(9,'2',0);eq("A",modeApp.save().getBundle("body").getString("text"),"physical first letter follows observed T9-Off sentence case");
        modeApp.key(18,'#',0);eq("A ",modeApp.save().getBundle("body").getString("text"),"one short physical # first inserts a space as observed");
        modeApp.key(9,'2',0);eq("A a",modeApp.save().getBundle("body").getString("text"),"next physical 2 after space is lowercase on the same line");
        modeApp.key(0,'#',0);eq("A a#",modeApp.save().getBundle("body").getString("text"),"literal physical-keyboard # remains actual content");
        Bundle legacyBody=new Bundle();legacyBody.putString("text","Legacy");legacyBody.putBoolean("numeric",false);Bundle legacyState=new Bundle();legacyState.putString("folder","Msg_WriteNew");legacyState.putString("page","BODY");legacyState.putBundle("body",legacyBody);modeApp.restore(legacyState);
        check(modeApp.save().getBundle("body").getBoolean("sentenceCase"),"legacy lifecycle data without mode flags retains SMS sentence profile");check(modeApp.save().getBundle("body").getBoolean("hashSeparators"),"legacy lifecycle data without mode flags retains SMS separator profile");
        eq(0,MessageRepository.sends,"all chooser/external/restore checks perform zero sends");
        app.destroy();restored.destroy();bodyApp.destroy();externalApp.destroy();recipientApp.destroy();modeApp.destroy();
        System.out.println("Messages chooser/body lifecycle checks passed: "+checks+"; actual modem sends: 0");
    }
}
