package dev.k770.nativeui.files;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.UriPermission;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.view.KeyEvent;
import dev.k770.nativeui.NativeLauncherActivity;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

import static android.view.KeyEvent.*;

/** Physical File manager keys against the test APK's disposable DocumentsProvider only. */
public final class FindFilesDeviceTest extends Instrumentation {
    private static final String AUTHORITY="dev.k770.launcher.test.documents";
    private static final Uri TREE=DocumentsContract.buildTreeDocumentUri(AUTHORITY,"root");
    private static final String ROOT=DocumentsContract.buildDocumentUriUsingTree(TREE,"root").toString();
    private static final int OK=KEYCODE_DPAD_CENTER,BACK=KEYCODE_BACK,UP=KEYCODE_DPAD_UP,
            DOWN=KEYCODE_DPAD_DOWN,MORE=KEYCODE_SOFT_RIGHT,STAR=KEYCODE_STAR;
    private static final String MOON="2583 6666",MISSING="999999",VANISHED="82647433";
    private final StringBuilder log=new StringBuilder();
    private NativeLauncherActivity stage;
    private SonyFilesApp app;
    private FilesSession session;
    private String archive,trips,winter,bay,moon,vanished;
    private int checks;
    private volatile boolean attemptedLaunch;
    private final ActivityMonitor guard=new ActivityMonitor(){
        @Override public ActivityResult onStartActivity(Intent intent){
            attemptedLaunch=true;
            return new ActivityResult(Activity.RESULT_CANCELED,null);
        }
    };

    private void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    private <T> T ui(Callable<T> action)throws Exception{
        FutureTask<T> task=new FutureTask<>(action);
        runOnMainSync(task);
        return task.get();
    }
    private void control(String command){
        Bundle flags=new Bundle();flags.putBoolean("testTree",true);
        Bundle result=getTargetContext().getContentResolver().call(
                Uri.parse("content://"+AUTHORITY+"/fixture-control"),"fixture.control",command,flags);
        check(result!=null,"fixture "+command);
    }
    private void noFixtureGrant(ContentResolver resolver){
        for(UriPermission permission:resolver.getPersistedUriPermissions())
            if(TREE.equals(permission.getUri()))throw new AssertionError("fixture tree already granted or not released");
    }
    private void seed(SafFiles store)throws Exception{
        archive=store.create(ROOT,LocalFiles.DIRECTORY,"Archive");
        trips=store.create(archive,LocalFiles.DIRECTORY,"Trips");
        winter=store.create(trips,LocalFiles.DIRECTORY,"Winter");
        bay=store.create(archive,"text/plain","Blue Bay.txt");
        store.create(trips,"text/plain","Blue Lake.txt");
        store.create(winter,"text/plain","Atlas.txt");
        moon=store.create(winter,"text/plain","Blue Moon.txt");
        vanished=store.create(winter,"text/plain","Vanished.txt");
        // Searching the grant root instead of the current folder would return a second match.
        store.create(ROOT,"text/plain","Blue Moon.txt");
    }
    private void launch()throws Exception{
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        addMonitor(guard);
        long limit=SystemClock.elapsedRealtime()+45000;
        while(!ui(()->stage.originalView!=null&&stage.hasWindowFocus())){
            if(SystemClock.elapsedRealtime()>=limit)throw new AssertionError("launcher readiness timeout");
            SystemClock.sleep(50);
        }
        ui(()->{
            stage.home();
            stage.originalView.freezeComparison(1748868000000L,0);
            SonyUi sony=new SonyUi(stage,stage.originalView.artwork,stage.originalView.chrome,
                    stage.originalView::invalidate,()->{throw new AssertionError("unexpected exit");},
                    (id,args)->{throw new AssertionError("unexpected route "+id);});
            // Skip saved locations and load the synthetic folder through the normal SAF reader.
            session=FilesSession.obtain(stage,null);
            session.ready=session.started=true;
            session.tree=TREE.toString();session.path.add(ROOT);session.path.add(archive);
            app=new SonyFilesApp(sony);app.restore(session.save());
            Field active=NativeLauncherActivity.class.getDeclaredField("activeApp");
            active.setAccessible(true);active.set(stage,app);
            check(app.open("FileManager",null),"File manager route");
            session.load();
            return null;
        });
        await("browse");
    }

