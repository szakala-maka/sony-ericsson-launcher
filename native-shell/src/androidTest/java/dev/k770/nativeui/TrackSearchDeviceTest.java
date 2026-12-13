package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.media.MediaItem;
import dev.k770.nativeui.media.SonyMediaApp;
import dev.k770.nativeui.media.SonyPlaybackService;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import static android.view.KeyEvent.*;

/** Disposable ranchu only. Provider-shaped identities are synthetic and never opened. */
public final class TrackSearchDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,OK=KEYCODE_DPAD_CENTER,
            BACK=KEYCODE_BACK,MORE=KEYCODE_SOFT_RIGHT;
    private static final String WONDERFUL="966337385", BLUE="2583 66";
    private static final String BASE="content://media/synthetic/audio/media/";
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private SonyMediaApp app;
    private Fixture fixture;
    private int checks;
    private volatile String unexpected;
    private final ActivityMonitor guard=new ActivityMonitor(){
        @Override public ActivityResult onStartActivity(Intent intent){
            unexpected="activity launch";
            return new ActivityResult(Activity.RESULT_CANCELED,null);
        }
    };

    private static final class Fixture extends Activity {
        private final String prefix="search-"+UUID.randomUUID()+"-";
        private final Set<String> names=Collections.synchronizedSet(new HashSet<>());
        Fixture(Context base){attachBaseContext(base);}
        @Override public Context getApplicationContext(){return this;}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){
            names.add(prefix+name);
            return getBaseContext().getSharedPreferences(prefix+name,mode);
        }
        @Override public SharedPreferences getPreferences(int mode){return getSharedPreferences("activity",mode);}
        @Override public int checkSelfPermission(String permission){return PackageManager.PERMISSION_DENIED;}
        @Override public ContentResolver getContentResolver(){throw new AssertionError("provider access");}
        @Override public void startActivity(Intent intent){throw new AssertionError("external action");}
        @Override public void startActivityForResult(Intent intent,int code){throw new AssertionError("external request");}
        @Override public boolean bindService(Intent intent,ServiceConnection connection,int flags){
            throw new AssertionError("service binding");
        }
        @Override public ComponentName startService(Intent intent){throw new AssertionError("service start");}
        @Override public ComponentName startForegroundService(Intent intent){throw new AssertionError("foreground service");}
        void clean(){for(String name:names)getBaseContext().deleteSharedPreferences(name);}
    }

    private static MediaItem track(int id,String title){
        return new MediaItem(Uri.parse(BASE+id),title,"Echo","Studio",183000,0);
    }
    private static final class Library extends AbstractList<MediaItem> {
        private final List<MediaItem> rows=new ArrayList<>();
        volatile boolean searchedTail;
        Library(){
            rows.add(track(1,"Blue Moon"));
            rows.add(track(2,"Blue Morning"));
            rows.add(track(3,"Blue Motion"));
            for(int i=4;i<=10000;i++)rows.add(track(i,"Study "+i));
            rows.add(track(10001,"Wonderful"));
        }
        @Override public int size(){return rows.size();}
        @Override public MediaItem get(int index){
            if(index==10000&&Looper.myLooper()!=Looper.getMainLooper())searchedTail=true;
            return rows.get(index);
        }
    }
    private static Field field(Object owner,String name) throws ReflectiveOperationException{
        Field f=owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
    private static void set(Object owner,String name,Object value){
        try{field(owner,name).set(owner,value);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private Object get(String name){
        try{return field(app,name).get(app);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        checks++;
    }
    private void ui(Runnable action){
        Throwable[] failure={null};
        runOnMainSync(()->{try{action.run();}catch(Throwable t){failure[0]=t;}});
        if(failure[0]!=null)throw new AssertionError(failure[0]);
    }
    private void setup(){
        stage.home();
        view=stage.originalView;
        view.freezeComparison(1748868000000L,0);
        set(stage,"sounds",null); // Suppress host key clicks without changing sound preferences.
        fixture=new Fixture(stage);
        SonyUi ui=new SonyUi(fixture,view.artwork,view.chrome,view::invalidate,
                ()->unexpected="exit",(id,args)->unexpected="route "+id);
        ui.motion=view.motion;
        app=new SonyMediaApp(ui);
        set(stage,"activeApp",app);
        check(app.open("MediaPlayer",null),"Music route");
        app.resume();
    }
    private void draw(String name){
        check(stage.activeApp()==app,"Music lost focus");
        Bitmap bitmap=view.copyNativeFrame();
        try{
            check(view.renderError()==null,"render "+name+" "+view.renderError());
            if(name==null)return;
            File dir=new File(stage.getFilesDir(),"display-checks");
            check(dir.isDirectory()||dir.mkdirs(),"export folder");
            try(FileOutputStream out=new FileOutputStream(new File(dir,"music48-"+name+".png"))){
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
            }
        }catch(IOException e){throw new AssertionError(e);}
        finally{bitmap.recycle();}
    }
    private void keys(int... codes){
        for(int code:codes){
            draw(null);
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
            check(unexpected==null,"unexpected "+unexpected+" after "+code);
        }
    }
    private void digits(String value){
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            keys(c==' '?KEYCODE_POUND:KEYCODE_0+c-'0');
        }
    }
    private Bundle page(String expected){
        Bundle b=app.save();
        check(expected.equals(b.getString("page")),"expected "+expected+", got "+b);
        return b;
    }
    private void row(String name,int index){
        Bundle b=page(name);
        check(b.getInt("selected",-1)==index,"expected "+name+" row "+index+", got "+b);
    }
    private Bundle search(String name,String query,boolean busy){
        Bundle b=page(name);
        check(query.equals(b.getString("findQuery")),"expected query "+query+", got "+b);
        check(b.getBoolean("findBusy",!busy)==busy,"expected busy="+busy+", got "+b);
        return b;
    }
    private void submit(String query){
        search("FIND",query,false);
        keys(OK);
        // The worker cannot publish back to the main looper until this action returns.
        search("FIND",query,true);
    }
    private void results(String query,int count,int first){
        Bundle b=search("RESULTS",query,false);
        check(b.getInt("findCount",-1)==count,"expected "+count+" hits, got "+b);
        if(count>0){
            check((BASE+first).equals(b.getString("findFirst")),"first hit "+b);
            row("RESULTS",0);
        }
    }
    private void backTo(String query,String parent,int index){
        keys(BACK);
        search("FIND",query,false);
        keys(BACK);
        row(parent,index);
    }
    private void menuSearch(List<MediaItem> rows){
        check((boolean)get("stateLoaded")&&!(boolean)get("loading"),"Music ready");
        // resume() drops a real library on permission loss. Replace even the stock alarm.
        set(app,"audio",rows);
        set(app,"status","");
        row("MUSIC",1);
        keys(DOWN,DOWN,OK);
        row("TRACKS",0);
        keys(DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN);
        row("TRACKS",8);
        draw("tracks");
        keys(MORE,UP);
        draw("find-menu");
        keys(OK);
        search("FIND","",false);
        draw("find");
        digits(WONDERFUL);
        draw("digits");
        submit(WONDERFUL);
        draw("busy");
    }
    private void tracksSearch(){
        results(WONDERFUL,1,10001);
        draw("wonderful");
        backTo(WONDERFUL,"TRACKS",8);
        digits("2");
        search("FIND","2",false);
        digits(BLUE.substring(1));
        draw("words");
        submit(BLUE);
    }
    private void inspectResults(){
        results(BLUE,3,1);
        keys(UP);row("RESULTS",2);
        keys(DOWN);row("RESULTS",0);
        keys(DOWN);row("RESULTS",1);
        draw("results");
        keys(MORE);
        draw("more");
        keys(OK);
        page("DETAILS");
        check((BASE+2).equals(((MediaItem)get("details")).uri.toString()),"second hit information");
        draw("details");
        keys(BACK);
        search("RESULTS",BLUE,false);
        row("RESULTS",1);
        backTo(BLUE,"TRACKS",8);
        keys(BACK);
        row("MUSIC",3);
        digits("9");
        search("FIND","9",false);
        digits("99999");
        submit("999999");
    }
    private void multiTap(){
        results("999999",0,0);
        draw("no-hits");
        backTo("999999","MUSIC",3);
        keys(OK,DOWN,DOWN,MORE,UP,OK);
        search("FIND","",false);
        keys(KEYCODE_STAR,KEYCODE_2,KEYCODE_2,KEYCODE_5,KEYCODE_5,KEYCODE_5);
        search("FIND","bl",false);
        draw("multitap");
        submit("bl");
    }
    private void cancel(){
        results("bl",3,1);
        backTo("bl","TRACKS",2);
        digits(WONDERFUL);
        submit(WONDERFUL);
        keys(BACK);
        search("FIND",WONDERFUL,false);
    }
    private void drain() throws Exception{
        // A marker on Music's serial executor precedes the next main-thread assertion.
        ((ExecutorService)get("io")).submit(()->{}).get(20,TimeUnit.SECONDS);
        waitForIdleSync();
    }
    private void run() throws Exception{
        check(Build.HARDWARE.startsWith("ranchu"),"disposable ranchu emulator required");
        check(!SonyPlaybackService.running(),"isolated player required");
        Library rows=new Library();
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        addMonitor(guard);
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(50);
            check(stage.originalView!=null,"launcher ready");
            ui(this::setup);
            drain();ui(()->menuSearch(rows));
            drain();
            check(rows.searchedTail,"worker visited row 10001");
            ui(this::tracksSearch);
            drain();ui(this::inspectResults);
            drain();ui(this::multiTap);
            drain();ui(this::cancel);
            drain();ui(()->{
                Bundle b=search("FIND",WONDERFUL,false);
                check(b.getInt("findCount",-1)==0,"cancel discarded worker results");
                draw("cancelled");
                keys(BACK);
                row("TRACKS",2);
                keys(KEYCODE_DPAD_RIGHT);row("TRACKS",9);
                keys(KEYCODE_DPAD_LEFT);row("TRACKS",2);
                keys(BACK,DOWN,DOWN,OK,DOWN);row("STOCK",1);
                digits("6377243"); // message
                submit("6377243");
            });
            drain();ui(()->{
                check(search("RESULTS","6377243",false).getInt("findCount")==2,"stock hits");
                keys(DOWN);
                row("RESULTS",1);
                Bundle saved=app.save();
                app.pause();
                app.restore(saved);
                app.resume();
            });
            drain();ui(()->{
                row("RESULTS",1);
                check(app.save().getString("findSelected","").endsWith("drops_message"),"restored identity");
                draw("restored");
                backTo("6377243","STOCK",1);
                check(unexpected==null&&!SonyPlaybackService.running(),"unexpected exit, action or playback");
            });
        }finally{
            try{
                ui(()->{stage.home();if(app!=null)app.destroy();stage.finish();});
                if(app!=null)check(((ExecutorService)get("io")).awaitTermination(12,TimeUnit.SECONDS),"drain Music IO");
                waitForIdleSync();
                if(fixture!=null)fixture.clean();
            }finally{removeMonitor(guard);}
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();result.putString("stream","PASS "+checks+" track search checks\n");}
        catch(Throwable failure){code=1;result.putString("stream","FAIL "+android.util.Log.getStackTraceString(failure));}
        finish(code,result);
    }
}
