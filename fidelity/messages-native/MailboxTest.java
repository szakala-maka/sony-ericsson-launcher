package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;

/** Exercises the real controller and template store with the host's local preferences. */
public final class MailboxTest {
    private static int checks;
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private static final MessageSettingsTest.Preferences prefs=new MessageSettingsTest.Preferences();
    private static final SonyUi ui=new SonyUi(prefs.instance());
    private static final SonyMessagesApp app=new SonyMessagesApp(ui);
    private static final TemplateStore store=new TemplateStore(ui.activity.preferences);
    private static void keys(int... keys){for(int k:keys)app.key(k,0,0);}
    private static void panel(String expected){
        Bundle b=app.save().getBundle("panel");
        check(b!=null&&expected.equals(b.getString("screen")),expected);
    }
    private static void type(String s){for(int i=0;i<s.length();i++)app.key(0,s.charAt(i),0);}
    public static void main(String[] args)throws Exception{
        app.resume();
        prefs.disk.put("draft.body","Prior journal");
        prefs.disk.put("templates.count",1);prefs.disk.put("template.0","Legacy");
        app.open("Msg_Templates",null);app.draw(null);
        check(ui.rows.get(1).equals("Legacy"),"Legacy visible");
        keys(SELECT);panel("ADD");keys(SELECT);panel("EDIT");type("Hello");keys(SELECT);panel("TITLE");
        keys(RSK,SELECT);type("Greeting");keys(RSK,DOWN,SELECT);keys(RSK,SELECT);
        keys(RSK,UP,SELECT);app.draw(null);check(ui.editor.equals("Greeting"),"private title paste");
        app.restore(app.save());keys(SELECT);
        check(store.titles().get(1).equals("Greeting"),"title restored");
        check(store.bodies().get(1).equals("Hello"),"body restored");
        keys(RSK,SELECT);app.draw(null);check("Hello".equals(ui.body),"preview uses body");
        keys(BACK,CLEAR);app.key(LSK,0,1);panel("DELETE");
        app.restore(app.save());panel("LIST");check(store.bodies().size()==2,"no delete replay");
        keys(RSK,DOWN,SELECT);panel("EDIT");
        keys(CLEAR,SELECT);store.put(1,"New","Replaced");
        keys(SELECT);app.draw(null);check(ui.body.contains("changed"),"stale edit rejected");
        check(store.bodies().get(1).equals("Replaced"),"replacement remains");
        keys(SELECT);panel("LIST");
        check("Prior journal".equals(prefs.disk.get("draft.body")),"edits do not touch journal");
        keys(SELECT);panel("USE");keys(BACK);panel("LIST");keys(SELECT,SELECT);
        check("Replaced".equals(app.save().getBundle("body").getString("text")),"use actual body");
        check(MessageRepository.archived.size()==1&&"Prior journal".equals(MessageRepository.archived.get(0).body),"archives prior journal once");
        keys(RSK,DOWN,SELECT,DOWN,DOWN,DOWN,DOWN,SELECT);
        app.draw(null);check(ui.rows.get(2).equals("New"),"insertion shows titles");
        keys(DOWN,DOWN,SELECT);
        check("ReplacedReplaced".equals(app.save().getBundle("body").getString("text")),"insertion uses body");
        check(MessageRepository.sends==0,"no send");
        app.destroy();System.out.println("PASS "+checks+" template and journal checks");
    }
}
