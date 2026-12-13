package dev.k770.nativeui.display;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.KeyEvent;
import dev.k770.nativeui.shortcuts.SonyShortcutsApp;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/** Offline LCD and storage integration. Use the launcher host but isolate preferences and wallpaper writes. */
public final class DisplayDeviceTest extends Instrumentation {
    private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private int checks;
    private boolean testSystem;
    private interface Step {void run()throws Exception;}
    private void ui(Step work)throws Exception{
        AtomicReference<Throwable> error=new AtomicReference<>();
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error.set(e);}});
        if(error.get()!=null)throw new AssertionError(error.get());
    }
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    private void ready(String page)throws Exception{
        long end=SystemClock.elapsedRealtime()+90000;
        String[] actual={""};
        do{
            ui(()->actual[0]=stage.originalView==null?"LOADING":stage.activeApp()==null?"HOME":stage.activeApp().save().getString("page",""));
            if(page.equals(actual[0]))return;
            if("NOTICE".equals(actual[0]))throw new AssertionError("Unexpected notice instead of "+page);
            SystemClock.sleep(80);
        }while(SystemClock.elapsedRealtime()<end);
        throw new AssertionError("Waiting for "+page+" saw "+actual[0]);
    }
    private Bitmap frame(String label)throws Exception{
        return export(label,stage.originalView.copyNativeFrame());
    }
    private Bitmap sample(String label,int millis)throws Exception{
        return export("display-"+label,MotionDeviceChecks.display(stage.originalView,millis));
    }
    private Bitmap export(String label,Bitmap b)throws Exception{
        check(stage.originalView.renderError()==null,label+" "+stage.originalView.renderError());
        File dir=new File(stage.getFilesDir(),"display-checks");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("fixture dir");
        try(FileOutputStream file=new FileOutputStream(new File(dir,label+".png"))){
            check(b.compress(Bitmap.CompressFormat.PNG,100,file),"PNG export");
        }
        return b;
    }
    private void open(String id,String expected)throws Exception{
        stage.home();stage.openSonyApp(id,new Bundle());
        check(stage.activeApp()!=null&&expected.equals(stage.activeApp().appId()),id);
        frame(id);
    }
    private void press(int code){
        stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
        stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
    }
    private void shortcuts()throws Exception{
        SharedPreferences keys=stage.getSharedPreferences("standby-shortcuts-v1",0);
        SharedPreferences launcher=stage.getSharedPreferences("native-launcher",0);
        String previous=keys.getString("key1",null);
        boolean grid=launcher.getBoolean("apps-grid",false),hadGrid=launcher.contains("apps-grid");
        List<Intent> outgoing=new ArrayList<>();
        ActivityMonitor blocker=new ActivityMonitor(){
            @Override public ActivityResult onStartActivity(Intent intent){
                outgoing.add(new Intent(intent));return new ActivityResult(Activity.RESULT_CANCELED,null);
            }
        };
        addMonitor(blocker);
        try{
            keys.edit().remove("key1").apply();
            open("SetShortcuts_Id","shortcuts");
            press(KeyEvent.KEYCODE_DPAD_DOWN);
            stage.activate();frame("shortcut-picker");
            SonyApp app=stage.activeApp();
            check("MENU".equals(app.save().getString("page")),"edit opens desktop");
            stage.activate();frame("shortcut-messaging");
            Bundle saved=app.save();
            stage.back();stage.back();
            check("apps".equals(SonyShortcutsApp.target(stage,1)),"cancel leaves direction alone");
            app.restore(saved);
            check(saved.getString("path").equals(app.save().getString("path")),"picker restore");
            stage.back();stage.right();
            check(SonyShortcutsApp.target(stage,1).startsWith("menu:"),"assignment");
            check(outgoing.isEmpty()&&stage.activeApp()==app,"assignment cannot open target");
            frame("shortcut-assigned");
            stage.home();press(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(stage.navigation().currentOwner()!=null&&"Messaging".equals(stage.navigation().currentOwner().id()),"assigned Sony folder");
            stage.home();open("SetShortcuts_Id","shortcuts");
            press(KeyEvent.KEYCODE_DPAD_DOWN);stage.activate();stage.activate();
            String leafPath=stage.activeApp().save().getString("path");
            check(leafPath.contains("LIST"),"nested chooser");
            stage.right();
            String path=SonyShortcutsApp.target(stage,1).substring(5);
            NativeNavigation nav=stage.newShortcutPicker();
            check(nav.focusEntry(path)&&nav.selectedEntry().xml.path.equals(path),"exact nested route");
            String state=nav.saveState();
            check(!nav.focusEntry(path+"-stale")&&state.equals(nav.saveState()),"stale shortcut cannot move focus");
            int reached=0;
            for(NativeNavigation.ProfileDecision d:nav.profileDecisions()){
                if(d.included&&nav.focusEntry(d.entryPath)){
                    check(nav.selectedEntry().xml.path.equals(d.entryPath),"path "+d.entryId);reached++;
                }
            }
            check(reached>200,"menu tree reachable");
            stage.right();press(KeyEvent.KEYCODE_DPAD_DOWN);stage.activate();
            frame("shortcut-apps");
            List<NativeAndroidBridge.App> installed=stage.shortcutApps();
            check(!installed.isEmpty(),"installed apps");
            stage.activate();
            check(outgoing.isEmpty(),"Android assignment cannot launch");
            String selected=SonyShortcutsApp.target(stage,1);
            check(selected.equals("app:"+installed.get(0).componentId),"component assignment");
            stage.home();press(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(outgoing.size()==1&&Intent.ACTION_MAIN.equals(outgoing.get(0).getAction())
                    &&outgoing.get(0).hasCategory(Intent.CATEGORY_LAUNCHER)
                    &&selected.equals("app:"+outgoing.get(0).getComponent().flattenToString()),"intercepted exact launch");
            open("SetShortcuts_Id","shortcuts");press(KeyEvent.KEYCODE_DPAD_DOWN);stage.right();
            press(KeyEvent.KEYCODE_DPAD_UP);press(KeyEvent.KEYCODE_DPAD_UP);press(KeyEvent.KEYCODE_DPAD_UP);stage.activate();
            check(!keys.contains("key1"),"reset to default");
            stage.home();press(KeyEvent.KEYCODE_DPAD_RIGHT);
            check(stage.navigation().screen()==NativeNavigation.Screen.APPS,"right opens Android apps again");
            if(!stage.appGrid()){stage.right();press(KeyEvent.KEYCODE_DPAD_UP);stage.activate();}
            check(stage.appGrid(),"app grid option");frame("android-grid");KeypadDeviceChecks.verifyAppMotion(stage,true);
            int n=stage.apps().size();
            press(KeyEvent.KEYCODE_DPAD_DOWN);
            check(stage.appSelection()==(n>3?3:0),"grid vertical stride");
            press(KeyEvent.KEYCODE_DPAD_UP);
            check(stage.appSelection()==0,"grid row return");
            press(KeyEvent.KEYCODE_POUND);
            check(stage.appSelection()==(n>12?12:0),"next app page");
            press(KeyEvent.KEYCODE_STAR);
            check(stage.appSelection()==0,"previous app page");
            press(KeyEvent.KEYCODE_2);check("2".equals(stage.appFilter()),"numeric filtering");
            frame("android-filter");stage.back();check(stage.appFilter().isEmpty(),"Back clears filter");
            stage.right();press(KeyEvent.KEYCODE_DPAD_UP);stage.activate();
            check(!stage.appGrid(),"return to list");frame("android-list");KeypadDeviceChecks.verifyAppMotion(stage,false);
            check(outgoing.size()==1,"only the monitored key staged a launch");
            log.append("PASS Sony shortcut tree, cancellation, restore, reset, intercepted app launch and grid navigation\n");
        }finally{
            removeMonitor(blocker);
            if(previous==null)keys.edit().remove("key1").commit();else keys.edit().putString("key1",previous).commit();
            if(hadGrid)launcher.edit().putBoolean("apps-grid",grid).commit();else launcher.edit().remove("apps-grid").commit();
            stage.home();
        }
    }
    private void clockEditor()throws Exception{
        SharedPreferences prefs=stage.getSharedPreferences("sony-clock",0);
        int oldTime=prefs.getInt("time",-1),oldDate=prefs.getInt("date",-1);
        try{
            prefs.edit().putInt("time",0).putInt("date",0).commit();
            ui(()->{
                open("MenuItem_Clock_SetTime","settings");
                SonyApp app=stage.activeApp();
                press(KeyEvent.KEYCODE_1);
                Bundle state=app.save();
                app.restore(state);
                check("1".equals(app.save().getBundle("clock").getString("pending")),"pending digit restored");
                press(KeyEvent.KEYCODE_3);press(KeyEvent.KEYCODE_4);press(KeyEvent.KEYCODE_7);
                int[] parts=app.save().getBundle("clock").getIntArray("parts");
                check(parts[3]==13&&parts[4]==47,"original 13:47 draft");
                frame("clock-time");
                stage.right();frame("clock-format");
                press(KeyEvent.KEYCODE_DPAD_DOWN);stage.activate();
                check(prefs.getInt("time",-1)==1,"12 hours");
                frame("clock-twelve");
                stage.left();check("$confirm".equals(app.save().getString("route")),"clock confirmation");
                frame("clock-confirm");
                app.restore(app.save());
                check("MenuItem_Clock_SetTime".equals(app.save().getString("route")),"clock confirmation not replayed");
                stage.left();stage.back();check(app.save().containsKey("clock"),"Back preserves editor");
                open("MenuItem_Clock_SetDate","settings");
                app=stage.activeApp();
                for(int digit:new int[]{0,2,1,2,2,0,2,6})press(KeyEvent.KEYCODE_0+digit);
                parts=app.save().getBundle("clock").getIntArray("parts");
                check(parts[0]==2026&&parts[1]==12&&parts[2]==2,"date field order");
                frame("clock-date");stage.right();frame("date-format");
                press(KeyEvent.KEYCODE_DPAD_UP);stage.activate();
                check(prefs.getInt("date",-1)==12,"date format selection");
                frame("clock-iso");stage.home();
                stage.originalView.freezeComparison(1700000000000L,0);
                frame("clock-standby");stage.navigation().openMain();frame("clock-status");
                stage.home();
            });
            for(String suffix:new String[]{"SetTimeZone","SetDST","Nitz"}){
                ui(()->{stage.home();stage.openSonyApp("MenuItem_Clock_"+suffix,new Bundle());});
                long end=SystemClock.uptimeMillis()+20000;boolean[] ready={false};
                do{
                    ui(()->ready[0]=stage.activeApp().save().getBoolean("radioReady"));
                    if(ready[0])break;
                    SystemClock.sleep(40);
                }while(SystemClock.uptimeMillis()<end);
                check(ready[0],"ready "+suffix);
                ui(()->{
                    frame("clock-"+suffix);
                    if(suffix.equals("SetTimeZone")){
                        stage.activate();frame("clock-cities");stage.activate();
                        check("$confirm".equals(stage.activeApp().save().getString("route")),"zone confirmation");
                        stage.back();check("$regions".equals(stage.activeApp().save().getString("route")),"zone cancel");
                    }
                    if(suffix.equals("Nitz")){
                        stage.activate();check("$confirm".equals(stage.activeApp().save().getString("route")),"auto zone confirmation");
                        stage.back();
                    }
                    stage.home();
                });
            }
        }finally{
            SharedPreferences.Editor restore=prefs.edit();
            if(oldTime<0)restore.remove("time");else restore.putInt("time",oldTime);
            if(oldDate<0)restore.remove("date");else restore.putInt("date",oldDate);
            restore.commit();
        }
        log.append("PASS Sony time/date drafts, format changes, zone and automatic setting cancellation\n");
    }
    private static byte[] colorArchive()throws Exception{
        String xml="<Sony_Ericsson_theme version='4.5'>"
                +"<Background Color='0x102030'/><Desktop Color='0x123456'/>"
                +"<Home_screen Color='0x304050'/><Home_screen_tab Color='0x283848'/>"
                +"<Home_screen_tab_selected Color='0x244468'/><Home_screen_tab_unselected Color='0x163252'/>"
                +"<Home_screen_highlight Color='0x317240'/><Home_screen_text Color='0xffffff'/>"
                +"<Home_screen_tab_text Color='0xffffff'/></Sony_Ericsson_theme>";
        byte[] tar=new byte[2048];
        System.arraycopy("Theme.xml".getBytes("US-ASCII"),0,tar,0,9);
        System.arraycopy(String.format(Locale.ROOT,"%011o",xml.length()).getBytes("US-ASCII"),0,tar,124,11);
        Arrays.fill(tar,148,156,(byte)32);tar[156]='0';
        int sum=0;for(int i=0;i<512;i++)sum+=tar[i]&255;
        System.arraycopy(String.format(Locale.ROOT,"%06o",sum).getBytes("US-ASCII"),0,tar,148,6);
        tar[154]=0;
        System.arraycopy(xml.getBytes("US-ASCII"),0,tar,512,xml.length());
        return tar;
    }
    private static void member(ByteArrayOutputStream out,String name,byte[] body)throws Exception{
        byte[] header=new byte[512];
        System.arraycopy(name.getBytes("US-ASCII"),0,header,0,name.length());
        System.arraycopy(String.format(Locale.ROOT,"%011o",body.length).getBytes("US-ASCII"),0,header,124,11);
        Arrays.fill(header,148,156,(byte)32);header[156]='0';
        int sum=0;for(byte b:header)sum+=b&255;
        System.arraycopy(String.format(Locale.ROOT,"%06o",sum).getBytes("US-ASCII"),0,header,148,6);
        header[154]=0;
        out.write(header);out.write(body);out.write(new byte[(512-body.length%512)%512]);
    }
    private void animatedTheme(ThemeStore store)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        String xml="<Sony_Ericsson_theme version='4.5'><Standby Color='0x102030'/>"
                +"<Background_image Source='loop.gif'/><Morelist_highlight_image Source='loop.gif'/></Sony_Ericsson_theme>";
        member(out,"Theme.xml",xml.getBytes("US-ASCII"));
        try(InputStream in=stage.getAssets().open("sony/idle/Sony Ericsson.gif")){
            member(out,"loop.gif",ThemeStore.read(in,ThemeStore.THEME_LIMIT));
        }
        out.write(new byte[1024]);
        ThemeStore.Choice sample=store.prepare(null,true,out.toByteArray(),"Test animation.thm");
        ui(()->{
            NativeLauncherView view=stage.originalView;
            NativeArtwork art=view.artwork;
            ThemeSkin before=art.skin();
            int revision=art.revision();
            ThemePreview preview=new ThemePreview(stage);
            Bitmap a=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
            Bitmap b=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
            preview.draw(new Canvas(a),sample.skin,ThemePreview.Screen.MORE,"Test",0,1700000000000L);
            Bitmap bar=sample.skin.image("Morelist_highlight_image");
            int gen=bar.getGenerationId();
            sample.skin.advance(129);
            check(gen==bar.getGenerationId(),"GIF does not change before delay");
            preview.draw(new Canvas(b),sample.skin,ThemePreview.Screen.MORE,"Test",650,1700000000000L);
            check(sample.skin.image("Morelist_highlight_image")==bar&&gen!=bar.getGenerationId(),"same mutable GIF, new generation");
            check(!Bitmap.createBitmap(a,44,102,168,28).sameAs(Bitmap.createBitmap(b,44,102,168,28)),"scaled More animation");
            check(art.skin()==before&&art.revision()==revision,"animated preview isolated");
            try{
                art.install(sample.skin);
                SonyUi tools=new SonyUi(stage,art,view.chrome,()->{},()->{},(route,args)->{});
                Canvas progress=new Canvas(a);
                tools.transferBar(progress,50,100);
                check(a.getPixel(9,274)==art.color("Progress_bar_outline"),"transfer border");
                check(a.getPixel(119,280)==art.color("Progress_bar_slider")&&a.getPixel(120,280)==art.color("Progress_bar_fill"),"transfer half width");
                tools.transferBar(progress,1,-1);
                check(a.getPixel(120,280)==art.color("Progress_bar_slider"),"unknown size");
                view.freezeComparison(1700000000000L,0);
                Bitmap first=frame("display-active0");
                view.freezeComparison(1700000000000L,650);
                check(!first.sameAs(frame("display-active1")),"installed navigation animation");
            }finally{art.install(before);view.freezeComparison(-1,-1);}
        });
        log.append("PASS animated THM preview, scaled popup cache, installed background and isolation\n");
    }
    private void run()throws Exception{
        Context base=getTargetContext();
        String id="display-test-"+UUID.randomUUID();
        Context fixture=new ContextWrapper(base){
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return base.getSharedPreferences(id,mode);}
            @Override public File getFilesDir(){return new File(base.getCacheDir(),id);}
        };
        ThemeStore store=new ThemeStore(fixture);
        stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        ready("HOME");
        ThemeSkin original=stage.originalView.artwork.skin();
        try{
            ui(()->MotionDeviceChecks.verify(stage));
            log.append("PASS LCD motion, repeated pulse, keypad refocus, popup divider and speed dial review\n");
            ui(()->KeypadDeviceChecks.verify(stage));
            log.append("PASS guard, held keys, standby dial menus, contact draft, certificate details, nine tips, five setup stages, animated keys, Phone status and five language packs, flight chooser, writing menus, animated picker, SMS and Notes prediction, five writing languages and My words\n");
            ui(this::shortcuts);
            log.append("PASS alarm signal URIs ").append(dev.k770.nativeui.organizer.OrganizerDeviceChecks.verifySignals(base))
                    .append(" prepared without playback\n");
            ui(()->log.append("PASS Organizer ").append(dev.k770.nativeui.organizer.OrganizerDeviceChecks.verify(
                    stage,new File(stage.getFilesDir(),"display-checks"))).append(" isolated planner checks\n"));
            ui(()->dev.k770.nativeui.files.PictureDeviceChecks.verify(stage,new File(stage.getFilesDir(),"display-checks")));
            log.append("PASS animated storage tabs, More, Memory, selected GIF, slideshow controls, isolated picture grid, portrait, landscape, Use as, information, delete cancellation, sorting and keypad search\n");
            ui(()->{
                open("Settings_Background_Id","display");
                check("WALLPAPER".equals(stage.activeApp().save().getString("page")),"Wallpaper");
                PhoneLanguage language=stage.originalView.artwork.language;
                int prior=language.selected();
                try{
                    for(int i=1;i<=6;i++){
                        language.select(i);
                        frame("display-lang"+i);
                        open("Settings_Greeting_Id","idle");
                        frame("display-start"+i);
                        open("Display_SetTheme_Id","display");
                        frame("display-library"+i);
                        open("Settings_Background_Id","display");
                    }
                }finally{language.select(prior);}
                frame("display-wallpaper");
                stage.activeApp().key(SonyApp.UP,0,0);stage.activate();
                check("FOLDERS".equals(stage.activeApp().save().getString("page")),"Wallpaper folders");
                frame("display-folders");
                stage.activeApp().key(SonyApp.DOWN,0,0);stage.activate();
                check("PICTURES".equals(stage.activeApp().save().getString("page")),"picture chooser");
            });
            SystemClock.sleep(1300);
            ui(()->{
                frame("pictures");
                SonyApp app=stage.activeApp();
                app.key(SonyApp.RIGHT,0,0);app.key(SonyApp.RIGHT,0,0);
                for(int i=0;i<20;i++)sample("pictures"+i,i*100);
                Bitmap x=sample("thumbnailA",2050),y=sample("thumbnailB",2700);
                check(!Bitmap.createBitmap(x,6,168,70,50).sameAs(Bitmap.createBitmap(y,6,168,70,50)),"selected animated GIF");
                app.key(SonyApp.LEFT,0,0);app.key(SonyApp.LEFT,0,0);
                stage.back();check("FOLDERS".equals(app.save().getString("page"))&&app.save().getInt("row")==1,"return to Pictures folder");
                stage.activate();stage.activate();
            });
            ready("PREVIEW");
            ui(()->{
                Bitmap before=frame("picture-preview");
                SonyApp app=stage.activeApp();
                app.key(0,'5',0);check(app.save().getBoolean("adjusting"),"framing controls");
                app.key(0,'#',0);app.key(SonyApp.LEFT,0,0);
                frame("picture-framing");stage.back();
                check(!app.save().getBoolean("adjusting"),"Back restores framing");
                check(frame("picture-cancel").sameAs(before),"cancel restores pixels");
                app.key(0,'5',0);app.key(0,'*',0);stage.activate();
                check(!frame("picture-fit").sameAs(before),"Done keeps Fit in preview");
                stage.back();stage.home();
                check(stage.originalView.artwork.skin()==original,"unapplied framing stays private");
            });
            waitForIdleSync();
            ui(()->{
                open("Display_SetTheme_Id","display");
                SonyApp app=stage.activeApp();
                for(int i=0;i<3;i++)app.key(SonyApp.UP,0,0);
                Bitmap start=sample("theme0",0);
                for(int i=1;i<=12;i++)sample("theme"+i,i*50);
                check(!start.sameAs(sample("themes",650)),"Themes staged reveal");
                app.key(SonyApp.DOWN,0,0);
                for(int i=0;i<6;i++)sample("focus"+i,700+40*i);
                frame("display-clarity");
                stage.right();frame("display-more");
                check("MORE".equals(app.save().getString("page")),"theme options");
                app.key(SonyApp.DOWN,0,0);stage.activate();
            });
            ready("INFORMATION");
            ui(()->{
                frame("display-info");
                stage.back();
                check(stage.activeApp().save().getInt("row")==2,"information returns to Clarity");
            });
            check(store.details("Clarity").contains("Creative Design Center"),"original author");
            animatedTheme(store);
            ui(()->{
                open("Display_SetTheme_Id","display");
                stage.activate();
            });
            ready("PREVIEW");
            ui(()->{
                NativeArtwork live=stage.originalView.artwork;
                String nav=stage.navigation().saveState();
                int revision=live.revision();
                Bitmap previous=frame("preview");
                press(KeyEvent.KEYCODE_0);
                SonyApp display=stage.activeApp();
                check(display.save().getBoolean("fullPreview"),"zero hides controls");
                for(int i=0;i<6;i++){
                    Bitmap next=frame("sample-"+i);
                    check(!next.sameAs(previous),"different sample "+i);
                    check(display.save().getInt("sample")==i,"sample "+i);
                    check(live.skin()==original&&live.revision()==revision,"preview isolated "+i);
                    check(stage.navigation().saveState().equals(nav),"no live menu changes "+i);
                    press(KeyEvent.KEYCODE_DPAD_RIGHT);
                    previous=next;
                }
                check(display.save().getInt("sample")==0,"right wraps to home");
                press(KeyEvent.KEYCODE_DPAD_LEFT);
                check(display.save().getInt("sample")==5,"left wraps to exit");
                stage.left();
                check(!display.save().getBoolean("fullPreview")&&"PREVIEW".equals(display.save().getString("page")),
                        "sample softkey cannot apply");
                press(KeyEvent.KEYCODE_0);stage.back();
                check(!display.save().getBoolean("fullPreview"),"Back shows controls");
                stage.back();check(live.skin()==original&&live.revision()==revision,"preview cancellation");
                check("THEMES".equals(display.save().getString("page")),"Back cancels");
                log.append("PASS six passive theme screens, isolated menu and softkeys, keypad wrap and cancellation\n");
                for(String route:new String[]{"Settings_Greeting_Id","Settings_ScreenSaver_Id","Settings_ClockSize_Id","Display_SetLineTags_Id"})open(route,"idle");
                for(String route:new String[]{"Settings_KeySound_Id","Settings_Sounds_SetRingSignal_Id"})open(route,"sounds");
                open("Settings_Sounds_SetMessageAlert_Id","messages");
                open("FileManager","files");
            });
            SystemClock.sleep(1000);
            ui(()->{
                frame("files-locations");
                press(KeyEvent.KEYCODE_DPAD_RIGHT);frame("files-card");
                check(stage.activeApp().save().getInt("storageTab")==1,"card");
                press(KeyEvent.KEYCODE_DPAD_RIGHT);frame("files-phone");
                check(stage.activeApp().save().getInt("storageTab")==2,"phone");
                press(KeyEvent.KEYCODE_DPAD_RIGHT);
                check(stage.activeApp().save().getInt("storageTab")==0,"all");
                if(!Environment.isExternalStorageManager()){
                    stage.activate();
                    check("access".equals(stage.activeApp().save().getString("mode")),"all files explanation");
                    frame("files-access");stage.back();
                }
                open("Settings_Brightness_Id","settings");
            });
            SystemClock.sleep(1200);
            ui(()->{
                frame("brightness");
                for(int i=0;i<5;i++)press(KeyEvent.KEYCODE_DPAD_UP);
                Bitmap maximum=frame("brightness-max");
                for(int i=0;i<5;i++)press(KeyEvent.KEYCODE_DPAD_DOWN);
                check(!maximum.sameAs(frame("brightness-min")),"brightness draft changes without saving");
                stage.back();stage.home();
            });
            clockEditor();
            final int[] writes={0};
            for(String key:ThemeStore.THEMES){
                ThemeStore.Choice choice=store.prepare(key,true,null,key);
                check(choice.sync&&choice.skin.wallpaper!=null,key+" standby");
                store.apply(choice,art->{writes[0]++;check(art.systemFrame().getWidth()>=240,"system wallpaper target");});
                check(new ThemeStore(fixture).theme().equals(key),"reopen "+key);
                ui(()->{
                    stage.home();NativeLauncherView view=stage.originalView;view.artwork.install(choice.skin);
                    view.freezeComparison(1700000000000L,0);
                    Bitmap first=frame(key+"-home");
                    KeyEvent down=new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_MENU);
                    stage.dispatchKeyEvent(down);
                    Bitmap held=frame(key+"-pressed");
                    check(!held.sameAs(first),key+" physical left pressed art or text");
                    KeyEvent release=KeyEvent.changeAction(down,KeyEvent.ACTION_UP);
                    stage.dispatchKeyEvent(KeyEvent.changeFlags(release,release.getFlags()|KeyEvent.FLAG_CANCELED));
                    check(stage.activeApp()==null&&stage.options()==null,key+" canceled Menu never activates");
                    check(frame(key+"-released").sameAs(first),key+" original softkeys after release");
                    stage.activityMenu().show();
                    Bitmap panel=frame(key+"-activity");
                    Bitmap source=view.artwork.themeImage("Home_screen_image");
                    if(source.getWidth()==240){
                        // Side margins, space below the fifth icon, and the strip beside the scrollbar.
                        for(int[] point:new int[][]{{16,154},{215,172},{151,271},{200,271},{16,222}}){
                            int x=point[0],y=point[1],rgb=source.getPixel(x,y-26);
                            int expected=0xff000000|(((rgb>>>19)&31)*255/31<<16)|(((rgb>>>10)&63)*255/63<<8)|((rgb>>>3)&31)*255/31;
                            check((rgb>>>24)==255&&panel.getPixel(x,y)==expected,key+" original window at "+x+","+y);
                        }
                    }
                    stage.activityMenu().hide();
                    view.freezeComparison(1700000000000L,1300);
                    Bitmap second=frame(key+"-next");
                    if(choice.skin.wallpaper.animated())check(!first.sameAs(second),key+" animation advanced");
                    stage.navigation().openMain();frame(key+"-menu");
                    for(int i=0;i<12;i++){
                        stage.navigation().selectIndex(i);
                        view.copyNativeFrame().recycle();
                        check(view.renderError()==null,"desktop index "+i);
                    }
                    stage.activate();stage.touchTab(2);frame(key+"-display");
                    check("Settings_Background_Id".equals(stage.navigation().selectedEntry().id()),"Display tab focus");
                    stage.navigation().selectIndex(1);
                    frame(key+"-focused");
                    stage.navigation().selectIndex(stage.navigation().entries().size()-1);
                    frame(key+"-end");
                    stage.navigation().selectIndex(0);
                });
                log.append("PASS ").append(key).append(" LCD, menu, Display and wallpaper callback\n");
            }
            check(writes[0]==4,"one Android request per selection");
            for(String key:ThemeStore.PICTURES){
                ThemeStore.Choice pic=store.prepare(key,false,null,key);
                check(pic.skin.wallpaper.systemFrame().getWidth()>0,"picture "+key);
            }
            ThemeStore.Choice photo=store.prepare("Call.jpg",false,null,"Call");
            WallpaperArt picture=photo.skin.wallpaper;
            Bitmap normal=picture.systemFrame();
            picture.adjust(0,0,1);picture.adjust(5,-3,0);
            Bitmap moved=picture.systemFrame();check(!normal.sameAs(moved),"framing affects system target");
            store.apply(photo,art->check(moved.sameAs(art.systemFrame()),"Android receives adjusted pixels"));
            ThemeStore reopened=new ThemeStore(fixture);
            check(moved.sameAs(reopened.restore().wallpaper.systemFrame()),"framing survives launcher restart");
            check(moved.sameAs(reopened.currentWallpaper().systemFrame()),"live wallpaper uses same framing");
            ThemeStore.Choice plain=store.prepare(null,true,colorArchive(),"Colors.thm");
            check(!plain.sync,"no wallpaper change declared");
            store.apply(plain,art->{throw new AssertionError("unexpected wallpaper write");});
            ThemeSkin plainReload=new ThemeStore(fixture).restore();
            check(plainReload.wallpaper.systemFrame().sameAs(moved),"color theme retained framed picture");
            check(plainReload.image("Desktop_image").getPixel(0,0)==0xff123456,"desktop color");
            check(plainReload.image("Background_image").getPixel(0,0)==0xff102030,"background color");
            check(plainReload.image("Home_screen_tab_selected_image").getPixel(0,0)==0xff244468,"active tab");
            ui(()->{
                stage.home();stage.originalView.artwork.install(plainReload);stage.activityMenu().show();
                Bitmap panel=frame("activity-colors");
                check(panel.getPixel(15,130)==0xff314052,"activity body "+Integer.toHexString(panel.getPixel(15,130)));
                stage.activityMenu().hide();
            });
            picture.adjust(0,0,-9);
            check(picture.systemFrame().getPixel(0,0)==Color.BLACK,"Fit letterbox");
            picture.framing(11010);check(normal.sameAs(picture.systemFrame()),"Reset framing");
            log.append("PASS picture fit, zoom, pan, reset, persistence and system target\n");
            byte[] data;
            try(InputStream in=base.getAssets().open("sony/fs/tpa/user/theme/Clarity.thm")){data=ThemeStore.read(in,ThemeStore.THEME_LIMIT);}
            ByteArrayOutputStream gz=new ByteArrayOutputStream();
            try(java.util.zip.GZIPOutputStream stream=new java.util.zip.GZIPOutputStream(gz)){stream.write(data);}
            ThemeStore.Choice compressed=store.prepare(null,true,gz.toByteArray(),"Compressed.thm");
            ThemeStore.Choice imported=store.prepare(null,true,data,"Custom.thm");
            check(compressed.skin.wallpaper.systemFrame().sameAs(imported.skin.wallpaper.systemFrame()),"gzip wallpaper");
            check(compressed.skin.image("Tab_image").sameAs(imported.skin.image("Tab_image")),"gzip tabs");
            store.apply(compressed,art->check(art.systemFrame().sameAs(imported.skin.wallpaper.systemFrame()),"gzip system target"));
            check(new ThemeStore(fixture).restore().image("Tab_image").sameAs(imported.skin.image("Tab_image")),"gzip restore");
            log.append("PASS compressed Clarity archive, tab artwork and wallpaper persistence\n");
            String warning=store.apply(imported,art->{throw new SecurityException("fixture policy");});
            check(warning.contains("unchanged"),"wallpaper denial reported");
            check("Custom".equals(store.themeLabel()),"import saved");
            ThemeSkin restored=new ThemeStore(fixture).restore();
            check(restored.image("Background_image").sameAs(imported.skin.image("Background_image")),"import survives reload");
            check(!store.canDelete(imported.key),"active import protected");
            if(testSystem){
                WallpaperManager wm=WallpaperManager.getInstance(base);
                boolean emulator=Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish");
                if(emulator&&wm.getWallpaperInfo()==null&&wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)<=0
                        &&wm.getWallpaperId(WallpaperManager.FLAG_LOCK)<=0){
                    try{
                        store.setSystem(imported.skin.wallpaper,true);
                        check(wm.getWallpaperId(WallpaperManager.FLAG_SYSTEM)>0,"system wallpaper assigned");
                        log.append("PASS Android system wallpaper ID changed on empty emulator\n");
                    }finally{wm.clear(WallpaperManager.FLAG_SYSTEM|WallpaperManager.FLAG_LOCK);}
                }else log.append("SKIP existing wallpaper or non-emulator\n");
            }
            // Remove only the standby binding from a valid Clarity descriptor, keeping
            // the member size and the TAR header intact.
            byte[] partial=data.clone();
            byte[] marker="<Standby_image ".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
            int found=0;
            for(int i=0;i<partial.length-marker.length;i++){
                if(partial[i]!=marker[0])continue;
                int j=1;while(j<marker.length&&partial[i+j]==marker[j])j++;
                if(j==marker.length){partial[i+1]='X';found++;}
            }
            check(found==1,"one standby declaration");
            ThemeStore.Choice noWallpaper=store.prepare(null,true,partial,"No standby.thm");
            check(!noWallpaper.sync,"no wallpaper change requested");
            store.apply(noWallpaper,art->{throw new AssertionError("Unexpected wallpaper update");});
            check(new ThemeStore(fixture).restore().wallpaper.systemFrame().sameAs(imported.skin.wallpaper.systemFrame()),"previous wallpaper retained");
            check(!store.canDelete(imported.key),"theme with retained wallpaper protected");
            store.apply(imported,art->{});
            data[0]^=1;
            try{store.prepare(null,true,data,"bad.thm");throw new AssertionError("Bad TAR accepted");}catch(IOException expected){checks++;}
            check("Custom".equals(store.themeLabel()),"bad theme preserved active");
            ThemeStore.Choice none=store.prepare(ThemeStore.NONE,false,null,"None");
            store.apply(none,art->check(art.systemFrame().getPixel(10,10)==0xff5d5d5d,"none"));
            check("None".equals(store.wallpaperLabel()),"none saved");
            log.append("PASS pictures, isolated persistence, denied wallpaper, rejection and None\n");
        }finally{
            ui(()->{stage.originalView.artwork.install(original);stage.finish();});
            base.deleteSharedPreferences(id);
            File folder=new File(fixture.getFilesDir(),"display");
            File[] files=folder.listFiles();
            if(files!=null)for(File file:files)file.delete();
            folder.delete();fixture.getFilesDir().delete();
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);testSystem=args!=null&&"yes".equals(args.getString("emptyEmulatorWallpaper"));start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" Display checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
