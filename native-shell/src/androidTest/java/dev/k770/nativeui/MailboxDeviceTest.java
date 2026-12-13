package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.messages.MailboxFixture;
import dev.k770.nativeui.messages.SonyMessagesApp;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. Private synthetic data only. No SMS provider or telephony operations. */
public final class MailboxDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private SonyMessagesApp app;
    private MailboxFixture data;
    private int checks,exits;
    private String route="";
    private Bundle args;
    private final StringBuilder log=new StringBuilder();

    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private void ui(Runnable work){
        Throwable[] error={null};
        runOnMainSync(()->{try{work.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private void attach(SonyApp app){
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,app);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private void keys(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
        }
    }
    private void frame(String name){frame(name,-1);}
    private void frame(String name,long millis){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=millis<0?view.copyNativeFrame():view.copyMotionFrame(millis);
        try(FileOutputStream out=new FileOutputStream(new File(dir,"mail023-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private void state(String name){
        Bundle b=app.save();check(name.equals(b.getString("page")),name+" got "+b.getString("page"));
    }
    private void panel(String screen){
        state("TEMPLATES");Bundle b=app.save().getBundle("panel");
        check(screen.equals(b.getString("screen")),screen+" got "+b.getString("screen"));
    }
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        SonyUi ui=new SonyUi(stage,view.artwork,view.chrome,view::invalidate,()->exits++,
                (id,b)->{route=id;args=b;});
        ui.motion=view.motion;
        data=new MailboxFixture(ui);app=data.app;attach(app);
        app.open("Msg_Drafts",null);app.resume();state("FOLDER");
    }
    private void exercise(){
        check(data.drafts()==6,"six local drafts");frame("drafts");
        view.motion.reset();frame("entry",1000);frame("settled",1500);
        keys(DOWN);
        for(int i=0;i<=6;i++)frame("move"+i,1600+i*40);
        keys(UP,MORE);state("OPTIONS");
        for(int i=0;i<=6;i++)frame("pop"+i,2000+i*40);
        keys(DOWN);frame("view-option");keys(OK);state("READ");frame("view");
        for(int i=0;i<20;i++)keys(DOWN);
        frame("bottom");check(app.save().getInt("scroll")>0,"clamped scroll");
        keys(BACK,MORE,DOWN,DOWN,OK);state("DETAILS");frame("details");
        keys(BACK,MORE,DOWN,DOWN,DOWN);frame("save-option");keys(OK);
        panel("DESTINATION");frame("destination");keys(OK);panel("TITLE");frame("title");
        keys(BACK,BACK);state("FOLDER");check(data.templates()==0,"title cancel");
        keys(MORE,DOWN,DOWN,DOWN,OK,OK);app.restore(app.save());panel("TITLE");
        keys(OK);state("TEMPLATE_SAVED");frame("saved");keys(OK);
        check(data.templates()==1&&data.text().length()==195&&data.title().length()==30,"named copy");
        check(data.drafts()==6,"copy keeps source");
        keys(MORE,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,OK);state("FOLDER");
        keys(OK);frame("marked");keys(DOWN,OK,MORE,OK);state("CONFIRM");frame("batch");
        app.key(SonyApp.LSK,0,1);state("CONFIRM");
        keys(MORE);state("FOLDER");check(data.drafts()==6,"No preserves");
        keys(MORE,OK);state("CONFIRM");app.restore(app.save());state("FOLDER");
        check(data.drafts()==6,"no replay of delete");
        app.open("Msg_Templates",null);panel("LIST");frame("templates");
        keys(DOWN);frame("template");keys(MORE);frame("template-more");
        keys(OK);panel("PREVIEW");frame("preview");keys(DOWN,DOWN);frame("preview-end");
        keys(OK,MORE,DOWN,OK);panel("EDIT");frame("edit");
        app.key(SonyApp.CLEAR,0,0);keys(OK);panel("TITLE");keys(OK);
        check(data.templates()==1&&data.text().length()==194,"edit replaces in place");
        keys(OK);panel("USE");frame("use");keys(DOWN,OK);
    }
    private void handoff(){
        check("MmsCompose".equals(route)&&data.text().equals(args.getString("body")),"MMS draft handoff");
        keys(OK,UP,OK);
    }
    private void use(){
        check("Msg_Email_WriteNew".equals(route)&&data.text().equals(args.getString("body")),"email body handoff");
        keys(OK,OK);state("BODY");frame("composer");
        Bundle b=app.save();
        check(data.text().equals(b.getBundle("body").getString("text")),"exact text");
        check(b.getBundle("number").getString("text").isEmpty(),"no recipient");
        app.open("Msg_Templates",null);keys(DOWN);app.key(SonyApp.CLEAR,0,0);
        panel("DELETE");frame("delete");keys(MORE);check(data.templates()==1,"No keeps template");
        app.key(SonyApp.CLEAR,0,0);keys(YES);check(data.templates()==0,"template removed");
        app.open("Msg_Inbox",null);frame("denied");keys(OK);state("SETUP");keys(BACK);data.history(false);frame("inbox");
        keys(DOWN,OK);state("THREAD");frame("thread");
        keys(DOWN,OK);state("READ");frame("read");
        check(app.save().getLong("message_id")==22,"read expected message");
        data.history(true);keys(RIGHT);check(app.save().getLong("message_id")==21,"next after insertion");
        keys(LEFT,MORE);state("OPTIONS");data.history(true);keys(BACK,BACK);state("THREAD");
        check(app.save().getInt("selected")==2,"focused message retained");
        keys(BACK);state("FOLDER");check(app.save().getInt("selected")==2,"sender retained");frame("refreshed");
        keys(OK,DOWN,DOWN,OK,YES);state("BODY");
        check("5550120".equals(app.save().getBundle("number").getString("text")),"reply to displayed sender");
        app.open("Msg_Drafts",null);keys(UP,OK);
    }
    private void cleanupDrafts(){
        check("MmsInbox".equals(route)&&args.getBoolean("drafts"),"MMS shortcut after journal");
        keys(DOWN,DOWN,MORE,DOWN,DOWN,DOWN,DOWN,DOWN,DOWN,OK);state("FOLDER");
        check("-8 -7 -6 -5 -4 -3 -2".equals(data.ids()),"reply archived prior composer "+data.ids());
        keys(DOWN,DOWN,OK,DOWN,OK,MORE,OK);state("CONFIRM");keys(YES);
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);waitForIdleSync();
            ui(this::exercise);waitForIdleSync();
            ui(this::handoff);waitForIdleSync();
            ui(this::use);waitForIdleSync();
            ui(this::cleanupDrafts);
            long deadline=SystemClock.uptimeMillis()+5000;
            while(data.drafts()!=5&&SystemClock.uptimeMillis()<deadline)SystemClock.sleep(40);
            waitForIdleSync();
            ui(()->{check("-8 -7 -4 -3 -2".equals(data.ids()),"delete only reviewed draft IDs "+data.ids());
                check(data.journalPreserved(),"exclude active journal");state("FOLDER");
                keys(DOWN,OK);state("BODY");keys(BACK,YES);
                check(data.drafts()==6,"local Save preserves journal as a row and edits the existing draft in place");});
            log.append("PASS private drafts, named template lifecycle, animated lists, conversation identity and reply review\n");
        }finally{
            ui(()->{if(data!=null)data.clear();stage.finish();});
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" mailbox checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