    private void frame(String name)throws IOException{
        check(!attemptedLaunch&&stage.activeApp()==app&&TREE.toString().equals(session.tree),"fixture focus");
        Bitmap bitmap=stage.originalView.copyNativeFrame();
        try{
            check(stage.originalView.renderError()==null,"render "+name+" "+stage.originalView.renderError());
            check(bitmap.getWidth()==240&&bitmap.getHeight()==320,"native dimensions");
            if(name==null)return;
            File dir=new File(stage.getFilesDir(),"display-checks");
            check(dir.isDirectory()||dir.mkdirs(),"export folder");
            File output=new File(dir,"find49-"+name+".png");
            try(FileOutputStream file=new FileOutputStream(output)){
                check(bitmap.compress(Bitmap.CompressFormat.PNG,100,file),"export "+name);
            }
            log.append("display-checks/").append(output.getName()).append('\n');
        }finally{bitmap.recycle();}
    }
    private void keys(int... codes)throws IOException{
        for(int code:codes){
            frame(null);
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
            check(!attemptedLaunch&&stage.activeApp()==app,"unexpected launch or exit after key "+code);
        }
    }
    private String page(Bundle state){
        String mode=state.getString("mode");
        return "find-files".equals(mode)?state.getString("findPage"):mode;
    }
    private void await(String expected)throws Exception{
        long limit=SystemClock.elapsedRealtime()+20000;
        do{
            if(ui(()->!session.loading&&!session.busy&&expected.equals(page(app.save()))))return;
            SystemClock.sleep(35);
        }while(SystemClock.elapsedRealtime()<limit);
        throw new AssertionError("timeout waiting for "+expected+" got "+ui(()->app.save()+" "+session.message));
    }
    private Bundle find(String expected,String query){
        Bundle state=app.save();
        check("find-files".equals(state.getString("mode"))&&expected.equals(state.getString("findPage"))
                &&query.equals(state.getString("findQuery")),"expected "+expected+" query "+query+" got "+state);
        return state;
    }
    private void browse(int row,String uri,String... path){
        Bundle state=app.save();
        check("browse".equals(state.getString("mode"))&&!session.loading&&!session.busy
                &&Arrays.asList(path).equals(state.getStringArrayList("path"))
                &&session.folder!=null&&session.folder.uri.equals(path[path.length-1]),"wrong folder "+state);
        check(state.getInt("selected",-1)==row&&session.entries.size()>row
                &&uri.equals(session.entries.get(row).uri),"wrong selection "+state);
        check(session.previewVersion==0&&session.boundaryVersion==0&&app.sound==null,"no automatic open");
    }
    private void edit(String query)throws IOException{
        keys(STAR);find("EDIT","");
        for(char c:query.toCharArray())keys(c==' '?KEYCODE_POUND:KEYCODE_0+c-'0');
        find("EDIT",query);
    }
    private void submit(String query)throws IOException{
        find("EDIT",query);
        keys(OK);
        find("BUSY",query);
    }
    private String hit(String query,int count,int row){
        Bundle b=find("RESULTS",query);
        check(b.getInt("findCount",-1)==count&&!b.getBoolean("findPartial",true),"complete results "+b);
        if(count==0)return null;
        check(b.getInt("findRow",-1)==row,"expected result row "+row+" got "+b);
        return b.getString("findName");
    }
    private void returnToArchive(String query)throws IOException{
        keys(BACK);find("EDIT",query);
        keys(BACK);browse(1,bay,ROOT,archive);
    }

