package dev.k770.nativeui;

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
import java.util.HashSet;
import java.util.Set;
import static android.view.KeyEvent.*;

/** Isolated emulator only. Launches a single explicitly checked test component. */
public final class AppCatalogDeviceTest extends Instrumentation {
    private static final String TEST="dev.k770.launcher.test";
    private static final String ID=TEST+"/dev.k770.nativeui.LaunchFixture";
    private static final String FOLDERS="android-app-folders";
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,OK=KEYCODE_DPAD_CENTER,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private volatile NativeLauncherActivity stage;
    @Override public void callActivityOnResume(android.app.Activity activity){
        super.callActivityOnResume(activity);
        if(activity instanceof NativeLauncherActivity)stage=(NativeLauncherActivity)activity;
    }
    private void recreate(){
        NativeLauncherActivity old=stage;
        ui(old::recreate);
        long end=SystemClock.uptimeMillis()+20000;
        while((stage==old||stage.originalView==null)&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
        check(stage!=old&&stage.originalView!=null,"recreated launcher");
        waitForIdleSync();
    }
    private void awaitIcons(){
        boolean[] ready={false};
        long end=SystemClock.uptimeMillis()+10000;
        do{
            ui(()->{
                try{
                    SonyApp owner=stage.activeApp();
                    java.lang.reflect.Field field=owner.getClass().getDeclaredField("icons");
                    field.setAccessible(true);
                    Bitmap[] icons=(Bitmap[])field.get(owner);
                    ready[0]=icons[0]!=null&&icons[1]!=null;
                }catch(ReflectiveOperationException e){throw new AssertionError(e);}
            });
            if(!ready[0])SystemClock.sleep(60);
        }while(!ready[0]&&SystemClock.uptimeMillis()<end);
        check(ready[0],"FaceWarp and Photo Mate icons decoded");
    }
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
    private String description(){return stage.originalView.getContentDescription().toString();}
    private void frame(String name){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=stage.originalView.copyNativeFrame();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"apps21-"+name+".png"))){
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
    private void prepare(){
        stage.home();
        stage.openApps();
        digits("946642");
        check(stage.apps().size()==2&&ID.equals(selected()),"Zinnia ranked pair");
        check(description().contains("Zinnia K770"),"accessible focus");
        frame("find");
        keys(DOWN);
        check(selected().endsWith(".ZinniaAlias"),"same package separate component");
        stage.refreshApps();
        check(selected().endsWith(".ZinniaAlias"),"refresh selection");
        keys(UP,KEYCODE_5,KEYCODE_7,KEYCODE_7,KEYCODE_0);
        check(stage.apps().size()==1&&ID.equals(selected()),"literal digits");
        keys(KEYCODE_DEL);
        check("946642577".equals(stage.appFilter()),"clear removes digit");
        keys(MORE,DOWN,OK);
        check(stage.favourite(ID),"favourite");
        frame("star");
        keys(MORE,DOWN,DOWN,DOWN,OK);
        check(stage.favouritesOnly(),"favourites");
        keys(BACK);
        check(stage.favouritesOnly()&&stage.appFilter().isEmpty()&&ID.equals(selected()),"clear search");
        keys(BACK);
        check(!stage.favouritesOnly()&&ID.equals(selected()),"remove favourites filter");
        digits("946642");
        keys(MORE,UP,UP);
        check(description().equals("Folders"),"more selection");
        frame("more");
        keys(OK,OK);
        digits("278");
        check(description().toLowerCase(java.util.Locale.ROOT).endsWith("apt"),"multi-tap name "+description());
        frame("name");
        keys(OK);
        check(description().contains("Add Zinnia K770"),"explicit add");
        frame("add");
        keys(OK,OK);
        check(!stage.appFolder().isEmpty()&&stage.apps().size()==1&&ID.equals(selected()),"folder selection");
        frame("folder");
        keys(MORE,UP,OK);
        check(stage.appGrid(),"grid");
        frame("grid");
        check(ID.equals(selected())&&stage.activeApp()==null&&stage.options()==null,"launch guard");
        keys(OK);
    }
    private void verifyReturn(){
        check(stage.hasWindowFocus()&&stage.appGrid()&&stage.apps().size()==1&&ID.equals(selected())
                &&!stage.appFolder().isEmpty(),"returned to same folder and selection");
        keys(MORE,UP,UP,OK,OK,UP,OK);
        check(description().contains("Delete folder"),"delete confirmation");
        keys(BACK,BACK,BACK);
        check(!stage.appFolder().isEmpty(),"cancel kept folder");
        keys(BACK);
        check(stage.appFolder().isEmpty()&&ID.equals(selected()),"leaving folder keeps selection");
        keys(BACK);
        check(stage.navigation().screen()==NativeNavigation.Screen.HOME,"standby");
        stage.openSonyApp("Applications",new Bundle());
        check("jme".equals(stage.activeApp().appId()),"Applications owner");
        stage.originalView.copyNativeFrame().recycle();
    }
    private void thirdRow(){
        frame("applications");
        keys(DOWN,DOWN);
        check(stage.activeApp().save().getInt("selected")==2,"third row");
        frame("third");
        keys(OK);
    }
    private void run(){
        Context base=getTargetContext();
        SharedPreferences prefs=base.getSharedPreferences("native-launcher",0);
        String folders=prefs.getString(FOLDERS,null);
        String appsKey="android-menu-applications",gamesKey="android-menu-games";
        String priorApps=prefs.getString(appsKey,null),priorGames=prefs.getString(gamesKey,null);
        Set<String> fav=prefs.getStringSet("favourites",null);
        boolean grid=prefs.getBoolean("apps-grid",false),had=prefs.contains("apps-grid");
        try{
            prefs.edit().remove(appsKey).remove(gamesKey).remove(FOLDERS).remove("favourites").remove("apps-grid").commit();
            stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            waitWindow(base.getPackageName());
            ui(this::prepare);
            waitWindow(TEST);
            log.append("PASS explicit fixture in foreground\n");
            long t=SystemClock.uptimeMillis();
            check(getUiAutomation().injectInputEvent(new KeyEvent(t,t,KeyEvent.ACTION_DOWN,BACK,0),true),"Back down");
            check(getUiAutomation().injectInputEvent(new KeyEvent(t,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,BACK,0),true),"Back up");
            waitWindow(base.getPackageName());
            waitForIdleSync();
            ui(this::verifyReturn);
            awaitIcons();
            ui(this::thirdRow);
            waitForIdleSync();
            ui(()->{
                check(stage.navigation().screen()==NativeNavigation.Screen.APPS&&stage.activeApp()==null,"third row handoff");
                digits("946642");keys(KEYCODE_DPAD_RIGHT,MORE,UP,UP,OK,OK);
                check(description().contains("New folder"),"new folder editor");
                digits("278");
            });
            recreate();
            ui(()->{
                check(stage.activeApp()!=null&&description().endsWith("Apt"),"folder draft restored");
                keys(BACK,BACK);
                check("946642".equals(stage.appFilter())&&selected().endsWith(".ZinniaAlias"),"query and exact component restored");
                keys(BACK,BACK);
                check(stage.activeApp()!=null&&"jme".equals(stage.activeApp().appId())
                        &&stage.activeApp().save().getInt("selected")==2,"return to third row");
                stage.home();
                stage.openSonyApp("Games",new Bundle());
                keys(DOWN,DOWN);
                check(stage.activeApp().save().getInt("selected")==0,"two games");
                stage.home();stage.openApps();digits("946642");
                check(ID.equals(selected()),"pin exact component");
                keys(MORE,DOWN,DOWN,DOWN,DOWN);
                check(description().equals("Add to Applications"),"Applications action");
                frame("pin");keys(OK,MORE,DOWN,DOWN,DOWN,DOWN,DOWN);
                check(description().equals("Add to Games"),"Games action");
                keys(OK);
                check(ID.equals(selected()),"pinning keeps All apps selection");
                stage.home();stage.openSonyApp("Applications",new Bundle());keys(UP);
                check(ID.equals(stage.activeApp().save().getString("component")),"Applications pin");
                frame("app-pin");
            });
            recreate();
            ui(()->{
                check(ID.equals(stage.activeApp().save().getString("component")),"pin restored");
                stage.home();stage.openSonyApp("Games",new Bundle());keys(UP);
                check(ID.equals(stage.activeApp().save().getString("component")),"game pin");
                frame("game-pin");keys(OK);
            });
            waitWindow(TEST);
            long pressed=SystemClock.uptimeMillis();
            check(getUiAutomation().injectInputEvent(new KeyEvent(pressed,pressed,KeyEvent.ACTION_DOWN,BACK,0),true),"game back down");
            check(getUiAutomation().injectInputEvent(new KeyEvent(pressed,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,BACK,0),true),"game back up");
            waitWindow(base.getPackageName());waitForIdleSync();
            ui(()->{
                check(ID.equals(stage.activeApp().save().getString("component")),"game launch return");
                keys(MORE,OK);
                AppMenuPins pins=new AppMenuPins(prefs);
                check(!pins.contains(true,ID)&&pins.contains(false,ID),"remove one shortcut");
                stage.home();stage.openApps();digits("946642");
                keys(MORE,DOWN,DOWN,DOWN,DOWN);
                check(description().equals("Remove from Applications"),"unpin action");
                keys(OK);
                check(!pins.contains(false,ID)&&ID.equals(selected()),"unpin keeps app installed");
            });
        }finally{
            if(stage!=null)ui(()->stage.finish());
            SharedPreferences.Editor restore=prefs.edit().putString(appsKey,priorApps).putString(gamesKey,priorGames).putString(FOLDERS,folders)
                    .putStringSet("favourites",fav==null?null:new HashSet<>(fav));
            if(had)restore.putBoolean("apps-grid",grid);else restore.remove("apps-grid");
            check(restore.commit(),"restore preferences");
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" Android app checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
