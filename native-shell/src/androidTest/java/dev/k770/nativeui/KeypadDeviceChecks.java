package dev.k770.nativeui;

import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import java.io.File;
import java.io.FileOutputStream;
import static android.view.KeyEvent.*;

/** Runs entirely on the UI thread, without sending messages or placing calls. */
public final class KeypadDeviceChecks {
    private final NativeLauncherActivity stage;
    private final NativeLauncherView view;
    private KeypadDeviceChecks(NativeLauncherActivity host){stage=host;view=stage.originalView;}
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private void press(int code){press(code,60);}
    private void press(int code,int duration){
        long start=SystemClock.uptimeMillis()-duration;
        stage.dispatchKeyEvent(new KeyEvent(start,start,ACTION_DOWN,code,0));
        if(duration>850)for(int repeat=1;repeat<=2;repeat++)
            stage.dispatchKeyEvent(new KeyEvent(start,start+850+repeat,ACTION_DOWN,code,repeat));
        stage.dispatchKeyEvent(new KeyEvent(start,start+duration,ACTION_UP,code,0));
    }
    private Bitmap frame(String label)throws Exception{
        Bitmap image=view.copyNativeFrame();
        require(view.renderError()==null,label+" "+view.renderError());
        File folder=new File(stage.getFilesDir(),"display-checks");
        try(FileOutputStream file=new FileOutputStream(new File(folder,"keys-"+label+".png"))){
            require(image.compress(Bitmap.CompressFormat.PNG,100,file),"PNG");
        }
        return image;
    }
    public static void verify(NativeLauncherActivity host)throws Exception{
        new KeypadDeviceChecks(host).run();
    }
    private void enter(String id){
        NativeNavigation n=stage.navigation();
        for(int i=0;i<n.entries().size();i++)if(id.equals(n.entries().get(i).id())){
            n.selectIndex(i);stage.activate();return;
        }
        throw new AssertionError("Missing "+id);
    }
    /** Use the installed app catalog but never launch anything in this check. */
    public static void verifyAppMotion(NativeLauncherActivity host,boolean grid){
        NativeLauncherView view=host.originalView;
        if(host.apps().isEmpty())throw new AssertionError("empty Android app catalog");
        view.motion.reset();view.freezeComparison(1700000000000L,0);
        try{
            Bitmap first=view.copyMotionFrame(0);
            Bitmap finalFrame=view.copyMotionFrame(550);
            require(!first.sameAs(finalFrame)&&finalFrame.sameAs(view.copyNativeFrame()),"Android app motion "+grid);
            if(grid)require(!finalFrame.sameAs(view.copyMotionFrame(1220)),"app pulse");
        }finally{view.motion.reset();view.freezeComparison(-1,-1);}
    }
    private void run()throws Exception{
        SharedPreferences prefs=stage.getSharedPreferences("sony-keypad",0);
        boolean had=prefs.contains("automatic"),before=prefs.getBoolean("automatic",false);
        boolean locked=stage.guard.locked();
        try{
            stage.home();stage.guard.restore(false);
            view.freezeComparison(1700000000000L,0);
            prefs.edit().putBoolean("automatic",false).apply();
            stage.navigation().openMain();stage.navigation().selectIndex(11);stage.activate();stage.touchTab(0);
            enter("Security_Id");frame("security");
            stage.right();require(!stage.helpText().isEmpty(),"Security Info");stage.back();
            enter("Settings_AutoKeylock_Id");
            require("keypad".equals(stage.activeApp().appId()),"automatic keylock owner");
            frame("off");press(KEYCODE_DPAD_UP);press(KEYCODE_DPAD_CENTER);
            require(prefs.getBoolean("automatic",false),"automatic enabled");
            stage.home();stage.tickGuard(true,100);
            stage.tickGuard(false,20000);stage.tickGuard(true,20001);
            require(!stage.guard.locked(),"background resets delay");
            stage.tickGuard(true,46501);
            require(stage.guard.locked(),"idle lock");
            stage.guard.interrupt();
            frame("locked");
            press(KEYCODE_DPAD_CENTER);press(KEYCODE_8);press(KEYCODE_F3);press(KEYCODE_MENU,1000);
            require(stage.number().isEmpty()&&stage.options()==null&&!stage.activityMenu().visible()
                    &&stage.navigation().screen()==NativeNavigation.Screen.HOME,"locked key suppression");
            press(KEYCODE_SOFT_RIGHT);require(stage.guard.locked(),"right alone");
            press(KEYCODE_STAR);frame("unlock");press(KEYCODE_SOFT_RIGHT);
            require(!stage.guard.locked(),"unlock");
            press(KEYCODE_STAR);frame("star");press(KEYCODE_SOFT_RIGHT);
            require(stage.guard.locked(),"manual lock");frame("key");
            press(KEYCODE_STAR);press(KEYCODE_5);press(KEYCODE_SOFT_RIGHT);
            require(stage.guard.locked(),"unrelated input cancels prompt");
            press(KEYCODE_STAR);press(KEYCODE_SOFT_RIGHT);
            stage.openSonyApp("Settings_AutoKeylock_Id",new Bundle());frame("on");
            press(KEYCODE_DPAD_DOWN);press(KEYCODE_DPAD_CENTER);
            require(!prefs.getBoolean("automatic",true),"automatic disabled");
            stage.home();
            press(KEYCODE_0,1200);require("+".equals(stage.number()),"held zero");frame("plus");
            press(KEYCODE_BACK);press(KEYCODE_2);frame("digit");
            press(KEYCODE_SOFT_RIGHT);frame("more");press(KEYCODE_DPAD_UP);
            frame("send");press(KEYCODE_DPAD_RIGHT);frame("submenu");
            press(KEYCODE_BACK);press(KEYCODE_BACK);
            require(!stage.standbyDial.visible()&&"2".equals(stage.number()),"number retained");
            press(KEYCODE_SOFT_RIGHT);press(KEYCODE_DPAD_CENTER);
            require("2".equals(stage.activeApp().save().getString("editNumber")),"save draft");
            stage.home();
            press(KEYCODE_1,1200);
            require("messages".equals(stage.activeApp().appId())&&"VOICEMAIL".equals(stage.activeApp().save().getString("page")),"review voicemail");
            stage.home();
            press(KEYCODE_2);press(KEYCODE_SOFT_RIGHT);press(KEYCODE_DPAD_DOWN);press(KEYCODE_DPAD_CENTER);
            require(stage.navigation().screen()==NativeNavigation.Screen.MAIN&&stage.number().isEmpty(),"number to main");
            stage.home();
            press(KEYCODE_POUND,1200);
            require("Sound_SetSilentMode_Id".equals(stage.activeApp().save().getString("entry")),"silent choice");
            stage.home();
            stage.openSonyApp("UISecurity_Certificates_Id",new Bundle());
            require("certificates".equals(stage.activeApp().appId()),"certificate owner");
            frame("certs");
            for(int i=0;i<3;i++){
                press(KEYCODE_SOFT_RIGHT);frame("info"+i);press(KEYCODE_BACK);
                press(KEYCODE_DPAD_CENTER);
                if(i==2){frame("client");press(KEYCODE_BACK);break;}
                frame("list"+i);
                for(int k=0;k<(i==0?8:4);k++){
                    press(KEYCODE_DPAD_CENTER);frame("cert"+i+k);
                    press(KEYCODE_DPAD_RIGHT);press(KEYCODE_DPAD_DOWN);
                    Bundle state=stage.activeApp().save();
                    require(state.getInt("scroll")>0&&state.getInt("index")==k,"certificate scroll");
                    stage.activeApp().restore(state);
                    require("DETAIL".equals(stage.activeApp().save().getString("page")),"certificate restore");
                    press(KEYCODE_BACK);press(KEYCODE_DPAD_DOWN);
                }
                press(KEYCODE_BACK);press(KEYCODE_DPAD_DOWN);
            }
            stage.home();
            stage.navigation().openMain();stage.navigation().selectIndex(11);stage.activate();stage.touchTab(0);
            enter("SetupWizardMenu_Id");enter("TipsTricks_Id");
            for(int i=0;i<9;i++){
                require(stage.activeApp().save().getInt("page",-1)==i,"tip "+i);
                frame("tip"+i);
                if(i==7||i==8){press(KEYCODE_DPAD_DOWN);press(KEYCODE_DPAD_UP);}
                if(i<8)press(KEYCODE_SOFT_LEFT);
            }
            stage.home();
        }finally{
            if(had)prefs.edit().putBoolean("automatic",before).apply();else prefs.edit().remove("automatic").apply();
            stage.home();stage.guard.restore(locked);
            view.freezeComparison(-1,-1);view.motion.reset();
        }
    }
}
