package dev.k770.nativeui.display;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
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
        Bitmap b=stage.originalView.copyNativeFrame();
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
            ui(()->{
                open("Settings_Background_Id","display");
                check("WALLPAPER".equals(stage.activeApp().save().getString("page")),"Wallpaper");
                stage.activeApp().key(SonyApp.UP,0,0);stage.activate();
                check("PICTURES".equals(stage.activeApp().save().getString("page")),"picture chooser");
            });
            SystemClock.sleep(1300);
            ui(()->{frame("pictures");stage.back();stage.back();});
            waitForIdleSync();
            ui(()->{
                open("Display_SetTheme_Id","display");
                stage.activate();
            });
            ready("PREVIEW");
            ui(()->{
                frame("preview");
                stage.activeApp().key(SonyApp.RIGHT,0,0);frame("preview-desktop");
                stage.activeApp().key(SonyApp.RIGHT,0,0);frame("preview-list");
                stage.back();check(stage.originalView.artwork.skin()==original,"preview cancellation");
                for(String route:new String[]{"Settings_Greeting_Id","Settings_ScreenSaver_Id","Settings_ClockSize_Id","Display_SetLineTags_Id"})open(route,"idle");
                for(String route:new String[]{"Settings_KeySound_Id","Settings_Sounds_SetRingSignal_Id","Settings_Sounds_SetMessageAlert_Id"})open(route,"sounds");
                open("FileManager","files");
            });
            SystemClock.sleep(1000);
            ui(()->{
                frame("files-locations");
                if(!Environment.isExternalStorageManager()){
                    stage.activate();
                    check("access".equals(stage.activeApp().save().getString("mode")),"all files explanation");
                    frame("files-access");stage.back();
                }
                open("Settings_Brightness_Id","settings");
            });
            SystemClock.sleep(1200);
            ui(()->{frame("brightness");stage.back();stage.home();});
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
                });
                log.append("PASS ").append(key).append(" LCD, menu, Display and wallpaper callback\n");
            }
            check(writes[0]==4,"one Android request per selection");
            for(String key:ThemeStore.PICTURES){
                ThemeStore.Choice pic=store.prepare(key,false,null,key);
                check(pic.skin.wallpaper.systemFrame().getWidth()>0,"picture "+key);
            }
            byte[] data;
            try(InputStream in=base.getAssets().open("sony/fs/tpa/user/theme/Clarity.thm")){data=ThemeStore.read(in,ThemeStore.THEME_LIMIT);}
            ThemeStore.Choice imported=store.prepare(null,true,data,"Custom.thm");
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
