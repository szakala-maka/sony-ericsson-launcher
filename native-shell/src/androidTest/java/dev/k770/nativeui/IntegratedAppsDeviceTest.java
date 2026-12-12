package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicReference;

/** Run on a disposable empty installation. No enrollment, playback, dispatch or provider edits. */
public final class IntegratedAppsDeviceTest extends Instrumentation {
    private NativeLauncherActivity stage;
    private final StringBuilder log=new StringBuilder();
    private interface Step { void run() throws Exception; }
    private void ui(Step step) throws Exception {
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{try{step.run();}catch(Throwable e){error.set(e);}});
        if(error.get()!=null)throw new AssertionError(error.get());
    }
    private Object field(String name)throws Exception{
        SonyApp app=stage.activeApp();
        Field f=app.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(app);
    }
    private void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private void ready(String fieldName,String value)throws Exception{
        long end=SystemClock.elapsedRealtime()+45000;
        String[] actual={""};
        do{
            ui(()->actual[0]=fieldName==null?(stage.originalView==null?"loading":"ready"):String.valueOf(field(fieldName)));
            if(actual[0].equals(value))return;
            SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("Expected "+value+", saw "+actual[0]);
    }
    private void route(String entry,String app)throws Exception{
        ui(()->{stage.home();stage.openSonyApp(entry,new Bundle());
            require(stage.activeApp()!=null&&app.equals(stage.activeApp().appId()),entry+" route");});
        log.append(entry).append(" opened\n");
    }
    private void render(String name)throws Exception{
        ui(()->{
            Bitmap frame=stage.originalView.copyNativeFrame();
            try{
                require(stage.originalView.renderError()==null,name+" "+stage.originalView.renderError());
                if(name.equals("timeline")){
                    Bitmap original=stage.originalView.artwork.icon(62283);
                    for(int y=6;y<28;y++)for(int x=6;x<234;x++){
                        int p=original.getPixel(x,y);
                        int expected=0xff000000|(((p>>>19)&31)*255/31<<16)|(((p>>>10)&63)*255/63<<8)|((p>>>3)&31)*255/31;
                        int actual=frame.getPixel(x,y);
                        if(actual!=expected)throw new AssertionError("VideoDJ "+x+","+y+" source="+Integer.toHexString(p)
                                +" expected="+Integer.toHexString(expected)+" got="+Integer.toHexString(actual)
                                +" screen="+field("screen")+" full="+stage.activeApp().drawsOverStatus());
                    }
                }
            }finally{frame.recycle();}
        });
        log.append(name).append(" rendered\n");
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{
            stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            ready(null,"ready");
            route("VideoDJ","videodj");ready("screen","timeline");render("timeline");
            ui(stage::activate);ready("screen","add");render("VideoDJ Add");
            ui(stage::back);ready("screen","timeline");render("timeline");
            route("MidiComposer","musicdj");ready("loading","false");ready("screen","composer");render("composer");
            ui(stage::activate);ready("screen","picker");render("MusicDJ blocks");
            ui(stage::activate);ready("screen","composer");render("MusicDJ inserted block");
            route("Msg_Email_Settings","email");ready("page","ACCOUNTS");render("Email accounts");
            route("Msg_Sett_MMS","mms");ready("page","SETTINGS");render("MMS settings");
            route("MmsCompose","mms");ready("page","COMPOSE");render("MMS editor");
            ui(()->{
                stage.home();
                Bundle prefill=new Bundle();
                prefill.putString("address","5550100");prefill.putString("body","Private fixture");
                stage.openSonyApp("Msg_WriteNew",prefill);
                SonyApp sms=stage.activeApp();
                require("messages".equals(sms.appId()),"SMS prefill");
                for(int key:new int[]{SonyApp.RSK,SonyApp.DOWN,SonyApp.DOWN,SonyApp.SELECT})sms.key(key,0,0);
            });
            ready("page","COMPOSE");
            ui(()->{
                dev.k770.nativeui.mms.MmsMessage draft=(dev.k770.nativeui.mms.MmsMessage)field("message");
                require("5550100".equals(draft.recipient)&&!draft.pending&&!draft.voice,"MMS draft recipient");
                require(draft.slides.size()==1&&"Private fixture".equals(draft.slides.get(0).text),"MMS first slide");
            });
            render("SMS conversion to MMS draft");
            for(String id:new String[]{"Msg_Sett_CB","Msg_Sett_CB_Subscriptions","Msg_Sett_CB_Reception",
                    "Msg_Sett_CB_Language","Msg_Sett_CB_CellInfo"}){
                route(id,"area");render(id);
            }
            ui(()->dev.k770.nativeui.area.AreaChecks.run(new SonyUi(stage,stage.originalView.artwork,
                    stage.originalView.chrome,()->{},()->{},(entry,args)->{})));
            log.append("PASS isolated Area info subscription and preference workflow\n");
            for(String id:new String[]{"Msg_Sett_WapPush","Msg_Sett_WapPush_AllowPush","Msg_Sett_WapPush_AcceptFrom"}){
                route(id,"push");render(id);
            }
            ui(()->dev.k770.nativeui.push.PushChecks.run(new SonyUi(stage,stage.originalView.artwork,
                    stage.originalView.chrome,()->{},()->{},(entry,args)->{})));
            log.append("PASS isolated Push policies, gateway, queue and confirmation\n");
            route("Msg_Sett_Unified_Signature","signature");ready("page","LIST");render("Signature");
            for(String[] pair:new String[][]{{"ResizeMode","RESIZE"},{"Layout","LAYOUT"},{"CreationMode","CREATION"}}){
                route("Msg_Sett_Unified_"+pair[0],"mms");ready("page",pair[1]);render(pair[0]);
            }
            route("Msg_Sett_VoiceMail","messages");ready("page","SETTING_NUMBER");render("Voicemail editor");
            route("RSS_Reader","rss");ready("page","FEEDS");
            ui(()->{
                dev.k770.nativeui.rss.RssData data=(dev.k770.nativeui.rss.RssData)field("data");
                require(data.feeds.isEmpty(),"RSS test requires an empty disposable cache");
                SonyApp rss=stage.activeApp();
                rss.key(SonyApp.SELECT,0,0);
                require("www.".equals(((SonyEditor)field("editor")).text),"RSS opens address first");
                rss.key(SonyApp.LEFT,0,0);
                require(rss.save().getBundle("editor").getInt("cursor")==3,"RSS draft cursor saved");
            });
            render("RSS address");
            ui(()->{
                SonyApp rss=stage.activeApp();rss.key(SonyApp.BACK,0,0);
                dev.k770.nativeui.rss.RssData.Feed feed=new dev.k770.nativeui.rss.RssData.Feed();
                feed.name="Local";feed.url="https://example.invalid/rss";
                ((dev.k770.nativeui.rss.RssData)field("data")).feeds.add(feed);
            });
            render("RSS feed");
            ui(()->stage.right());ready("page","OPTIONS");render("RSS More");
            ui(()->{
                SonyApp rss=stage.activeApp();
                for(int i=0;i<3;i++)rss.key(SonyApp.DOWN,0,0);
                rss.key(SonyApp.SELECT,0,0);
            });
            ready("page","INFORMATION");render("RSS Information");
            ui(()->{
                SonyApp rss=stage.activeApp();rss.key(SonyApp.BACK,0,0);rss.key(SonyApp.RSK,0,0);
                for(int i=0;i<6;i++)rss.key(SonyApp.DOWN,0,0);
                rss.key(SonyApp.SELECT,0,0);rss.key(SonyApp.SELECT,0,0);
            });
            ready("page","NETWORK");render("RSS Allow connection");
            ui(()->{
                SonyApp rss=stage.activeApp();int initial=rss.save().getInt("option");
                rss.key(SonyApp.DOWN,0,0);rss.key(SonyApp.BACK,0,0);rss.key(SonyApp.SELECT,0,0);
                require(rss.save().getInt("option")==initial,"Back preserves RSS network policy");
            });
            route("Games","jme");render("Games");
            route("Applications","jme");render("Applications");
            for(String suite:new String[]{"solitaire","fotoquest","photomate","facewarp"}){
                try(InputStream in=getTargetContext().getAssets().open("jme/"+suite+"/suite.jar")){
                    require(in.read()=='P'&&in.read()=='K',"Missing suite "+suite);
                }
            }
            log.append("PASS integrated app routes and rendering\n");code=-1;
        }catch(Throwable failure){log.append(android.util.Log.getStackTraceString(failure));}
        finally{if(stage!=null)runOnMainSync(stage::finish);result.putString("stream",log.toString());finish(code,result);}
    }
}
