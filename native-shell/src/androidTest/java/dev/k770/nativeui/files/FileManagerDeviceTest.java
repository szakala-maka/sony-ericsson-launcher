package dev.k770.nativeui.files;

import android.app.Instrumentation;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.view.KeyEvent;
import dev.k770.nativeui.*;
import dev.k770.nativeui.files.FilesTransfer.Info;
import java.io.*;
import java.lang.reflect.Field;
import java.util.*;
import static android.view.KeyEvent.*;

/** Isolated temporary DocumentsProvider and launcher fixtures. No mounted or user files. */
public final class FileManagerDeviceTest extends Instrumentation {
    private static final String AUTHORITY="dev.k770.launcher.test.documents";
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private static final String TEST_PREFS="layouts-test-"+UUID.randomUUID();
    private NativeLauncherActivity stage;
    private FilesSession session;
    private SonyFilesApp app;
    private SonyUi ui;
    private SharedPreferences prefs;
    private int checks;
    private Bitmap call,contour,video;
    private final StringBuilder log=new StringBuilder();

    private void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        checks++;
    }
    private ContentResolver resolver(){return getTargetContext().getContentResolver();}
    private Bundle control(String command,Bundle args){
        return resolver().call(Uri.parse("content://"+AUTHORITY+"/fixture-control"),"fixture.control",command,args);
    }
    private Info sample(SafFiles store,String folder,String name,String mime,String asset)throws Exception{
        String id=store.create(folder,mime,name);
        try(InputStream input=getTargetContext().getAssets().open(asset);OutputStream out=store.write(id)){
            byte[] buf=new byte[16384];
            for(int n;(n=input.read(buf))!=-1;)out.write(buf,0,n);
        }
        return store.info(id);
    }
    private void provider()throws Exception{
        Uri tree=DocumentsContract.buildTreeDocumentUri(AUTHORITY,"root");
        String root=DocumentsContract.buildDocumentUriUsingTree(tree,"root").toString();
        SafFiles store=new SafFiles(resolver());
        try{
            check(control("reset",null)!=null,"reset test provider");
            String a=store.create(root,LocalFiles.DIRECTORY,"From");
            String b=store.create(root,LocalFiles.DIRECTORY,"Copied");
            String c=store.create(root,LocalFiles.DIRECTORY,"Moved");
            Info first=sample(store,a,"A.jpg","image/jpeg","sony/idle/Call.jpg");
            Info second=sample(store,a,"Picture (1).jpg","image/jpeg","sony/idle/Contour.jpg");
            try(InputStream in=store.read(first.uri)){call=BitmapFactory.decodeStream(in);}
            try(InputStream in=store.read(second.uri)){contour=BitmapFactory.decodeStream(in);}
            check(call!=null&&contour!=null,"image sources");
            List<Info> rows=Arrays.asList(first,second);
            String copied=FilesBatch.run(store,rows,b,false,new FilesTransfer.Job());
            check(copied.startsWith("Copied 2 of 2"),copied);
            check(store.children(a).size()==2&&store.children(b).size()==2,"copy kept originals");
            String conflict=FilesBatch.run(store,rows,b,true,new FilesTransfer.Job());
            check(conflict.startsWith("Moved 0 of 2")&&store.children(a).size()==2,conflict);
            String moved=FilesBatch.run(store,rows,c,true,new FilesTransfer.Job());
            check(moved.startsWith("Moved 2 of 2"),moved);
            check(store.children(a).isEmpty()&&store.children(c).size()==2,"verified move");
            String removed=FilesBatch.run(store,store.children(c),null,false,new FilesTransfer.Job());
            check(removed.startsWith("Deleted 2 of 2")&&store.children(c).isEmpty(),removed);
            Info demo=sample(store,a,"Demo tour.mp4","video/mp4","sony/fs/tpa/user/video/Demo tour.mp4");
            CancellationSignal cancelled=new CancellationSignal();cancelled.cancel();
            try{VideoThumbnail.read(getTargetContext(),demo,144,cancelled);throw new AssertionError("cancelled frame");}
            catch(OperationCanceledException expected){checks++;}
            video=VideoThumbnail.read(getTargetContext(),demo,144,new CancellationSignal());
            check(video!=null&&Math.max(video.getWidth(),video.getHeight())<=144,"bounded video thumbnail");
            log.append("PASS temporary SAF copy, conflict, move, delete and silent video thumbnail ").append(video.getWidth()).append("x").append(video.getHeight()).append('\n');
        }finally{control("cleanup",null);}
    }
    private void key(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
        }
    }
    private int selected(){return app.save().getInt("selected");}
    private void state(String name){
        String mode=app.save().getString("mode");
        check(name.equals(mode),"expected "+name+" got "+mode);
    }
    private void frame(String name)throws Exception{
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap bitmap=stage.originalView.copyNativeFrame();
        check(stage.originalView.renderError()==null,name+" "+stage.originalView.renderError());
        try(FileOutputStream file=new FileOutputStream(new File(dir,"files28-"+name+".png"))){
            check(bitmap.compress(Bitmap.CompressFormat.PNG,100,file),"export "+name);
        }finally{bitmap.recycle();}
    }
    private Info row(String name,String mime,boolean directory){
        return new Info(session.tree+"/"+name,name,name,mime,128,1796257800000L,directory,!directory,true,true,directory);
    }
    private void open(String title,int count)throws Exception{
        if(app!=null)app.destroy();
        session=FilesSession.obtain(stage,null);
        session.ready=session.writable=session.started=true;
        session.title=title;session.tree="content://fixture/tree/"+title;
        session.path.add(session.tree);session.folder=row(title,LocalFiles.DIRECTORY,true);
        for(int i=0;i<count;i++){
            if(title.equals("Videos"))session.entries.add(row(i==0?"Demo tour.mp4":"Take-off.3gp","video/mp4",false));
            else if(title.equals("Other"))session.entries.add(row("My friends",LocalFiles.DIRECTORY,true));
            else session.entries.add(row(i==0?"A.jpg":"Picture ("+i+").jpg","image/jpeg",false));
        }
        session.pictures=new PictureBrowser(session.entries,title);
        app=new SonyFilesApp(ui,prefs);app.restore(session.save());
        Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
        f.setAccessible(true);f.set(stage,app);
        check(app.open("FileManager",null),"Files route");state("browse");
    }
    // Supply decoded samples to the UI without requesting persistent access to the disposable tree.
    private void fill()throws Exception{
        Bitmap first=stage.originalView.copyNativeFrame();first.recycle();
        Field field=FilesSession.class.getDeclaredField("page");field.setAccessible(true);
        Bitmap[] page=(Bitmap[])field.get(session);
        for(int i=0;i<page.length;i++)page[i]="Other".equals(session.title)?null:"Videos".equals(session.title)?video:i%2==0?call:contour;
    }
    @SuppressWarnings("unchecked")
    private void menu(String name)throws Exception{
        key(MORE);state("more");
        java.lang.reflect.Method method=SonyFilesApp.class.getDeclaredMethod("actions");method.setAccessible(true);
        List<String> rows=(List<String>)method.invoke(app);
        int target=rows.indexOf(name);check(target>=0,name+" missing");
        for(int i=0;i<target;i++)key(DOWN);
        check(app.save().getInt("menu_selected")==target,"menu cursor "+name);
    }
    private void view(int from,int to,String capture)throws Exception{
        menu("View mode");key(OK);
        check("View mode".equals(app.save().getString("submenu")),"View mode submenu");
        check(app.save().getInt("menu_selected")==from,"retained view "+from);
        if(capture!=null)frame(capture);
        for(int i=from;i!=to;i=(i+1)%4)key(DOWN);
        key(YES);state("browse");fill();
    }
    private void controls()throws Exception{
        stage.home();
        stage.originalView.freezeComparison(1748868000000L,0);
        ui=new SonyUi(stage,stage.originalView.artwork,stage.originalView.chrome,()->{},()->{
            throw new AssertionError("Unexpected exit");
        },(id,args)->{throw new AssertionError("Unexpected route "+id);});
        prefs=stage.getSharedPreferences(TEST_PREFS,Context.MODE_PRIVATE);
        new FileMotionClock(ui).begin(-1);
        open("Pictures",2);fill();frame("five");
        view(0,1,"five-options");frame("three");
        view(1,2,"three-options");frame("thumbnail");
        view(2,3,"thumbnail-options");frame("list");
        view(3,0,"list-options");
        key(RIGHT);check(selected()==1,"move before view switch");
        view(0,2,null);check(selected()==1,"preserve item");frame("second");
        open("Videos",2);fill();frame("videos");
        view(1,0,"videos-options");frame("videos-five");
        view(0,2,null);frame("videos-thumbnail");view(2,3,null);frame("videos-list");
        Intent intent=app.videoIntent(session.entries.get(0));
        check(intent.getComponent().getClassName().endsWith(".media.SonyVideoActivity"),"explicit video player");
        check(intent.getData().toString().equals(session.entries.get(0).uri),"video URI");
        Info direct=new Info("/fixture/sample.mp4","fixture","sample.mp4","video/mp4",20,2,false,true,false,false,false);
        Uri link=app.videoIntent(direct).getData();
        check("content".equals(link.getScheme())&&!link.toString().contains("/fixture/"),"private video link");
        open("Other",1);frame("other");
        view(3,0,"other-options");frame("folder-five");view(0,1,null);frame("folder-three");
        view(1,2,null);frame("folder-thumbnail");
        open("Pictures",2);fill();view(2,0,null);
        menu("Mark");key(MORE);state("file-help");key(BACK);state("more");key(OK);frame("mark-options");key(OK);state("browse");
        check(app.save().getBoolean("marking"),"entered mark mode");
        key(YES);frame("marked");key(RIGHT,OK);frame("marked-two");
        key(MORE);frame("selection");key(DOWN,DOWN,DOWN,OK);state("more");
        check("Manage file".equals(app.save().getString("submenu")),"batch manage");
        frame("manage");key(BACK,UP,OK);state("review");frame("share");
        app.key(SonyApp.SELECT,0,1);state("review");
        key(BACK);state("browse");key(KEYCODE_DEL);state("review");frame("delete");
        key(MORE);state("browse");check(!session.busy,"no writes after No");
        Intent share=app.shareIntent(session.entries);
        check(Intent.ACTION_SEND_MULTIPLE.equals(share.getAction())&&share.getClipData().getItemCount()==2,"multi send");
        check("image/jpeg".equals(share.getType())&&share.getFlags()==Intent.FLAG_GRANT_READ_URI_PERMISSION,"MIME and read-only flags");
        check("*/*".equals(app.shareIntent(Arrays.asList(session.entries.get(0),direct)).getType()),"mixed type");
        key(BACK);check(!app.save().getBoolean("marking"),"exit marks");
        open("Pictures",27);fill();key(LEFT);check(selected()==26,"wrap across page");fill();frame("page2");
        key(UP);check(selected()==21,"five columns");key(DOWN);check(selected()==26,"last short row");
        key(RIGHT);check(selected()==0,"horizontal wrap");fill();frame("page1");
        view(0,1,null);key(DOWN);check(selected()==3,"three columns");view(1,2,null);frame("many");
        open("Pictures",33);menu("Mark");key(OK,DOWN,OK);state("result");
        check(app.save().getString("result_body").contains("32"),"bounded mark all");
        key(BACK,BACK);state("browse");
        check(prefs.getAll().size()==4,"three remembered layouts and history");
        for(String k:prefs.getAll().keySet())check(!k.contains("fixture"),"no path in preferences");
    }
    private void run()throws Exception{
        provider();
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long deadline=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(80);
            Throwable[] error={null};
            runOnMainSync(()->{try{controls();}catch(Throwable e){error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);
        }finally{
            runOnMainSync(()->{stage.home();if(app!=null)app.destroy();stage.finish();});
            waitForIdleSync();
            getTargetContext().deleteSharedPreferences(TEST_PREFS);
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" file manager checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
