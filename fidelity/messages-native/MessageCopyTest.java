package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;
import java.util.Arrays;

public final class MessageCopyTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static void press(SonyMessagesApp app,int... keys){for(int k:keys)app.key(k,0,0);}
    private static void copyMenu(SonyMessagesApp app){press(app,RSK,UP,UP,SELECT);}
    public static void main(String[] args)throws Exception{
        MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        MessageSettings settings=new MessageSettings(file.instance());
        SonyUi ui=new SonyUi(file.instance());SonyMessagesApp app=new SonyMessagesApp(ui);
        Bundle input=new Bundle();input.putString("body","Test2 test");input.putString("address","5554");
        app.resume();app.open("Msg_WriteNew",input);
        String route="Msg_Sett_VoiceMail";
        app.open(route,null);app.draw(null);
        check("smallEditor".equals(ui.profile)&&"Look up".equals(ui.left)&&"More".equals(ui.right),"185 empty");
        press(app,LSK,BACK);app.draw(null);check("Look up".equals(ui.left),"cancel contact access");
        for(int i=0;i<3;i++)app.key(0,'0',0);
        app.draw(null);check("000".equals(ui.editor)&&"OK".equals(ui.left),"187 digits");
        press(app,SELECT);app.draw(null);check("Number saved.".equals(ui.body)&&"000".equals(settings.voicemail()),"189 saved");
        press(app,LSK);check(ui.exits==1,"return to settings");
        app.open(route,null);press(app,CLEAR);app.key(0,'1',0);press(app,LSK,LSK);
        app.open(route,null);press(app,CLEAR,CLEAR,CLEAR);app.draw(null);
        check("Look up".equals(ui.left)&&ui.editor.isEmpty(),"203 cleared");
        press(app,BACK);app.open(route,null);app.draw(null);check("001".equals(ui.editor),"205-207 retained");
        press(app,RSK,DOWN,SELECT);app.draw(null);
        check(ui.rows.equals(Arrays.asList("Copy all","Paste"))&&ui.left.isEmpty(),"209 disabled paste");
        press(app,UP,LSK,LSK,CLEAR,CLEAR,CLEAR,RSK,DOWN,SELECT);app.draw(null);
        check("001".equals(ui.editor),"paste access code");
        press(app,CLEAR,CLEAR,CLEAR);SmsAccess.contactsAllowed=true;MessageRepository.book.add(1,2,"Alice","123");
        press(app,LSK);MessageRepository.drain();app.save();press(app,SELECT);app.draw(null);
        check("123".equals(ui.editor)&&"001".equals(settings.voicemail()),"lookup only fills");
        press(app,BACK);check("Test2 test".equals(file.disk.get("draft.body"))&&"5554".equals(file.disk.get("draft.address")),"voice lookup preserves journal");
        app.open("Msg_WriteNew",input);copyMenu(app);app.draw(null);
        check(ui.rows.equals(Arrays.asList("Copy all","Mark & copy","Paste")),"583 choices");
        press(app,DOWN,SELECT);app.draw(null);check("Mark".equals(ui.left),"585 mark");
        press(app,LSK);app.draw(null);
        check(ui.anchor==10&&ui.cursor==10&&ui.left.isEmpty(),"collapsed mark disables Copy");
        press(app,LEFT,LEFT,LEFT,LEFT);app.draw(null);
        check("Test2 test".equals(ui.editor)&&ui.anchor==10&&ui.cursor==6&&"Copy".equals(ui.left),"589 reverse selection over original text");
        press(app,LSK);app.draw(null);check("Copied".equals(ui.body),"591 copied");
        press(app,LSK);copyMenu(app);press(app,UP,SELECT);app.draw(null);
        String result="Test2 testtest";check(result.equals(ui.editor)&&result.equals(file.disk.get("draft.body")),"597 paste");
        copyMenu(app);press(app,DOWN,SELECT,LSK,LEFT,BACK);app.draw(null);check(result.equals(ui.editor),"605 cancel");
        press(app,RIGHT);copyMenu(app);press(app,SELECT,LSK);copyMenu(app);press(app,UP,SELECT);app.draw(null);
        check((result+result).equals(ui.editor),"617 copy all then paste");
        copyMenu(app);press(app,DOWN,SELECT,SELECT,LEFT);Bundle state=app.save();app.destroy();
        app=new SonyMessagesApp(ui);app.restore(state);app.resume();app.draw(null);
        check((result+result).equals(ui.editor)&&"Continue".equals(ui.left),"transient selection discarded on restore");
        copyMenu(app);press(app,UP,SELECT);app.draw(null);check(ui.left.isEmpty(),"clipboard not persisted");
        app.open(route,null);press(app,RSK,RSK,UP,SELECT);
        check(settings.voicemail().isEmpty(),"explicit SIM/default remains reachable");
        String multiline="a\ud83d\ude00\nb\u2029c";
        input.putString("body",multiline);app.open("Msg_WriteNew",input);copyMenu(app);
        press(app,DOWN,SELECT,LEFT,LEFT,LEFT,LEFT,LEFT,LSK,RIGHT,RIGHT,RIGHT,RIGHT);app.draw(null);
        check(ui.anchor==1&&ui.cursor==6&&multiline.equals(ui.editor),"forward range spans surrogate pair and separators");
        press(app,LSK,LSK);copyMenu(app);press(app,UP,SELECT);app.draw(null);
        check(ui.anchor==-1&&(multiline.substring(0,6)+multiline.substring(1)).equals(ui.editor),"literal range pasted before last letter");
        for(char symbol:new char[]{' ','\n','\u2029',' '}){
            app.key(18,'#',0);app.draw(null);
            check(ui.separator==symbol&&ui.editor.charAt(ui.cursor-1)==symbol,"hash preview follows actual edit");
        }
        press(app,LEFT);app.draw(null);check(ui.separator==0,"movement dismisses preview");
        app.key(0,'#',0);app.draw(null);check(ui.separator==0,"literal # has no preview");
        check(MessageRepository.sends==0&&ui.opened.isEmpty(),"no dial or send");
        System.out.println("PASS voicemail cancellation, contact lookup, private copy, SMS range and draft lifecycle");
    }
}
