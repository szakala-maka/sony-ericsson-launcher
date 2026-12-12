package dev.k770.nativeui.push;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;

public final class PushChecks {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static void keys(SonyPushApp app,int... keys){for(int key:keys)app.key(key,0,0);}
    public static void run(SonyUi ui)throws Exception{
        String name="push-test-"+java.util.UUID.randomUUID();
        SharedPreferences prefs=ui.activity.getSharedPreferences(name,0);
        Bitmap frame=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        try{
            Canvas c=new Canvas(frame);
            PushStore store=new PushStore(prefs);
            SonyPushApp app=new SonyPushApp(ui,store);
            byte[] raw={2,5,106,0,69,70,3,'A',0,1,1};
            store.receive(null,null,raw);
            check(!store.enabled()&&store.pending()==0&&store.mode()==1,"private inbox off by default");
            app.open("Msg_Sett_WapPush",null);keys(app,LSK,DOWN,LSK);
            check(store.mode()==2,"never saved");keys(app,LSK,UP,LSK);
            check(store.mode()==1,"ask restored");
            keys(app,DOWN,LSK,DOWN,SELECT);app.draw(c);
            check(store.restricted(),"only from active before adding");
            keys(app,LSK,DOWN,SELECT);app.draw(c);
            for(char ch:"192.0.2.1".toCharArray())app.key(0,ch,0);
            keys(app,LSK);
            check(store.entries().contains("ip:192.0.2.1"),"gateway editor");
            keys(app,DOWN,SELECT);app.restore(app.save());
            check(store.entries().size()==1,"restore never removes");
            store.enable(true);store.receive(null,null,raw);
            check(store.pending()==0,"missing sender refused");
            store.receive(null,"192.0.2.1",raw);long old=store.pending();
            check(old>0,"pending request");
            store.receive(null,"192.0.2.1",raw);store.decide(old,true);
            check(store.messages().isEmpty(),"old confirmation cannot accept replacement");
            store.decide(store.pending(),true);
            check(store.message(store.messages().get(0)).equals("A"),"approved inert text");
            store.mode(0);for(int i=0;i<25;i++)store.receive(null,"192.0.2.1",raw);
            check(store.messages().size()==20,"bounded inbox");
            store.mode(2);long last=store.messages().get(0);store.receive(null,"192.0.2.1",raw);
            check(store.messages().get(0)==last,"never ignores message");
        }finally{frame.recycle();ui.activity.deleteSharedPreferences(name);}
    }
}
