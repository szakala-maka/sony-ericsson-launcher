package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;
import java.util.Arrays;

public final class MessageContactsTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static void press(SonyMessagesApp app,int... keys){for(int k:keys)app.key(k,0,0);}
    public static void main(String[] args)throws Exception{
        MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        SonyUi ui=new SonyUi(file.instance());SonyMessagesApp app=new SonyMessagesApp(ui);
        MessageContacts.Builder book=MessageRepository.book;
        book.add(5,22,"Alice","+1 (555) 002");book.add(5,21,"Alice","555-001");
        book.add(5,21,"Alice","duplicate");book.add(6,23,"Bob","123");book.add(7,24,"Unsafe","123,45");
        check(book.build().size()==2&&MessageContacts.filter(book.build(),"ICE").size()==1,"name and invalid rows");
        check(MessageContacts.filter(book.build(),"002").size()==1,"number search");
        Bundle input=new Bundle();input.putString("body","Keep this");
        app.resume();app.open("Msg_WriteNew",input);press(app,LSK,LSK,LSK);
        check(SmsAccess.requests==1&&MessageRepository.tasks.isEmpty(),"no query before grant");
        app.pause();app.permissionResult(SmsAccess.CONTACTS_REQUEST,null,null);app.resume();app.draw(null);
        check(ui.body.contains("denied"),"paused denial");
        press(app,LSK,LSK,LSK);app.pause();SmsAccess.contactsAllowed=true;
        app.permissionResult(SmsAccess.CONTACTS_REQUEST,null,null);app.resume();
        press(app,BACK);MessageRepository.drain();app.draw(null);check("Send to".equals(ui.heading),"late query after back");
        press(app,LSK);app.pause();app.resume();MessageRepository.drain();app.draw(null);
        check(ui.rows.equals(Arrays.asList("Alice","Bob")),"fresh list after resume");
        app.key(0,'9',0);app.draw(null);check("No match".equals(ui.body),"empty filter");
        press(app,CLEAR);app.key(0,'2',0);app.key(0,'5',0);app.draw(null);check(ui.rows.size()==1,"keypad search");
        press(app,SELECT,DOWN);app.draw(null);check(ui.rows.equals(Arrays.asList("555001","+1555002")),"number ordering");
        Bundle state=app.save();app.destroy();book.add(5,20,"Alice","999");
        app=new SonyMessagesApp(ui);app.restore(state);app.resume();MessageRepository.drain();app.draw(null);
        check(ui.selected==2&&ui.rows.get(2).equals("+1555002"),"restored stable number");
        press(app,LSK);app.draw(null);app.key(LSK,0,1);press(app,SELECT);
        check("messageReview".equals(ui.profile)&&ui.body.endsWith("+1555002"),"review only");
        check("Keep this".equals(file.disk.get("draft.body")),"body preserved");
        app.open("Msg_Inbox",null);press(app,UP,SELECT);
        check("MmsInbox".equals(ui.opened)&&!ui.arguments.getBoolean("drafts"),"inbox route");
        app.open("Msg_Drafts",null);press(app,UP,SELECT);
        check("MmsInbox".equals(ui.opened)&&ui.arguments.getBoolean("drafts"),"draft route with journal");
        app.open("Msg_WriteNew",input);press(app,LSK,LSK);SmsAccess.contactsAllowed=false;
        MessageRepository.drain();app.draw(null);check("Allow".equals(ui.left),"revoked during query");
        press(app,LSK,BACK);app.permissionResult(SmsAccess.CONTACTS_REQUEST,null,null);app.draw(null);
        check("Send to".equals(ui.heading),"late permission result");
        check(MessageRepository.sends==0,"no send");
        System.out.println("PASS contacts permissions, filter, restore, stale callbacks, review only and MMS routes");
    }
}
