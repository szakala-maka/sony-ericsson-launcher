package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import java.util.Arrays;
import static dev.k770.nativeui.SonyApp.*;

/** Navigation and privacy checks with SMS access enabled only in the host spy. */
public final class MessageRecipientMoreTest {
    private static int checks;
    private final MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
    private final SonyUi ui=new SonyUi(file.instance());
    private SonyMessagesApp app=new SonyMessagesApp(ui);
    private static void check(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
    private void press(int... keys){for(int key:keys)app.key(key,0,0);}
    private void page(String expected){check(expected.equals(app.save().getString("page")),"expected "+expected);}
    private void restore(){
        Bundle state=app.save();app.destroy();
        app=new SonyMessagesApp(ui);app.restore(state);app.resume();
    }
    private void compose(String address,String text){
        Bundle args=new Bundle();args.putString("address",address);args.putString("body",text);
        app.open("Msg_WriteNew",args);page("BODY");
    }
    private void run()throws Exception{
        SmsAccess.sendAllowed=true;app.resume();
        compose("12","Keep me");
        press(LSK,UP,SELECT,RSK);app.draw(null);
        check("messageMore".equals(ui.profile)&&"12".equals(ui.editor),"numeric overlay and prefill");
        check(ui.rows.equals(Arrays.asList("Copy all","Paste","Contacts look-up")),"numeric rows");
        press(DOWN,SELECT);app.draw(null);check(ui.left.isEmpty(),"empty paste disabled");page("NUMBER_MORE");
        press(BACK);page("NUMBER");
        press(MENU,LSK);app.draw(null);check("Copied".equals(ui.body),"copy number privately");
        press(BACK,LEFT,RSK,DOWN,LSK);
        check("1122".equals(file.disk.get("draft.address")),"paste at caret journals immediately");
        press(RSK,DOWN);restore();app.draw(null);
        check(ui.selected==1&&ui.left.isEmpty(),"restore drops buffer and keeps paste disabled");
        press(BACK,BACK,BACK,RSK,UP,UP,SELECT,SELECT,BACK); // Copy all from body.
        press(LSK,UP,SELECT,RSK,DOWN,SELECT);app.draw(null);
        check(ui.body.contains("one phone number")&&"1122".equals(file.disk.get("draft.address")),"reject text atomically");
        press(BACK,RSK,UP,SELECT);page("CONTACT_ACCESS");
        press(LSK);app.permissionResult(SmsAccess.CONTACTS_REQUEST,null,null);press(BACK);page("NUMBER_MORE");
        check("1122".equals(file.disk.get("draft.address")),"permission denial preserves address");
        SmsAccess.contactsAllowed=true;MessageRepository.book.add(1,2,"Alice","555-123");
        press(SELECT);restore();MessageRepository.drain();press(BACK);page("NUMBER_MORE");
        press(SELECT);MessageRepository.drain();press(SELECT);page("NUMBER");
        check("555123".equals(file.disk.get("draft.address")),"lookup fills numeric editor");
        press(LSK);app.draw(null);press(MENU);app.draw(null);
        check(ui.rows.equals(Arrays.asList("Edit number","Remove recipient","Contacts look-up","Edit message")),"review rows");
        check("To: 555123".equals(ui.body)&&"Select".equals(ui.left),"review underlay");
        press(BACK,LSK);page("SEND_REVIEW"); // drawing under More cannot arm Send
        app.draw(null);app.pause();app.draw(null);app.resume();press(LSK);page("SEND_REVIEW");
        app.draw(null);press(RSK,SELECT);page("NUMBER");
        press(CLEAR,SELECT,RSK,UP,LSK);page("BODY");
        check("55512".equals(file.disk.get("draft.address"))&&"Keep me".equals(file.disk.get("draft.body")),"edits retained");
        press(LSK,UP,LSK,LSK,RSK,DOWN,DOWN,SELECT);press(BACK);MessageRepository.drain();page("REVIEW_MORE");
        check("55512".equals(file.disk.get("draft.address")),"late lookup cannot replace recipient");
        press(SELECT);MessageRepository.drain();press(LSK,LSK);page("SEND_REVIEW");
        app.draw(null);check("To: 555123".equals(ui.body),"replacement requires new review");
        press(RSK,DOWN);restore();app.draw(null);check(ui.selected==1,"restore keeps removal pending");
        app.key(LSK,0,1);page("REVIEW_MORE");
        check("555123".equals(file.disk.get("draft.address")),"held key cannot remove");
        press(SELECT);check("".equals(file.disk.get("draft.address")),"remove journals immediately");
        page("RECIPIENT_CHOOSER");press(UP,SELECT,RSK,SELECT);app.draw(null);
        check(ui.left.isEmpty()&&ui.editor.isEmpty(),"empty copy disabled");
        press(BACK,BACK,BACK);app.draw(null);check("Keep me".equals(ui.editor),"removal preserves body");
        MessageRepository.drain();
        check(MessageRepository.sends==0&&MessageRepository.draftSaves==0&&ui.exits==0,"no dispatch, provider save or exit");
        app.destroy();System.out.println("PASS recipient More: "+checks+" checks, zero sends");
    }
    public static void main(String[] args)throws Exception{new MessageRecipientMoreTest().run();}
}
