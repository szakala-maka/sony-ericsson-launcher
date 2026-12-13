package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.mms.PictureTemplates;
import dev.k770.nativeui.mms.PictureTemplates.Item;
import java.util.Arrays;
import static dev.k770.nativeui.SonyApp.*;

/** Drive the real Templates controller with delayed work and the host's route spy. */
public final class PictureTemplateTest {
    private static final MessageSettingsTest.Preferences prefs=new MessageSettingsTest.Preferences();
    private static final SonyUi ui=new SonyUi(prefs.instance());
    private static SonyMessagesApp app=new SonyMessagesApp(ui);
    private static int checks;
    private static void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private static void keys(int... keys){for(int k:keys)app.key(k,0,0);}
    private static void open(String key){
        Bundle args=new Bundle();args.putString("pictureTemplate",key);
        app.open("Msg_Templates",args);
    }
    private static void selected(String title)throws Exception{
        app.draw(null);
        check(title.equals(ui.rows.get(ui.selected)),"selection "+title+" in "+ui.rows+" at "+ui.selected);
    }
    private static void route(String key,long revision,boolean preview,boolean edit){
        check("MmsCompose".equals(ui.opened),"opens MMS");
        Bundle args=ui.arguments;
        check(java.util.Objects.equals(key,args.getString("pictureTemplate")),"template key");
        check(revision==args.getLong("revision",-1),"revision");
        check(preview==args.getBoolean("previewOnly")&&edit==args.getBoolean("templateEdit"),"mode");
        check(args.getString("body")==null,"no SMS body");
        ui.opened="";
    }
    private static void recreate(){
        Bundle state=app.save();app.destroy();
        app=new SonyMessagesApp(ui);app.restore(state);app.resume();
    }
    public static void main(String[] args)throws Exception{
        prefs.disk.put("draft.body","Prior journal");
        new TemplateStore(ui.activity.preferences).put(-1,"Greeting","Hello");
        long revision=5000000000L;
        PictureTemplates.saved.add(new Item("mine","Card",revision,false));
        open(null);app.resume();selected("New template");
        check(ui.rows.equals(Arrays.asList("New template","Greeting","Good morning","Good night")),"immediate stock");
        keys(UP,RSK);MessageRepository.drain();app.draw(null);
        check(ui.rows.equals(Arrays.asList("Preview","Edit template")),"stock actions");
        keys(BACK,CLEAR);selected("Good night");
        check(ui.rows.equals(Arrays.asList("New template","Greeting","Card","Good morning","Good night")),"mixed list");
        check(Arrays.equals(ui.icons,new int[]{0,60840,60780,60780,60780}),"template icons");
        keys(RSK,UP,SELECT);route("stock-1",0,false,true);
        check("Good night".equals(ui.arguments.getString("title")),"stock title for copy");
        keys(DOWN,SELECT);app.draw(null);
        check("popup".equals(ui.profile)&&"Add template".equals(ui.heading),"Add popup");
        check(ui.rows.equals(Arrays.asList("Text","Picture msg"))&&Arrays.equals(ui.icons,new int[]{60504,60776}),"Add choices");
        keys(BACK,SELECT,DOWN,LSK);route(null,-1,false,true);
        check(ui.arguments.getString("title")==null,"blank new template");

        open("mine");recreate();MessageRepository.drain();selected("Card");
        keys(SELECT);route("mine",revision,false,false);
        keys(RSK,SELECT);route("mine",revision,true,false);
        keys(RSK,DOWN,SELECT);route("mine",revision,false,true);
        check("Card".equals(ui.arguments.getString("title")),"edit title");
        keys(CLEAR);app.draw(null);check("Delete template?".equals(ui.heading),"confirmation");
        keys(RSK);selected("Card");
        keys(RSK,UP,SELECT);recreate();MessageRepository.drain();selected("Card");
        check(PictureTemplates.deletes==0,"no delete on cancel or recreation");

        open("mine");keys(DOWN);MessageRepository.drain();selected("Greeting");
        open("mine");app.pause();MessageRepository.drain();selected("New template");
        app.resume();MessageRepository.drain();selected("Card");
        open("mine");open("stock-0");selected("Good morning");
        MessageRepository.tasks.remove().run();selected("Good morning");
        check(ui.rows.size()==4,"previous route callback ignored");
        MessageRepository.drain();selected("Good morning");
        keys(UP,CLEAR,SELECT,SELECT);
        check(PictureTemplates.deletes==0,"delete queued");
        PictureTemplates.saved.set(0,new Item("mine","Updated",revision+1,false));
        MessageRepository.drain();app.draw(null);check(ui.body.contains("changed"),"stale delete rejected");
        keys(SELECT);selected("Updated");
        keys(RSK,DOWN,DOWN,SELECT,LSK,LSK);MessageRepository.drain();selected("Good morning");
        check(PictureTemplates.deletes==2&&PictureTemplates.saved.isEmpty(),"one confirmed delete per revision");
        check(ui.rows.size()==4&&ui.rows.contains("Good night"),"stocks remain");
        check("Prior journal".equals(prefs.disk.get("draft.body"))&&MessageRepository.archiveCalls==0
                &&MessageRepository.journalWrites==0&&MessageRepository.sends==0,"SMS journal and dispatch untouched");
        app.destroy();System.out.println("PASS "+checks+" picture template controller checks");
    }
}
