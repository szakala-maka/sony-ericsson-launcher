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
    private void wizard(String screen)throws Exception{
        Bundle saved=stage.activeApp().save().getBundle("setup");
        require(saved!=null&&screen.equals(saved.getString("screen")),"Expected setup "+screen+" got "+saved);
        frame("setup"+screen.replace("_",""));
    }
    private void flight()throws Exception{
        SharedPreferences pref=stage.getSharedPreferences("sony-flight",0);
        boolean saved=pref.getBoolean("show",false),had=pref.contains("show");
        try{
            pref.edit().putBoolean("show",false).apply();
            stage.openSonyApp("FlightMode_Id",new Bundle());frame("flightoff");
            press(KEYCODE_DPAD_DOWN);frame("flightpending");
            require(!pref.getBoolean("show",false),"pending flight preference");
            press(KEYCODE_DPAD_CENTER);
            require(dev.k770.nativeui.settings.FlightMenu.enabled(stage),"show at startup");
            stage.openSonyApp("FlightMode_Id",new Bundle());frame("flighton");
            require(stage.activeApp().save().getBundle("flight").getInt("choice")==1,"remember flight preference");
            Bundle cold=new Bundle();cold.putBoolean("startup",true);
            stage.openSonyApp("FlightMode_Id",cold);
            int current=stage.activeApp().save().getBundle("flight").getInt("choice");
            frame("startphone");press(KEYCODE_SOFT_RIGHT);frame("flightinfo");
            press(KEYCODE_BACK);view.motion.reset();
            Bitmap first=view.copyMotionFrame(0);
            press(KEYCODE_DPAD_DOWN);view.copyMotionFrame(1);
            Bitmap travel=view.copyMotionFrame(90),last=view.copyMotionFrame(250);
            require(!first.sameAs(travel)&&!last.sameAs(travel),"flight highlight travel");
            frame("startother");press(KEYCODE_DPAD_CENTER);frame("flightreview");
            require(!stage.activeApp().drawsOverStatus(),"flight confirmation");
            stage.activeApp().restore(stage.activeApp().save());
            require(stage.activeApp().drawsOverStatus(),"discard flight review");
            require((android.provider.Settings.Global.getInt(stage.getContentResolver(),"airplane_mode_on",0)!=0)==(current!=0),"radio unchanged");
        }finally{
            if(had)pref.edit().putBoolean("show",saved).apply();else pref.edit().remove("show").apply();
            stage.home();
        }
    }
    private void setup()throws Exception{
        PhoneLanguage language=view.artwork.language;
        SharedPreferences prefs=stage.getSharedPreferences("sony-language",0);
        String old=prefs.getString("selected",null);
        int original=language.selected();
        try{
            language.select(1);
            stage.home();stage.navigation().openMain();stage.navigation().selectIndex(11);stage.activate();stage.touchTab(0);
            enter("SetupWizardMenu_Id");frame("wizardmenu");enter("SetupWizard_Id");wizard("LANGUAGE");
            view.motion.reset();
            require(!view.copyMotionFrame(0).sameAs(view.copyMotionFrame(600)),"language list stagger");
            press(KEYCODE_DPAD_CENTER);wizard("TIME_QUESTION");
            press(KEYCODE_SOFT_LEFT);wizard("TIME");press(KEYCODE_SOFT_RIGHT);frame("wizardformat");press(KEYCODE_BACK);
            press(KEYCODE_DPAD_UP);press(KEYCODE_SOFT_LEFT);frame("wizardreview");
            Bundle review=stage.activeApp().save();
            require("TIME".equals(review.getBundle("setup").getString("screen")),"never replay clock write");
            stage.activeApp().restore(review);wizard("TIME");
            press(KEYCODE_BACK);wizard("TIME_QUESTION");press(KEYCODE_SOFT_RIGHT);wizard("SIM");
            press(KEYCODE_SOFT_LEFT);wizard("CONTACTS");press(KEYCODE_BACK);wizard("SIM");
            press(KEYCODE_SOFT_RIGHT);
            int i=0;
            for(String key:new String[]{"BACK_KEY","LONG_BACK","CLEAR_KEY"}){
                wizard(key);
                Bitmap start=view.copyMotionFrame(0);
                Bitmap middle=view.copyMotionFrame(new int[]{2600,2400,2700}[i]);
                require(view.renderError()==null&&!start.sameAs(middle),"moving "+key);
                try(FileOutputStream file=new FileOutputStream(new File(stage.getFilesDir(),"display-checks/keys-demo"+i+".png"))){
                    require(middle.compress(Bitmap.CompressFormat.PNG,100,file),"demo image");
                }
                require(start.sameAs(view.copyMotionFrame(new int[]{5500,7500,5500}[i])),"loop "+key);
                // Export actual 100 ms Canvas samples for a complete independent pixel comparison.
                int count=i==1?71:51;
                int[] region=new int[233*110];
                java.nio.ByteBuffer bytes=java.nio.ByteBuffer.allocate(region.length*4);
                File samples=new File(stage.getFilesDir(),"display-checks/setup"+i+".argb");
                try(FileOutputStream file=new FileOutputStream(samples)){
                    for(int tick=0;tick<count;tick++){
                        Bitmap image=view.copyMotionFrame((i==1?7500:5500)+100L*tick);
                        require(view.renderError()==null,key+" frame "+tick);
                        image.getPixels(region,0,233,3,65,233,110);
                        image.recycle();
                        bytes.asIntBuffer().put(region);
                        file.write(bytes.array());
                    }
                }
                stage.activeApp().restore(stage.activeApp().save());wizard(key);
                press(KEYCODE_SOFT_LEFT);i++;
            }
            wizard("DONE");stage.home();
            stage.openSonyApp("ReadyToRun",new Bundle());wizard("DOWNLOAD");press(KEYCODE_SOFT_LEFT);wizard("LINKS");
            press(KEYCODE_BACK);wizard("DOWNLOAD");stage.home();
            stage.openSonyApp("Settings_Status_Id",new Bundle());require("status".equals(stage.activeApp().appId()),"status owner");
            frame("status");press(KEYCODE_SOFT_RIGHT);frame("statusmore");press(KEYCODE_DPAD_CENTER);frame("statusdetails");
            press(KEYCODE_BACK);stage.home();
            for(int index=2;index<=6;index++){
                stage.openSonyApp("SetupWizard_Id",new Bundle());
                press(KEYCODE_DPAD_DOWN);press(KEYCODE_DPAD_CENTER);
                require(language.selected()==index,"selected language "+index);
                require(new PhoneLanguage(stage,view.artwork.resources).selected()==index,"persistent language");
                frame("question"+index);
                stage.home();stage.navigation().openMain();stage.navigation().selectIndex(11);stage.activate();stage.touchTab(0);
                frame("general"+index);
                enter("SetupWizardMenu_Id");
                require(language.title(stage.navigation().currentTitleSymbol()).equals(language.slot(3757)),"original translated menu");
                frame("menu"+index);enter("TipsTricks_Id");
                for(int p=0;p<9;p++){
                    if(p==8)frame("camera"+index);else view.copyNativeFrame();
                    require(view.renderError()==null,"translated tip "+p+" language "+index);
                    press(KEYCODE_DPAD_DOWN);press(KEYCODE_DPAD_UP);
                    if(p!=8)press(KEYCODE_SOFT_LEFT);
                }
                stage.home();
            }
        }finally{
            stage.home();language.select(original);
            if(old==null)prefs.edit().remove("selected").apply();
        }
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
            stage.home();setup();flight();
        }finally{
            if(had)prefs.edit().putBoolean("automatic",before).apply();else prefs.edit().remove("automatic").apply();
            stage.home();stage.guard.restore(locked);
            view.freezeComparison(-1,-1);view.motion.reset();
        }
    }
}
