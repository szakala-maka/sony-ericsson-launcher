package dev.k770.nativeui.activity;

import dev.k770.nativeui.*;
import java.util.*;
import android.content.ComponentName;
import android.content.pm.ServiceInfo;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;
import static android.view.KeyEvent.*;

/** Isolated emulator only. Launches a single explicitly checked test component. */
public final class AppEventsDeviceTest extends Instrumentation {
    private static final String TEST="dev.k770.launcher.test";
    private static final String ID=TEST+"/dev.k770.nativeui.LaunchFixture";
    private static final int PANEL=KEYCODE_F3,L=KEYCODE_DPAD_LEFT,YES=KEYCODE_SOFT_LEFT;
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,OK=KEYCODE_DPAD_CENTER,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private volatile NativeLauncherActivity stage;
    private ActivityMenu menu;
    private SharedPreferences prefs,launcher;
    private static final String[] FLAGS={"app-alerts","alert-interrupt","recent-enabled","popup"};
    private final StringBuilder log=new StringBuilder();
    private int checks;

    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private void ui(Runnable work){
        Throwable[] error={null};
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private void keys(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
        }
    }
    private void digits(String s){for(int i=0;i<s.length();i++)keys(KEYCODE_0+s.charAt(i)-'0');}
    private String selected(){return stage.apps().get(stage.appSelection()).componentId;}
    private void frame(String name){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=stage.originalView.copyNativeFrame();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"events30-"+name+".png"))){
            check(stage.originalView.renderError()==null,"render "+name);
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private void waitWindow(String pkg){
        long until=SystemClock.uptimeMillis()+12000;
        while(SystemClock.uptimeMillis()<until){
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(root!=null&&pkg.contentEquals(root.getPackageName()==null?"":root.getPackageName())
                    &&(!TEST.equals(pkg)||!root.findAccessibilityNodeInfosByText("K770 app launch fixture").isEmpty()))return;
            SystemClock.sleep(80);
        }
        throw new AssertionError("Foreground did not reach "+pkg);
    }
    private void page(String expected,int tab){
        Bundle b=menu.save();
        check(expected.equals(b.getString("page"))&&b.getInt("tab")==tab,expected+" on "+tab+" got "+b);
    }
    private void prepare(){
        stage.home();menu=stage.activityMenu();
        stage.originalView.freezeComparison(1748868000000L,0);
        check(!AppAlertService.granted(stage)&&!AppAlertService.connected(),"disposable AVD without access");
        RecentApps.clear();
        RecentApps.record(stage,ID);
        Bitmap before=stage.originalView.copyNativeFrame();
        keys(PANEL,L);page("TABS",1);frame("running");
        Bitmap after=stage.originalView.copyNativeFrame();
        int dark=0;
        for(int y=7;y<23;y++)for(int x=114;x<195;x++)
            if(before.getPixel(x,y)!=after.getPixel(x,y)&&android.graphics.Color.red(after.getPixel(x,y))<125)dark++;
        before.recycle();after.recycle();
        check(dark>24,"time visible above the Activity menu");
        keys(MORE);page("RECENT",1);frame("off");
        keys(OK);check(!prefs.getBoolean("recent-enabled",false),"centre cannot enable");
        keys(YES);check(prefs.getBoolean("recent-enabled",false),"turn on");frame("empty");
        keys(BACK,L);page("TABS",0);frame("events");
        keys(MORE);page("ALERT_SETTINGS",0);frame("settings");
        check(!prefs.getBoolean("app-alerts",false)&&!prefs.getBoolean("alert-interrupt",false),"opt-in defaults");
        keys(OK,DOWN,DOWN,OK);frame("explain");
        check(prefs.getBoolean("app-alerts",false),"enable local counts");
        check(!AppAlertService.granted(stage),"no automatic setting change");
        keys(BACK,DOWN,OK);frame("interrupt");
        check(prefs.getBoolean("alert-interrupt",false),"standby alerts enabled");
        Bundle copy=menu.save();
        menu.hide();menu.restore(copy);page("ALERT_SETTINGS",0);
        keys(BACK);page("TABS",0);keys(BACK);
        stage.openApps();digits("946642");
        check(stage.apps().size()==2&&ID.equals(selected()),"two fixture aliases");
        keys(MORE,UP,UP,UP);
        check("App alerts".equals(stage.options().get(stage.optionSelection())),"catalog action");
        frame("catalog");
        keys(OK);
        check(stage.activeApp()!=null&&"events".equals(stage.activeApp().appId()),"catalog to setup");
        Bundle app=stage.activeApp().save();
        check(TEST.equals(app.getBundle("alerts").getString("package")),"package focus");
        keys(OK);
        check(Collections.singleton(TEST).equals(prefs.getStringSet("alert-packages",null)),"single package");
        frame("choose");keys(BACK);frame("enabled");keys(BACK);
        log.append("PASS independent opt-ins, package chooser, explanation and restoration\n");
    }
    private void badges(){
        check(stage.activeApp()==null&&ID.equals(selected()),"return to catalog");
        menu.appEvents(Collections.singletonMap(TEST,12),true);
        check(menu.appAlerts()==12&&menu.badge(TEST)==12&&!menu.visible(),"aliases count once");
        frame("list");
        keys(MORE,UP,OK);check(stage.appGrid(),"grid enabled");frame("grid");
        stage.home();
        menu.appEvents(Collections.emptyMap(),false);
        keys(KEYCODE_STAR,MORE);check(!stage.eventsAllowed(),"keyguard locked");
        menu.appEvents(Collections.singletonMap(TEST,3),true);
        check(!menu.visible(),"do not interrupt lock");
        keys(KEYCODE_STAR,MORE);check(stage.eventsAllowed(),"unlocked");
        menu.events(new EventFeed.Snapshot(2,33,1,55),false,true);frame("status");
        menu.appEvents(Collections.singletonMap(TEST,4),true);
        page("ALERT",0);frame("popup");
        keys(OK);page("TABS",0);frame("summary");
        keys(DOWN,DOWN);frame("selected");
        check(menu.save().getIntArray("rows")[0]==2,"third event");
        menu.events(new EventFeed.Snapshot(0,0,1,55),false,true);
        check(menu.save().getIntArray("rows")[0]==1,"preserve component after reorder");
        menu.appEvents(Collections.emptyMap(),false);
        page("NOTICE",0);keys(OK);page("TABS",0);
        check(stage.activeApp()==null,"vanished selection did not open a neighbour");
        keys(BACK);
        menu.events(new EventFeed.Snapshot(0,0,0,0),false,true);
        stage.openSonyApp("Settings_RightNow_Id",new Bundle());
        check(stage.activeApp()!=null,"Sony events opened");frame("original");
        keys(MORE);frame("android");keys(UP,OK);
        check(!prefs.getBoolean("alert-interrupt",false),"disable pop-up");
        keys(BACK,BACK);
        log.append("PASS badges, keyguard, foreground alert, stable focus and disappearing alert\n");
    }
    private void launchEvent(){
        check(stage.activeApp()==null,"exit events");
        stage.home();
        check(stage.hasWindowFocus(),"launcher focused");
        menu.appEvents(Collections.singletonMap(TEST,1),true);
        check(!menu.visible(),"silent count");
        keys(PANEL,L,L);page("TABS",0);frame("single");
        check(menu.texts()==0&&menu.missed()==0&&menu.appAlerts()==1,"only test app");
        check(stage.shortcutApps().stream().filter(a->a.packageName.equals(TEST)).allMatch(
                a->ID.equals(a.componentId)||(TEST+"/dev.k770.nativeui.ZinniaAlias").equals(a.componentId)),"test components");
        keys(OK);check(!menu.visible(),"app launch");
    }
    private void returnFromFixture(){
        waitWindow(TEST);
        long now=SystemClock.uptimeMillis();
        check(getUiAutomation().injectInputEvent(new KeyEvent(now,now,KeyEvent.ACTION_DOWN,BACK,0),true),"Back down");
        check(getUiAutomation().injectInputEvent(new KeyEvent(now,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,BACK,0),true),"Back up");
        waitWindow(stage.getPackageName());waitForIdleSync();
    }
    private void recent(){
        check(menu.appAlerts()==0&&!AppAlertService.granted(stage),"drop counts on pause");
        keys(PANEL,L,MORE);page("RECENT",1);frame("recent");
        keys(MORE);frame("more");keys(DOWN,OK);frame("clear");keys(MORE);
        page("RECENT",1);keys(OK);
        check(!menu.visible(),"reopen recent app");
    }
    private void finishCheck(){
        keys(PANEL,L,MORE,MORE,OK);frame("removed");
        keys(MORE,OK);
        check(!prefs.getBoolean("recent-enabled",true),"disabled after removing only entry");
        keys(BACK,L,MORE,OK);
        check(!prefs.getBoolean("app-alerts",true),"turn off");
        check(!AppAlertService.granted(stage)&&!AppAlertService.connected(),"access remains off");
        stage.home();
        log.append("PASS explicit test component launch, recent return, remove and turn off\n");
    }
    private void run() throws Exception{
        Context base=getTargetContext();
        ServiceInfo service=base.getPackageManager().getServiceInfo(new ComponentName(base,AppAlertService.class),0);
        check(!service.exported&&"android.permission.BIND_NOTIFICATION_LISTENER_SERVICE".equals(service.permission),"listener boundary");
        prefs=SonyEventsApp.prefs(base);launcher=base.getSharedPreferences("native-launcher",0);
        Map<String,?> saved=prefs.getAll();
        boolean hadGrid=launcher.contains("apps-grid"),grid=launcher.getBoolean("apps-grid",false);
        try{
            SharedPreferences.Editor clean=prefs.edit().remove("alert-packages");
            for(String key:FLAGS)clean.remove(key);
            check(clean.commit()&&launcher.edit().putBoolean("apps-grid",false).commit(),"fixture prefs");
            stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            waitWindow(base.getPackageName());
            ui(this::prepare);waitForIdleSync();
            ui(this::badges);waitForIdleSync();
            ui(this::launchEvent);returnFromFixture();
            ui(this::recent);returnFromFixture();ui(this::finishCheck);
        }finally{
            ui(()->{RecentApps.clear();if(stage!=null){stage.home();stage.finish();}});
            waitForIdleSync();
            SharedPreferences.Editor restore=prefs.edit();
            for(String key:FLAGS)if(saved.containsKey(key))restore.putBoolean(key,(Boolean)saved.get(key));else restore.remove(key);
            @SuppressWarnings("unchecked") Set<String> packages=(Set<String>)saved.get("alert-packages");
            check(restore.putStringSet("alert-packages",packages).commit(),"restore event flags");
            check((hadGrid?launcher.edit().putBoolean("apps-grid",grid):launcher.edit().remove("apps-grid")).commit(),"restore grid");
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" app event checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
