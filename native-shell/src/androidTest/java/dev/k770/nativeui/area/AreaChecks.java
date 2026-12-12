package dev.k770.nativeui.area;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;

/** Private per-run storage. Does not touch the production channel directory. */
public final class AreaChecks {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static void key(SonyAreaApp app,int... keys){
        for(int k:keys)app.key(k,0,0);
    }
    private static void type(SonyAreaApp app,String value){
        for(char ch:value.toCharArray())app.key(0,ch,0);
    }
    private static void page(SonyAreaApp app,String expected,Canvas canvas)throws Exception{
        check(expected.equals(app.save().getString("page")),"Area page "+expected);
        app.draw(canvas);
    }
    public static void run(SonyUi ui)throws Exception{
        String name="area-test-"+java.util.UUID.randomUUID();
        SharedPreferences prefs=ui.activity.getSharedPreferences(name,0);
        AreaStore store=new AreaStore(prefs);
        Bitmap frame=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(frame);
        try{
            SonyAreaApp app=new SonyAreaApp(ui,prefs);
            check(!app.open("other",null),"area ownership");
            app.open("Msg_Sett_CB_Subscriptions",null);
            page(app,"LIST",canvas);
            key(app,LSK);page(app,"NUMBER",canvas);
            type(app,"0*0");key(app,LSK);page(app,"NOTICE",canvas);
            key(app,BACK);type(app,"09");key(app,LSK);page(app,"DESCRIPTION",canvas);
            type(app,"A");Bundle draft=app.save();
            app=new SonyAreaApp(ui,prefs);app.restore(draft);
            check(store.numbers().isEmpty(),"restore does not save");
            key(app,LSK);page(app,"LIST",canvas);
            check(store.numbers().size()==1&&"A".equals(store.name("000"))&&store.marked("000"),"000 A marked");
            key(app,RSK);page(app,"MORE",canvas);key(app,SELECT);page(app,"INFO",canvas);
            key(app,LSK,LSK);check(!store.marked("000"),"unmark");
            key(app,RSK,DOWN,LSK);type(app,"e");key(app,LSK);
            check("Ae".equals(store.name("000"))&&!store.marked("000"),"edit keeps mark");
            key(app,UP,LSK);type(app,"000");key(app,LSK);page(app,"NOTICE",canvas);
            key(app,BACK,BACK,RSK);page(app,"INDEX",canvas);
            type(app,"000");key(app,LSK);check(app.save().getString("number").equals("000"),"lookup");
            key(app,RSK,DOWN,DOWN,SELECT);page(app,"DELETE",canvas);
            app.key(LSK,0,1);check(store.exists("000"),"held Yes ignored");
            app.restore(app.save());page(app,"LIST",canvas);
            key(app,CLEAR,RSK);check(store.exists("000"),"cancel delete");
            key(app,CLEAR,LSK);check(store.numbers().isEmpty(),"confirmed delete");
            app.open("Msg_Sett_CB",null);key(app,DOWN,LSK);page(app,"SWITCH",canvas);
            check(app.save().getInt("choice")==1,"off by default");
            key(app,UP,BACK);check(!store.enabled(false),"back cancels");
            key(app,LSK,UP,SELECT);check(store.enabled(false)&&!store.enabled(true),"independent switches");
            key(app,DOWN,LSK);page(app,"LANGUAGE",canvas);
            key(app,DOWN);check(app.save().getInt("choice")==0,"Any language locks individuals");
            key(app,LSK,DOWN,LSK);check(store.languages()==2,"English only");
            key(app,UP,LSK);check(store.languages()==1,"Any language resets individual choices");
            key(app,BACK,DOWN,LSK,UP,SELECT);
            check(new AreaStore(prefs).enabled(true),"cell info local setting");
        }finally{frame.recycle();ui.activity.deleteSharedPreferences(name);}
    }
}
