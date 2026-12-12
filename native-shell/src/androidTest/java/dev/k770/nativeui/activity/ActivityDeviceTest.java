package dev.k770.nativeui.activity;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.KeyEvent;
import static android.view.KeyEvent.*;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Offline LCD and storage integration. Use the launcher host but isolate preferences and wallpaper writes. */
public final class ActivityDeviceTest extends Instrumentation {
    private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private int checks;

    private interface Step {void run()throws Exception;}
    private void ui(Step work)throws Exception{
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error.set(e);}});
        if(error.get()!=null)throw new AssertionError(error.get());
    }
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private Bitmap frame(String label)throws Exception{
        Bitmap b=stage.originalView.copyNativeFrame();
        check(stage.originalView.renderError()==null,label+" "+stage.originalView.renderError());
        File dir=new File(stage.getFilesDir(),"activity-checks");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("fixture dir");
        try(FileOutputStream file=new FileOutputStream(new File(dir,label+".png"))){
            check(b.compress(Bitmap.CompressFormat.PNG,100,file),"PNG export");
        }
        return b;
    }
    private static final int PANEL=KEYCODE_F3,U=KEYCODE_DPAD_UP,D=KEYCODE_DPAD_DOWN,L=KEYCODE_DPAD_LEFT,
            R=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private void keys(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(ACTION_UP,code));
        }
    }
    private void page(String expected,int tab){
        Bundle state=stage.activityMenu().save();
        check(expected.equals(state.getString("page"))&&tab==state.getInt("tab"),expected+" "+tab+" got "+state);
    }
    private void run()throws Exception{
        Context base=getTargetContext();
        SharedPreferences prefs=SonyEventsApp.prefs(base);
        String old=prefs.getString("shortcuts",null);
        boolean saved=prefs.contains("popup"),popup=prefs.getBoolean("popup",false);
        prefs.edit().remove("shortcuts").remove("popup").commit();
        try{
            stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            long end=SystemClock.elapsedRealtime()+90000;
            boolean[] ready={false};
            do{
                ui(()->ready[0]=stage.activityMenu()!=null);
                if(ready[0])break;
                SystemClock.sleep(120);
            }while(SystemClock.elapsedRealtime()<end);
            check(ready[0],"launcher ready");
            ui(()->{
                stage.home();
                ActivityMenu menu=stage.activityMenu();
                menu.stop();
                stage.originalView.freezeComparison(1700000000000L,0);
                keys(PANEL);page("TABS",2);frame("shortcuts");
                keys(L);page("TABS",1);frame("running");
                keys(L);page("TABS",0);frame("events");
                keys(L);page("TABS",3);frame("internet");
                keys(L,MORE);page("MORE",2);frame("more");
                keys(D,OK);page("MOVE",2);frame("move");
                keys(D,OK);check(new ShortcutList(prefs).get(1).equals("BlueTooth_Settings"),"move saved");
                keys(MORE,D,OK,U,OK);check(new ShortcutList(prefs).get(0).equals("BlueTooth_Settings"),"move back");
                keys(U);frame("new-shortcut");keys(MORE);page("ANDROID",2);
                keys(BACK,OK);page("PICKER",2);frame("picker");
                keys(R,D,MORE);page("TABS",2);
                ShortcutList list=new ShortcutList(prefs);
                check(list.size()==9&&list.get(0).startsWith("menu:"),"added");
                OriginalMenu.Entry added=stage.navigation().entryAtPath(list.get(0).substring(5));
                check("MenuItem_SetTemporaryAlarm".equals(added.id()),"Alarms got "+added.id());
                frame("added");keys(PANEL,PANEL,MORE,OK);page("DELETE",2);frame("delete");
                Bundle deleting=menu.save();keys(BACK);menu.restore(deleting);page("TABS",2);
                check(new ShortcutList(prefs).size()==9,"cancel retained");
                keys(MORE,OK,OK);check(new ShortcutList(prefs).size()==8,"only shortcut removed");
                keys(D,D,D,D,OK);
                check(stage.activeApp()!=null&&"demo".equals(stage.activeApp().appId()),"Demo tour");
                frame("demo");keys(PANEL,L);frame("active");keys(OK);
                check(!menu.visible()&&"demo".equals(stage.activeApp().appId()),"resume prompt");
                keys(PANEL,BACK);check(!menu.visible()&&stage.activeApp()!=null,"single Back");
                stage.home();stage.openSonyApp("Settings_RightNow_Id",new Bundle());
                check("events".equals(stage.activeApp().appId()),"event settings");frame("event-setting");
                keys(D,OK);
                check(SonyEventsApp.popup(base),"popup saved");
            });
            waitForIdleSync();
            ui(()->{
                stage.home();
                ActivityMenu menu=stage.activityMenu();
                EventFeed.Snapshot sample=new EventFeed.Snapshot(2,55,1,77);
                check(!sample.newer(null,true),"initial");
                check(!sample.newer(sample,true),"unchanged");
                check(sample.newer(new EventFeed.Snapshot(0,0,1,77),true),"new text");
                check(!sample.newer(new EventFeed.Snapshot(0,0,1,77),false),"alerts off");
                check(!sample.newer(new EventFeed.Snapshot(-1,0,-1,0),true),"permission change");
                menu.events(sample,true,false);check(!menu.visible(),"unfocused");
                menu.events(sample,true,true);page("ALERT",0);frame("popup");
                keys(OK);page("TABS",0);frame("sample");keys(BACK);
                prefs.edit().putBoolean("popup",false).apply();
                menu.events(sample,true,true);page("TABS",0);keys(BACK);
                stage.openSonyApp("DemoMode_Id",new Bundle());
                menu.events(sample,true,true);check(!menu.visible(),"no interrupt");
                stage.home();
                keys(PANEL,U,U,MORE,OK,OK);
                check(new ShortcutList(prefs).find("main")<0,"remove Main menu");
                keys(D,OK);page("PICKER",2);frame("restore-main");
                keys(KEYCODE_CLEAR);page("TABS",2);
                check(new ShortcutList(prefs).get(0).equals("main"),"add Main menu");
                keys(OK);check(stage.navigation().screen()==NativeNavigation.Screen.MAIN,"open Main menu");stage.home();
            });
            ActivityMonitor browser=addMonitor("dev.k770.nativeui.imaging.NativeBrowserActivity",null,true);
            try{
                for(int i=0;i<3;i++){
                    int row=i;
                    ui(()->{keys(PANEL,R);for(int j=0;j<row;j++)keys(D);keys(OK);});
                    check(browser.getHits()==i+1,"intercept browser "+i);
                }
            }finally{removeMonitor(browser);}
        }finally{
            if(stage!=null)ui(()->stage.finish());
            SharedPreferences.Editor restore=prefs.edit().putString("shortcuts",old);
            if(saved)restore.putBoolean("popup",popup);else restore.remove("popup");
            restore.commit();
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" Activity checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