    private void searches(SafFiles store)throws Exception{
        ui(()->{
            browse(0,trips,ROOT,archive);
            keys(DOWN);browse(1,bay,ROOT,archive);
            frame("folder");keys(MORE,UP,UP,UP);frame("menu");keys(OK);
            find("EDIT","");keys(BACK);browse(1,bay,ROOT,archive);
            edit(MOON);frame("edit");
            // Keep submit and Back in one looper turn so even a fast provider cannot race cancellation.
            submit(MOON);frame("busy");keys(BACK);find("EDIT",MOON);
            return null;
        });
        waitForIdleSync();
        ui(()->{
            find("EDIT",MOON);keys(BACK);browse(1,bay,ROOT,archive);
            edit(MISSING);submit(MISSING);
            return null;
        });
        await("RESULTS");
        ui(()->{
            hit(MISSING,0,0);frame("empty");returnToArchive(MISSING);
            edit(MOON);submit(MOON);
            app.pause();app.resume();find("EDIT",MOON);
            check(session.loading,"refresh folder after pause");
            return null;
        });
        await("EDIT");
        ui(()->{
            find("EDIT",MOON);
            Bundle draft=app.save();
            keys(BACK);app.restore(draft);find("EDIT",MOON);keys(BACK);
            browse(1,bay,ROOT,archive);
            edit("");
            keys(STAR,KEYCODE_2,KEYCODE_2,KEYCODE_5,KEYCODE_5,KEYCODE_5);
            submit("bl");
            return null;
        });
        await("RESULTS");
        ui(()->{
            String first=hit("bl",3,0);
            keys(UP);String last=hit("bl",3,2);
            keys(DOWN);check(first.equals(hit("bl",3,0)),"Down wraps to first hit");
            keys(DOWN);String middle=hit("bl",3,1);
            Set<String> names=new HashSet<>(Arrays.asList(first,middle,last));
            check(names.equals(new HashSet<>(Arrays.asList("Blue Bay.txt","Blue Lake.txt","Blue Moon.txt"))),
                    "current folder and descendants only "+names);
            frame("results");
            keys(UP);frame(null);
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,DOWN));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,DOWN));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,MORE));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,MORE));
            check(middle.equals(find("INFO","bl").getString("findName")),"information for selected hit");
            frame("information");keys(BACK);
            check(middle.equals(hit("bl",3,1)),"information kept cursor");
            returnToArchive("bl");
            edit(MOON);submit(MOON);
            return null;
        });
        await("RESULTS");
        ui(()->{
            check("Blue Moon.txt".equals(hit(MOON,1,0)),"unique two-word T9 hit");
            frame("match");keys(MORE);frame("details");keys(BACK);frame(null);
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,DOWN));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,DOWN));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,OK));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,OK));
            find("BUSY",MOON);
            return null;
        });
        await("browse");
        ui(()->{
            browse(1,moon,ROOT,archive,trips,winter);frame("reveal");keys(BACK);
            return null;
        });
        await("browse");
        ui(()->{
            browse(0,winter,ROOT,archive,trips);keys(BACK);
            return null;
        });
        await("browse");
        ui(()->{
            browse(0,trips,ROOT,archive);
            edit(VANISHED);submit(VANISHED);
            return null;
        });
        await("RESULTS");
        ui(()->{
            check("Vanished.txt".equals(hit(VANISHED,1,0)),"stale target initially listed");
            return null;
        });
        check(store.delete(vanished),"delete synthetic target");
        ui(()->{keys(OK);return null;});
        await("ERROR");
        ui(()->{
            find("ERROR",VANISHED);frame("deleted");
            check(session.path.equals(Arrays.asList(ROOT,archive)),"failed reveal kept original path");
            return null;
        });
    }
    private void run()throws Exception{
        check(Build.HARDWARE.startsWith("ranchu"),"disposable ranchu emulator required");
        ContentResolver resolver=getTargetContext().getContentResolver();
        noFixtureGrant(resolver);
        try{
            control("reset");
            SafFiles store=new SafFiles(resolver);
            seed(store);
            resolver.takePersistableUriPermission(TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{
                launch();
                searches(store);
            }finally{
                try{
                    if(stage!=null){
                        ui(()->{
                            try{stage.home();}
                            finally{
                                try{if(app!=null)app.destroy();else if(session!=null)session.release(false);}
                                finally{stage.finish();}
                            }
                            return null;
                        });
                        waitForIdleSync();
                    }
                }finally{
                    removeMonitor(guard);
                    resolver.releasePersistableUriPermission(TREE,Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
        }finally{control("cleanup");}
        noFixtureGrant(resolver);
        check(!attemptedLaunch,"no chooser or external launch");
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" file search checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
