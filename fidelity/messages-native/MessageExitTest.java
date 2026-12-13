package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.util.Arrays;

/** Observed exit choices drive only fake local/provider storage. No Android device is used. */
public final class MessageExitTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    private static void key(SonyMessagesApp app,int key){app.key(key,0,0);}
    private static final class Fixture {
        final MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        final SonyUi ui=new SonyUi(file.instance());final SonyMessagesApp app=new SonyMessagesApp(ui);
        Fixture(){app.resume();Bundle args=new Bundle();args.putString("address","5554");args.putString("body","Unfinished body");app.open("Msg_WriteNew",args);key(app,SonyApp.LEFT);key(app,SonyApp.LEFT);}
    }
    public static void main(String[] args)throws Exception {
        Fixture f=new Fixture();int cursor=f.app.save().getBundle("body").getInt("cursor");key(f.app,SonyApp.BACK);f.app.draw(null);
        eq("messageExit",f.ui.profile,"Back opens source-backed three-choice exit overlay");eq("Unfinished body",f.ui.editor,"exit overlay keeps current editor underlay");eq("You are about to exit",f.ui.heading,"observed exit prompt contract");eq(Arrays.asList("Save message","Don't save","Continue writing"),f.ui.rows,"observed three exit choices");eq(0,f.ui.selected,"Save message is initially selected");eq("Select",f.ui.left,"exit Select softkey");eq("",f.ui.right,"no invented exit right softkey label");eq(0,MessageRepository.draftSaves,"merely opening exit does not save provider draft");
        Bundle exitState=f.app.save();int writes=MessageRepository.journalWrites;SonyUi restoreUi=new SonyUi(f.file.instance());SonyMessagesApp restored=new SonyMessagesApp(restoreUi);restored.restore(exitState);restored.resume();restored.draw(null);
        eq(writes,MessageRepository.journalWrites,"recreation does not rewrite journal or execute exit choice");eq(0,MessageRepository.draftSaves,"default Save choice is never replayed on restore");eq(0,restoreUi.selected,"restore preserves selected exit row");
        restored.key(SonyApp.LSK,0,1);restored.key(SonyApp.SELECT,0,1);eq("EXIT_CHOOSER",restored.save().getString("page"),"held selection keys cannot choose Save");eq(0,MessageRepository.draftSaves,"held keys do not save provider draft");
        key(restored,SonyApp.DOWN);key(restored,SonyApp.DOWN);key(restored,SonyApp.SELECT);restored.draw(null);eq("messageEditor",restoreUi.profile,"Continue writing returns to body");eq(cursor,restored.save().getBundle("body").getInt("cursor"),"Continue writing retains exact cursor");eq("Unfinished body",restoreUi.editor,"Continue writing retains content");eq(0,restoreUi.exits,"Continue writing does not exit");
        key(restored,SonyApp.BACK);key(restored,SonyApp.BACK);restored.draw(null);eq("messageEditor",restoreUi.profile,"Back from exit chooser continues writing safely");eq("Unfinished body",f.file.disk.get("draft.body"),"canceling exit preserves private draft");
        key(restored,SonyApp.BACK);key(restored,SonyApp.DOWN);key(restored,SonyApp.LSK);eq(1,restoreUi.exits,"explicit Don't save exits once");eq("",f.file.instance().getString("draft.body",""),"Don't save clears current unsaved journal");eq(0,MessageRepository.draftSaves,"Don't save does not write provider draft");
        Fixture local=new Fixture();key(local.app,SonyApp.BACK);key(local.app,SonyApp.LSK);eq(1,local.ui.exits,"explicit Save exits without requiring SMS role");eq("",local.file.instance().getString("draft.body",""),"Save retires unfinished journal");
        eq("Unfinished body",MessageRepository.archived.get(MessageRepository.archived.size()-1).body,"Save retains a named local draft row");eq(0,MessageRepository.draftSaves,"Save without role does not write SMS provider");
        SmsAccess.defaultHeld=true;Fixture provider=new Fixture();key(provider.app,SonyApp.BACK);key(provider.app,SonyApp.LSK);provider.app.key(SonyApp.LSK,0,1);
        Bundle saving=provider.app.save();SonyMessagesApp resumed=new SonyMessagesApp(new SonyUi(provider.file.instance()));resumed.restore(saving);resumed.resume();eq("BODY",resumed.save().getString("page"),"pending explicit draft save recreates as body review without replaying exit");eq(0,MessageRepository.draftSaves,"recreating pending save enqueues no additional provider write");MessageRepository.drain();eq(1,MessageRepository.draftSaves,"one explicit Save writes one spy provider draft");eq(1,provider.ui.exits,"provider draft save exits after result");eq("",provider.file.instance().getString("draft.body",""),"provider success retires redundant unfinished row");MessageRepository.drain();eq(1,MessageRepository.draftSaves,"callbacks never replay exit save");
        eq(0,MessageRepository.sends,"exit choices and recreation never send SMS");SmsAccess.defaultHeld=false;f.app.destroy();restored.destroy();local.app.destroy();provider.app.destroy();resumed.destroy();
        System.out.println("Messages exit checks passed: "+checks+"; provider-spy draft writes: 1; actual modem sends: 0");
    }
}
