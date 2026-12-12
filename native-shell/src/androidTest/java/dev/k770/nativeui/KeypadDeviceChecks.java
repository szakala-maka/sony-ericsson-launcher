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
        return capture(label,view.copyNativeFrame());
    }
    private Bitmap capture(String label,Bitmap image)throws Exception{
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
    private void digits(String keys){
        for(int i=0;i<keys.length();i++)press(KEYCODE_0+keys.charAt(i)-'0');
    }
    private void sms(){
        stage.home();Bundle args=new Bundle();args.putString("body","");
        stage.openSonyApp("Msg_WriteNew",args);
        body("");
    }
    private void body(String expected){
        Bundle b=stage.activeApp().save();
        require("BODY".equals(b.getString("page")),"lost SMS body "+b.getString("page"));
        String got=b.getBundle("body").getString("text");
        require(expected.equals(got),"synthetic SMS expected ["+expected+"] got ["+got+"]");
    }
    private void down(int n){for(int i=0;i<n;i++)press(KEYCODE_DPAD_DOWN);}
    private void writingOptions(){
        press(KEYCODE_SOFT_RIGHT);down(3);press(KEYCODE_DPAD_CENTER);
    }
    @SuppressWarnings("unchecked")
    private static void restorePreferences(SharedPreferences prefs,java.util.Map<String,?> saved){
        SharedPreferences.Editor edit=prefs.edit().clear();
        for(String key:saved.keySet()){
            Object value=saved.get(key);
            if(value instanceof String)edit.putString(key,(String)value);
            else if(value instanceof Integer)edit.putInt(key,(Integer)value);
            else if(value instanceof Long)edit.putLong(key,(Long)value);
            else if(value instanceof Boolean)edit.putBoolean(key,(Boolean)value);
            else if(value instanceof Float)edit.putFloat(key,(Float)value);
            else edit.putStringSet(key,(java.util.Set<String>)value);
        }
        edit.apply();
    }
    private void writing()throws Exception{
        stage.home();
        SharedPreferences p=stage.getSharedPreferences("sony-writing",0);
        SharedPreferences smsPrefs=stage.getSharedPreferences("sony_messages",0);
        SharedPreferences org=stage.getSharedPreferences("sony-organizer-ui",0);
        java.util.Map<String,?> saved=p.getAll(),journal=smsPrefs.getAll(),session=org.getAll();
        try{
            p.edit().clear().apply();
            stage.openSonyApp("Settings_InputLanguage_Id",new Bundle());frame("writing");
            view.motion.reset();
            for(int i=0;i<=10;i++)capture("reveal"+i,view.copyMotionFrame(i*45));
            require(view.copyMotionFrame(550).sameAs(view.copyNativeFrame()),"writing reveal settled");
            press(KEYCODE_DPAD_CENTER);down(1);press(KEYCODE_DPAD_CENTER);down(1);frame("writingmarks");
            press(KEYCODE_BACK);stage.home();
            require(!p.contains("enabled"),"cancel writing marks");
            stage.openSonyApp("Settings_InputLanguage_Id",new Bundle());
            press(KEYCODE_DPAD_CENTER);down(1);press(KEYCODE_DPAD_CENTER);press(KEYCODE_SOFT_RIGHT);
            require(p.getInt("enabled",0)==124&&p.getInt("active",-1)==2,"saved marks");
            sms();press(KEYCODE_POUND,1100);body("");frame("writingfiltered");
            press(KEYCODE_BACK);digits("2");body(KeypadLetters.group(2,2,true).substring(0,1));
            p.edit().clear().apply();sms();
            press(KEYCODE_POUND,1100);frame("writingpicker");body("");
            view.motion.reset();Bitmap at=view.copyMotionFrame(0);
            down(1);
            for(int i=0;i<5;i++)capture("picker"+i,view.copyMotionFrame(5+i*20));
            Bitmap mid=capture("picker5",view.copyMotionFrame(105));
            for(int i=6;i<10;i++)capture("picker"+i,view.copyMotionFrame(5+i*20));
            Bitmap end=capture("picker10",view.copyMotionFrame(205));
            require(!at.sameAs(mid)&&!mid.sameAs(end),"picker motion");
            press(KEYCODE_DPAD_CENTER);digits("4");body(KeypadLetters.group(1,4,true).substring(0,1));
            sms();press(KEYCODE_POUND,720);down(2);press(KEYCODE_DPAD_CENTER);
            digits("2");body(KeypadLetters.group(3,2,true).substring(0,1));frame("arabic");
            sms();press(KEYCODE_POUND,1100);down(2);frame("writingstandard");press(KEYCODE_DPAD_CENTER);
            for(int i=0;i<5;i++)press(KEYCODE_POUND);
            body("*");frame("separators");
            sms();press(KEYCODE_POUND,1100);down(1);frame("writingnumbers");press(KEYCODE_DPAD_CENTER);
            digits("222");body("222");frame("numbers");
            p.edit().clear().apply();sms();
            writingOptions();frame("writingoptions");press(KEYCODE_SOFT_RIGHT);frame("writinginfo");press(KEYCODE_BACK);down(1);press(KEYCODE_DPAD_CENTER);frame("dictionary");
            press(KEYCODE_DPAD_UP);press(KEYCODE_DPAD_CENTER);
            require(p.getBoolean("dictionary",false),"dictionary enabled");
            digits("43556");body("Hello");frame("hello");
            press(KEYCODE_DPAD_CENTER);body("Hello");
            press(KEYCODE_POUND);body("Hello ");digits("4663");body("Hello good");
            down(1);body("Hello home");frame("homecandidate");
            press(KEYCODE_DPAD_CENTER);Bundle draft=stage.activeApp().save();
            stage.activeApp().restore(draft);body("Hello home");
            press(KEYCODE_POUND,1100);press(KEYCODE_BACK);body("Hello home");
            writingOptions();down(2);press(KEYCODE_DPAD_CENTER);press(KEYCODE_DPAD_CENTER);
            digits("29");frame("spell");press(KEYCODE_SOFT_LEFT);frame("mywords");
            require("aw".equals(p.getString("words0","")),"add My words");
            press(KEYCODE_DPAD_CENTER);press(KEYCODE_DPAD_CENTER);digits("3");press(KEYCODE_SOFT_LEFT);
            require("awd".equals(p.getString("words0","")),"edit My words");
            press(KEYCODE_DPAD_CENTER);down(1);press(KEYCODE_DPAD_CENTER);press(KEYCODE_DPAD_UP);press(KEYCODE_DPAD_CENTER);
            require(p.getString("words0","?").isEmpty(),"delete My words");
            press(KEYCODE_BACK);press(KEYCODE_BACK);body("Hello home");
            sms();press(KEYCODE_4,1100);body("4");
            sms();digits("43556");press(KEYCODE_DEL);body("Hell");digits("6");body("Hello");
            press(KEYCODE_DPAD_CENTER);
            writingOptions();down(3);press(KEYCODE_DPAD_CENTER);press(KEYCODE_DPAD_UP);press(KEYCODE_DPAD_CENTER);
            require(p.getBoolean("next",false),"next word on");
            writingOptions();down(4);press(KEYCODE_DPAD_CENTER);down(1);press(KEYCODE_DPAD_CENTER);
            require(!p.getBoolean("suggestions",true),"hide suggestions");
            p.edit().putBoolean("suggestions",true).apply();
            for(int i=1;i<=4;i++){
                p.edit().putInt("active",i).apply();sms();
                digits(new String[]{"","6374222","564236","86233","564246"}[i]);
                body(new String[]{"","Merhaba","\u041f\u0440\u0438\u0432\u0435\u0442","\u0645\u0631\u062d\u0628\u0627","\u041f\u0440\u0438\u0432\u0456\u0442"}[i]);
                frame("words"+i);
            }
            p.edit().putInt("active",0).apply();
            stage.home();stage.openSonyApp("Menu_ViewNotes",new Bundle());
            if(!stage.activeApp().writingKeys())press(KEYCODE_DPAD_CENTER);
            require(stage.activeApp().writingKeys(),"notes editor");
            digits("43556");frame("noteprediction");
            require("Hello".equals(stage.activeApp().save().getBundle("editor").getString("text")),"note prediction");
            press(KEYCODE_POUND,1100);frame("notepicker");press(KEYCODE_BACK);press(KEYCODE_BACK);
        }finally{
            stage.home();view.motion.reset();
            restorePreferences(p,saved);restorePreferences(smsPrefs,journal);restorePreferences(org,session);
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
            stage.home();setup();flight();writing();
        }finally{
            if(had)prefs.edit().putBoolean("automatic",before).apply();else prefs.edit().remove("automatic").apply();
            stage.home();stage.guard.restore(locked);
            view.freezeComparison(-1,-1);view.motion.reset();
        }
    }
}
