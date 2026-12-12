package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.util.Arrays;

/** Real controller with a spy repository. Explicit sends below reach only the in-memory spy. */
public final class MessageSendReviewTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    private static void key(SonyMessagesApp app,int key){app.key(key,0,0);}
    private static final class Fixture {
        final MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        final SonyUi ui=new SonyUi(file.instance());final SonyMessagesApp app=new SonyMessagesApp(ui);
        Fixture(){app.resume();Bundle args=new Bundle();args.putString("address","5554");args.putString("body","Review body");app.open("Msg_WriteNew",args);}
        void review(){key(app,SonyApp.LSK);key(app,SonyApp.UP);key(app,SonyApp.LSK);key(app,SonyApp.LSK);}
    }
    public static void main(String[] args)throws Exception {
        Fixture f=new Fixture();key(f.app,SonyApp.RSK);f.app.draw(null);
        eq("messageMore",f.ui.profile,"body More uses source overlay renderer over actual body");eq("Review body",f.ui.editor,"More keeps the existing body underlay");
        eq(Arrays.asList("Add symbol","Add item","To picture msg","Writing options","Copy & paste","Info"),f.ui.rows,"six T9-Off choices match captured menu; no Spell word or invented save row");eq("Select",f.ui.left,"source More Select softkey");eq("",f.ui.right,"no invented More right label");
        for(int i=0;i<6;i++)key(f.app,SonyApp.DOWN);f.app.draw(null);eq(0,f.ui.selected,"six Down keys wrap as observed in firmware");
        key(f.app,SonyApp.DOWN);key(f.app,SonyApp.LSK);f.app.draw(null);
        eq("Templates",f.ui.rows.get(4),"Add item includes Templates");key(f.app,SonyApp.LSK);f.app.draw(null);
        check(f.ui.body.contains("not available"),"unsupported EMS action is explicit");key(f.app,SonyApp.LSK);key(f.app,SonyApp.BACK);f.app.draw(null);eq(1,f.ui.selected,"nested menu retains selection");key(f.app,SonyApp.BACK);f.app.draw(null);eq("messageEditor",f.ui.profile,"Back closes More without changing body");
        Fixture sig=new Fixture();
        sig.ui.signature=" signed";
        for(int k:new int[]{SonyApp.RSK,SonyApp.DOWN,SonyApp.LSK,SonyApp.UP,SonyApp.UP,SonyApp.LSK})key(sig.app,k);
        eq("BODY_INSERT",sig.app.save().getString("page"),"template picker");
        sig.app.key(SonyApp.SELECT,0,1);
        eq("Review body",sig.app.save().getBundle("body").getString("text"),"held insert ignored");
        key(sig.app,SonyApp.LSK);
        eq("Review body signed",sig.app.save().getBundle("body").getString("text"),"signature inserted exactly once");
        Fixture star=new Fixture();
        star.app.key(17,'*',0);star.app.key(17,'*',0);star.app.key(9,'2',0);star.app.key(10,'3',0);
        eq("Review bodyAD",star.app.save().getBundle("body").getString("text"),"star uppercase lock");
        star.app.key(17,'*',0);star.app.key(9,'2',0);
        eq("Review bodyADa",star.app.save().getBundle("body").getString("text"),"star lowercase");
        Fixture convert=new Fixture();
        key(convert.app,SonyApp.RSK);key(convert.app,SonyApp.DOWN);key(convert.app,SonyApp.DOWN);
        convert.app.key(SonyApp.SELECT,0,1);
        check(!"MmsCompose".equals(convert.ui.opened),"held key cannot create an MMS draft");
        key(convert.app,SonyApp.SELECT);
        eq("MmsCompose",convert.ui.opened,"To picture msg opens the MMS composer");
        eq("Review body",convert.ui.arguments.getString("body"),"first slide receives the SMS body");
        eq("5554",convert.ui.arguments.getString("recipient"),"recipient passed for validation");
        eq("Review body",convert.app.save().getBundle("body").getString("text"),"SMS body remains intact");
        eq("Review body",convert.ui.activity.preferences.getString("draft.body",""),"SMS journal survives conversion");
        eq(0,MessageRepository.sends,"conversion never sends");
        f.review();eq("SEND_REVIEW",f.app.save().getString("page"),"numeric OK enters a distinct review state");eq(0,MessageRepository.sends,"Continue and numeric OK never dispatch");
        key(f.app,SonyApp.LSK);eq("SEND_REVIEW",f.app.save().getString("page"),"queued Send before displaying review is ignored");
        f.app.draw(null);eq("messageReview",f.ui.profile,"review uses recovered shared renderer");eq("Send message",f.ui.heading,"original review title");eq("To: 5554",f.ui.body,"review shows actual preserved recipient");eq("Send",f.ui.left,"only review LSK is labelled Send");eq("More",f.ui.right,"review More label is retained");
        key(f.app,SonyApp.SELECT);key(f.app,SonyApp.CALL);f.app.key(SonyApp.LSK,0,1);eq("SEND_REVIEW",f.app.save().getString("page"),"Select/Call/held-OK repeat cannot dispatch or request enrollment");eq(0,MessageRepository.sends,"non-Send keys do not reach repository");
        Bundle saved=f.app.save();SonyUi restoreUi=new SonyUi(f.file.instance());SonyMessagesApp restored=new SonyMessagesApp(restoreUi);restored.restore(saved);restored.resume();
        key(restored,SonyApp.LSK);eq("SEND_REVIEW",restored.save().getString("page"),"restore requires review rendering before Send is actionable");restored.draw(null);eq("To: 5554",restoreUi.body,"review restore retains recipient");eq(0,MessageRepository.sends,"review restore never sends");
        key(restored,SonyApp.LSK);eq("SETUP",restored.save().getString("page"),"explicit Send requests real SMS setup when access is absent");eq(0,MessageRepository.sends,"missing SMS access does not dispatch");
        restored.permissionResult(SmsAccess.PERMISSION_REQUEST,new String[0],new int[0]);restored.activityResult(SmsAccess.ROLE_REQUEST,0,null);eq(0,MessageRepository.sends,"permission/role callbacks never automatically send");
        Bundle legacy=f.app.save();legacy.putString("page","ACTIONS");SonyMessagesApp legacyApp=new SonyMessagesApp(new SonyUi(f.file.instance()));legacyApp.restore(legacy);eq("BODY",legacyApp.save().getString("page"),"old five-action lifecycle state migrates to body review without sending");eq("Review body",legacyApp.save().getBundle("body").getString("text"),"legacy migration retains draft content");
        SmsAccess.sendAllowed=true;MessageRepository.allowDispatch=true;
        Fixture explicit=new Fixture();explicit.review();explicit.app.draw(null);key(explicit.app,SonyApp.LSK);key(explicit.app,SonyApp.LSK);
        Bundle inFlight=explicit.app.save();SonyMessagesApp recovered=new SonyMessagesApp(new SonyUi(explicit.file.instance()));recovered.restore(inFlight);eq("Msg_Outbox",recovered.save().getString("folder"),"interrupted dispatch restores Outbox for inspection");eq("FOLDER",recovered.save().getString("page"),"interrupted dispatch does not restore an apparently unsent review");eq(0,MessageRepository.sends,"in-flight lifecycle restore never enqueues another send");MessageRepository.drain();
        eq(1,MessageRepository.sends,"one fresh explicit Send reaches the spy repository exactly once");eq("5554",MessageRepository.lastAddress,"explicit dispatch uses reviewed recipient");eq("Review body",MessageRepository.lastBody,"explicit dispatch uses reviewed body");
        MessageRepository.drain();eq(1,MessageRepository.sends,"draining callbacks again never retries");
        SmsAccess.sendAllowed=false;MessageRepository.allowDispatch=false;f.app.destroy();restored.destroy();legacyApp.destroy();explicit.app.destroy();recovered.destroy();
        System.out.println("Messages More/review checks passed: "+checks+"; repository-spy sends: 1; actual modem sends: 0");
    }
}
