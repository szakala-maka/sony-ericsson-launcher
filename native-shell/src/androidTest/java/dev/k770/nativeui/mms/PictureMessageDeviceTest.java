package dev.k770.nativeui.mms;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static dev.k770.nativeui.SonyApp.*;

/** Muted local picture-message tests. Only the LCD exports outlive the fixture. */
public final class PictureMessageDeviceTest extends Instrumentation {
    private static final class Fixture extends Activity {
        final File root;
        final Set<String> preferences=new HashSet<>();
        Fixture(Context base)throws IOException{
            attachBaseContext(base);
            root=Files.createTempDirectory(base.getCacheDir().toPath(),"pic24-").toFile();
        }
        @Override public Context getApplicationContext(){return this;}
        @Override public File getFilesDir(){return root;}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){
            String key=root.getName()+"-"+name;
            preferences.add(key);
            return getBaseContext().getSharedPreferences(key,mode);
        }
        void clear()throws IOException{
            for(String key:preferences)getBaseContext().deleteSharedPreferences(key);
            remove(root);
        }
        private void remove(File file)throws IOException{
            File[] children=file.listFiles();
            if(children!=null)for(File child:children)remove(child);
            Files.delete(file.toPath());
        }
    }

    private Fixture fixture;
    private File exports;
    private SonyUi ui;
    private SonyMmsApp app;
    private PictureTemplates library;
    private MmsStore store;
    private String route,focus;
    private int checks,routes,exits;
    private final StringBuilder log=new StringBuilder();

    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private static Field field(Object owner,String name)throws ReflectiveOperationException{
        Field f=owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
    private interface Step {void run()throws Exception;}
    private void main(Step step){
        Throwable[] error={null};
        runOnMainSync(()->{try{step.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private ExecutorService worker()throws ReflectiveOperationException{
        return (ExecutorService)field(app,"worker").get(app);
    }
    // A Use operation may enqueue a second job to persist its fresh draft.
    private void settle()throws Exception{
        for(int i=0;i<5;i++){
            worker().submit(()->{}).get(10,TimeUnit.SECONDS);
            waitForIdleSync();
            boolean[] busy={false};
            main(()->busy[0]="BUSY".equals(app.save().getString("page")));
            if(!busy[0])return;
        }
        throw new AssertionError("MMS operation did not settle");
    }
    private void setup()throws Exception{
        fixture=new Fixture(getTargetContext());
        exports=new File(getTargetContext().getFilesDir(),"display-checks");
        check(exports.isDirectory()||exports.mkdirs(),"LCD directory");
        check(fixture.getSharedPreferences("sony-clock",0).edit().putInt("time",0).commit(),"fixture clock");
        NativeArtwork art=new NativeArtwork(fixture);
        NativeChrome chrome=new NativeChrome(fixture,art);
        // Freeze before the first draw so the status bar never polls Android services.
        field(chrome,"frozenStatus").setBoolean(chrome,true);
        field(chrome,"signalLevel").setInt(chrome,4);
        field(chrome,"batteryPercent").setInt(chrome,100);
        ui=new SonyUi(fixture,art,chrome,()->{},()->exits++,(id,b)->{
            routes++;route=id;focus=b==null?null:b.getString("pictureTemplate");
        });
        library=new PictureTemplates(fixture);
        store=MmsBackend.store(fixture);
        app=new SonyMmsApp(ui,true);
    }
    private void frame(String name)throws IOException{
        Bitmap image=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        image.setDensity(Bitmap.DENSITY_NONE);
        try{
            Canvas c=new Canvas(image);
            ui.background(c);
            ui.chrome.drawStatus(c,false,1748868000000L);
            c.clipRect(0,28,240,320);
            app.draw(c);
            File file=new File(exports,"pic24-"+name+".png");
            try(FileOutputStream out=new FileOutputStream(file)){
                check(image.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
            }
            log.append(file.getName()).append('\n');
        }finally{image.recycle();}
    }
    private void keys(int... codes){
        for(int code:codes)check(app.key(code,0,0),"key "+code);
    }
    private void type(String text){
        for(char ch:text.toCharArray())check(app.key(0,ch,0),"type "+ch);
    }
    private Bundle page(String expected){
        Bundle b=app.save();
        check(expected.equals(b.getString("page")),expected+" got "+b.getString("page"));
        return b;
    }
    private void playing(boolean expected)throws Exception{
        check(field(app,"playing").getBoolean(app)==expected,"preview playing="+expected);
    }
    private void routed(String key){
        waitForIdleSync();
        check(routes==1&&"Msg_Templates".equals(route)&&key.equals(focus),"return to template "+key);
    }
    private void open(PictureTemplates.Item item,boolean preview,boolean edit){
        routes=0;route=focus=null;
        Bundle args=new Bundle();
        args.putString("pictureTemplate",item.key);
        args.putLong("revision",item.revision);
        args.putString("title",item.title);
        args.putBoolean("previewOnly",preview);
        args.putBoolean("templateEdit",edit);
        check(app.open("MmsCompose",args),"open "+item.title);
        app.resume();
    }
    private void recreate()throws Exception{
        Bundle saved=app.save();
        app.destroy();
        app=new SonyMmsApp(ui,true);
        app.restore(saved);
        app.resume();
    }
    private void preview(PictureTemplates.Item item,String name)throws Exception{
        main(()->open(item,true,false));
        settle();
        main(()->{
            check(page("PREVIEW").getInt("slide")==0,name+" starts at first slide");
            playing(true);
            app.key(SELECT,0,1);page("PREVIEW");playing(true);
            frame(name+"-1");
            keys(RIGHT);check(page("PREVIEW").getInt("slide")==1,"second slide");
            frame(name+"-2");
            keys(RIGHT);check(page("PREVIEW").getInt("slide")==0,"preview wraps");
            keys(LEFT);check(page("PREVIEW").getInt("slide")==1,"reverse wraps");
            recreate();
        });
        settle();
        main(()->{
            check(page("PREVIEW").getInt("slide")==1,"restored slide");
            playing(false);
            app.key(LSK,0,1);playing(false);
            keys(LSK);playing(true);
            check(page("PREVIEW").getInt("slide")==0,"Play restarts at first slide");
            keys(item.key.equals("stock-0")?BACK:LSK);
            page("TEMPLATES");playing(false);
        });
        routed(item.key);
        check(store.list().isEmpty(),"preview never creates a draft");
    }
    private PictureTemplates.Item editCopy(PictureTemplates.Item stock)throws Exception{
        String caption=library.open(stock.key,stock.revision).slides.get(0).text;
        main(()->open(stock,false,true));
        settle();
        main(()->{
            check(page("COMPOSE").getBoolean("templateEdit"),"template composer");
            frame("edit");
            keys(UP);check(page("COMPOSE").getInt("tool")==-2,"picture focus");frame("picture");
            keys(SELECT);page("PICTURE");frame("picture-options");
            keys(BACK,DOWN,DOWN);check(page("COMPOSE").getInt("tool")==0,"toolbar");frame("toolbar");
            keys(RIGHT,SELECT);page("SLIDE");frame("slide");
            keys(BACK,RIGHT,SELECT);page("SOUND");frame("sound");
            keys(BACK,RIGHT,RIGHT,SELECT);page("TEXT");
            type("!");app.key(LSK,0,1);page("TEXT");keys(SELECT);
            check(page("COMPOSE").getInt("tool")==-1,"caption focus");
            keys(DOWN,LEFT);check(page("COMPOSE").getInt("tool")==5,"toolbar wraps");
            keys(SELECT);page("PREVIEW");playing(true);keys(RSK);page("COMPOSE");playing(false);
            keys(UP,RSK);page("MORE");frame("edit-more");
            keys(BACK,LSK);page("TEMPLATE_TITLE");type(" copy");frame("title");
            app.key(SELECT,0,1);page("TEMPLATE_TITLE");
            keys(LSK);
        });
        settle();
        List<PictureTemplates.Item> items=library.list();
        check(items.size()==3,"stock edit creates one copy");
        PictureTemplates.Item copy=items.get(0);
        routed(copy.key);
        check(!copy.stock&&copy.title.equals(stock.title+" copy"),"named user template");
        check(library.open(stock.key,0).slides.get(0).text.equals(caption),"stock caption unchanged");
        check(library.open(copy.key,copy.revision).slides.get(0).text.equals(caption+"!"),"saved caption");
        main(()->open(copy,false,true));
        settle();
        main(()->{
            page("COMPOSE");keys(SELECT,CLEAR,SELECT,LSK);page("TEMPLATE_TITLE");
            keys(SELECT);
        });
        settle();routed(copy.key);
        PictureTemplates.Item edited=library.list().get(0);
        check(library.list().size()==3&&edited.key.equals(copy.key)&&edited.revision>copy.revision,
                "user edit replaces same template");
        check(library.open(edited.key,edited.revision).slides.get(0).text.equals(caption),"user edit persisted");
        try{library.delete(copy);throw new AssertionError("stale delete succeeded");}
        catch(IOException expected){check(library.list().size()==3,"stale revision preserved");}
        check(store.list().isEmpty(),"template editing writes no draft");
        return edited;
    }

    private void drafts(PictureTemplates.Item item)throws Exception{
        main(()->{open(item,false,false);page("BUSY");recreate();});
        settle();routed(item.key);
        check(store.list().isEmpty(),"recreation during Use does not replay it");
        main(()->open(item,false,false));
        settle();
        check(store.list().size()==1,"Use creates one draft");
        MmsMessage draft=store.list().get(0);
        MmsMessage template=library.open(item.key,item.revision);
        check(!draft.id.equals(item.key)&&draft.recipient.isEmpty()&&draft.subject.isEmpty()
                &&"Draft".equals(draft.status)&&!draft.pending,"independent blank address and subject");
        check(draft.slides.size()==2&&draft.slides.get(1).durationMs()==4500,"preserved SMIL timing");
        check(Arrays.equals(template.slides.get(0).audio,draft.slides.get(0).audio)
                &&draft.slides.get(0).audio.length>0&&Arrays.equals(template.slides.get(1).media,
                draft.slides.get(1).media),"copied audio and image");
        main(()->{
            check(draft.id.equals(page("COMPOSE").getString("id")),"composer owns draft");
            frame("composer");
            keys(RIGHT,RIGHT);check(page("COMPOSE").getInt("slide")==1,"composer stops at last slide");
            frame("composer-2");
            keys(LEFT,LSK);page("NUMBER");frame("number");
            keys(BACK,RSK);page("MORE");frame("more");keys(BACK);
            keys(SELECT);page("TEXT");type("!");keys(LSK);
        });
        settle();
        String original=template.slides.get(0).text;
        check(store.load(draft.id).slides.get(0).text.equals(original+"!"),"draft caption changed");
        check(library.open(item.key,item.revision).slides.get(0).text.equals(original),"template untouched");
        main(()->{
            page("COMPOSE");keys(BACK);page("EXIT");frame("exit");keys(BACK);page("COMPOSE");
            open(item,false,false);
        });
        settle();
        main(()->{
            check(!draft.id.equals(page("COMPOSE").getString("id")),"second Use has a new id");
            recreate();
        });
        settle();
        main(()->page("COMPOSE"));
        check(store.list().size()==2,"recreating a draft never duplicates it");
        library.delete(item);
        check(library.list().size()==2&&store.list().size()==2,"delete leaves stock and both drafts");
    }

    private void saveFromComposer()throws Exception{
        main(()->{
            Bundle args=new Bundle();
            args.putString("recipient","5550100");args.putString("body","Private fixture");
            check(app.open("MmsCompose",args),"new local composer");
        });
        settle();
        main(()->{
            page("COMPOSE");keys(RSK);page("MORE");
            for(int i=0;i<10;i++)keys(DOWN);
            frame("save-option");keys(SELECT);page("TEMPLATE_TITLE");
            type("Fixture");keys(LSK);
        });
        settle();
        main(()->{page("NOTICE");frame("saved");keys(SELECT);page("COMPOSE");});
        PictureTemplates.Item item=library.list().get(0);
        check(!item.stock&&"Fixture".equals(item.title),"saved from More");
        main(()->open(item,false,false));
        settle();
        main(()->{
            MmsMessage copy=store.load(page("COMPOSE").getString("id"));
            check(copy.recipient.isEmpty()&&copy.subject.isEmpty()&&copy.sender.isEmpty()
                    &&copy.slides.get(0).text.equals("Private fixture"),"no address carried into fresh draft");
            check(routes==0&&exits==0,"no unexpected handoff");
        });
        library.delete(item);
    }

    private void exercise()throws Exception{
        main(this::setup);
        List<PictureTemplates.Item> stock=library.list();
        check(stock.size()==2&&stock.get(0).stock&&stock.get(1).stock,"two stock templates");
        preview(stock.get(0),"morning");
        preview(stock.get(1),"night");
        try{library.delete(stock.get(0));throw new AssertionError("stock delete succeeded");}
        catch(IOException expected){check(library.list().size()==2,"stock protected");}
        drafts(editCopy(stock.get(0)));
        saveFromComposer();
    }
    private void cleanup()throws Exception{
        if(app!=null){
            ExecutorService queue=worker();
            main(app::destroy);
            check(queue.awaitTermination(10,TimeUnit.SECONDS),"private writes completed");
        }
        if(fixture!=null)fixture.clear();
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{
            try{exercise();}finally{cleanup();}
            log.append("PASS ").append(checks).append(" picture message checks\n");
        }catch(Throwable failure){
            code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(failure));
        }
        result.putString("stream",log.toString());finish(code,result);
    }
}
