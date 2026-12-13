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

/** Isolated emulator only. All mailbox rows are synthetic and the host only records routes. */
public final class MailActionDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private MailboxFixture data;
    private SonyMessagesApp app;
    private int checks,exits,routes;
    private String route,recipient;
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
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        SonyUi host=new SonyUi(stage,view.artwork,view.chrome,view::invalidate,()->exits++,
                (id,args)->{routes++;route=id;recipient=args==null?null:args.getString("number");});
        host.motion=view.motion;
        data=new MailboxFixture(host);app=data.app;
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,app);
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
        app.open("Msg_Drafts",null);app.resume();state("FOLDER");
    }
    private void keys(int... codes){
        for(int code:codes){
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));
            stage.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
        }
    }
    private void digits(String text){
        for(int i=0;i<text.length();i++)keys(KEYCODE_0+text.charAt(i)-'0');
    }
    private Bundle state(String expected){
        Bundle b=app.save();
        check(expected.equals(b.getString("page")),expected+" got "+b.getString("page"));
        return b;
    }
    private void read(long id){
        long actual=state("READ").getLong("message_id");
        check(actual==id,"expected message "+id+" got "+actual);
    }
    private void frame(String name){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=view.copyNativeFrame();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"mail45-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private void inbox(){
        app.open("Msg_Inbox",null);data.actionHistory(false);state("FOLDER");
    }
    private void find(){
        keys(MORE,UP);state("OPTIONS");keys(OK);state("FIND");
    }
    private void results(int expected){
        // Keep the main looper free for the asynchronous search callback.
        long end=SystemClock.uptimeMillis()+5000;
        int[] count={-1};
        do{
            ui(()->count[0]=state("RESULTS").getInt("hits",-1));
            if(count[0]>=0)break;
            SystemClock.sleep(25);
        }while(SystemClock.uptimeMillis()<end);
        check(count[0]==expected,"expected "+expected+" hits got "+count[0]);
    }
    private void privateDrafts(){
        ui(()->{
            check(data.drafts()==6,"private draft fixture");
            find();digits("5550103");keys(OK);
        });
        results(1);
        ui(()->{
            frame("draft-results");keys(OK);read(-4);frame("draft-read");
            keys(BACK);state("RESULTS");keys(BACK);state("FIND");keys(BACK);state("FOLDER");
            check("-7 -6 -5 -4 -3 -2".equals(data.ids()),"search preserved private drafts");
        });
    }
    private void inboxSearch(){
        ui(()->{
            inbox();keys(DOWN,MORE,UP);state("OPTIONS");frame("find-option");
            keys(OK);state("FIND");digits("6338");frame("find-digits");
            keys(OK);state("RESULTS");keys(BACK);state("FIND");keys(BACK);state("FOLDER");
        });
        ui(()->{
            check(state("FOLDER").getInt("selected")==1,"cancel kept folder focus");
            digits("6338");state("FIND");keys(OK);
        });
        results(3); // Two received messages in one conversation, one in another. Exclude the sent reply.
        ui(()->{
            frame("results");keys(DOWN,UP,DOWN);
            keys(OK);state("RESULTS"); // The newly selected hit has not been drawn.
            frame("result-selected");app.key(SonyApp.SELECT,0,1);state("RESULTS");
            keys(OK);read(22);frame("read");
            keys(LEFT);read(30);keys(RIGHT);read(22);keys(RIGHT);read(21);
            keys(BACK);state("RESULTS");
        });
        results(3);
        ui(()->{
            frame("results-back");
            keys(OK);read(21);keys(BACK);state("RESULTS");
            data.actionHistory(true);
        });
        results(2);
        ui(()->{
            frame("refreshed");keys(BACK);
            check("6338".equals(state("FIND").getString("find")),"edit kept query");
            keys(BACK);check(state("FOLDER").getInt("selected")==1,"return kept folder focus");
        });
    }
    private void threadSearch(){
        ui(()->{
            data.actionHistory(false);keys(OK);state("THREAD");keys(DOWN,DOWN);find();digits("5550177");keys(OK);
        });
        results(1); // The other conversation contains the same body number.
        ui(()->{
            frame("thread-results");keys(OK);read(22);keys(BACK,BACK,BACK);
            check(state("THREAD").getInt("selected")==2,"return kept thread focus");
            find();digits("5550199");keys(OK);
        });
        results(0);
        ui(()->{
            frame("no-matches");keys(BACK);state("FIND");keys(BACK);state("THREAD");
            find();keys(KEYCODE_STAR,KEYCODE_2,KEYCODE_8,KEYCODE_POUND,KEYCODE_2,KEYCODE_2,KEYCODE_2);
            check("at c".equals(state("FIND").getString("find")),"multi-tap and space");
            app.restore(app.save());data.actionHistory(false);
            Bundle saved=state("FIND");
            check("at c".equals(saved.getString("find"))&&saved.getBoolean("find_letters"),"restore abc input");
            frame("find-abc");keys(OK);
        });
        results(1);
        ui(()->{
            frame("abc-results");app.restore(app.save());data.actionHistory(false);
            check("at c".equals(state("FIND").getString("find")),"results restore to query");
            keys(BACK);state("THREAD");
        });
    }
    private void memberships(){
        ui(()->{
            app.open("Msg_SavedItems",null);data.savedRows(false);
            digits("6338");state("FIND");keys(OK);
        });
        results(2);
        ui(()->{
            frame("saved-results");keys(OK);read(30);
            data.savedRows(true);keys(RIGHT);read(23);
            keys(LEFT);state("RESULTS");
        });
        results(1);
        ui(()->{
            frame("saved-refresh");keys(OK);read(23);
            app.pause();app.resume();data.savedRows(true);
            check("6338".equals(state("FIND").getString("find")),"paused hit returns to query");
            keys(OK);
        });
        results(1);
        ui(()->{
            frame("saved-reopen");keys(OK);read(23);
            app.restore(app.save());data.savedRows(true);
            check("6338".equals(state("FIND").getString("find")),"restored hit returns to query");
            keys(BACK);state("FOLDER");
        });
    }

    private void openMessage(){
        inbox();keys(DOWN,OK);state("THREAD");keys(DOWN,OK);read(22);
    }
    private void inline(){
        openMessage();
        frame("underline");
        keys(DOWN,OK);read(22);
        frame("highlight");
        keys(OK);state("NUMBER_ACTIONS");frame("inline-review");
        keys(BACK,BACK);read(22);keys(DOWN);frame("next-link");
        keys(OK);state("NUMBER_ACTIONS");frame("next-review");
        keys(BACK,BACK,BACK);state("THREAD");
        app.open("Msg_Drafts",null);data.longDigits();
        keys(MORE,DOWN,OK);read(-42);frame("long");
        keys(DOWN);frame("long-highlight");keys(OK);read(-42);
        keys(DOWN,DOWN);frame("long-end");keys(BACK);state("FOLDER");
    }
    private void reviewGuards(){
        openMessage();keys(MORE,UP);state("OPTIONS");frame("use-option");
        keys(OK);state("NUMBERS");frame("numbers");
        app.key(SonyApp.SELECT,0,1);state("NUMBERS");
        keys(DOWN,OK);state("NUMBERS"); // Moving invalidates the previously drawn selection.
        frame("number-selected");keys(OK);state("NUMBER_ACTIONS");
        keys(OK);state("NUMBER_ACTIONS"); // The action popup has not been drawn yet.
        frame("actions");app.key(SonyApp.LSK,0,1);state("NUMBER_ACTIONS");
        keys(DOWN,OK);state("NUMBER_ACTIONS");
        keys(BACK);state("NUMBERS");keys(BACK);read(22);

        app.key(SonyApp.CALL,0,1);read(22);
        keys(KEYCODE_CALL);state("NUMBERS");frame("call-key");
        app.pause();read(22);app.resume();data.actionHistory(false);read(22);
        keys(KEYCODE_CALL);state("NUMBERS");frame("before-restore");keys(OK);
        state("NUMBER_ACTIONS");frame("restore-actions");
        app.restore(app.save());data.actionHistory(false);read(22);
    }
    private void changedMessage(){
        keys(KEYCODE_CALL,DOWN);state("NUMBERS");frame("before-change");
        keys(OK);state("NUMBER_ACTIONS");frame("review");
        // Even the chosen number remains the same. A new body requires a fresh review.
        data.actionHistory(true);keys(OK);read(22);frame("changed");
    }
    private void checkHost(int count,String id,String number){
        // SonyUi posts routes and exits. Check after those callbacks have run.
        waitForIdleSync();
        ui(()->{
            check(exits==0,"unexpected host exit");
            check(routes==count,"expected "+count+" routes got "+routes+" last "+route);
            if(count>0)check(id.equals(route)&&number.equals(recipient),"wrong route or number for "+id);
        });
    }
    private void handoffs(){
        ui(()->{
            openMessage();keys(KEYCODE_CALL);state("NUMBERS");frame("sender");
            keys(OK);state("NUMBER_ACTIONS");frame("dial");keys(OK);
        });
        checkHost(1,"Dial","5550120");
        ui(()->{
            openMessage();keys(KEYCODE_CALL,DOWN,DOWN);state("NUMBERS");frame("second-body-number");
            keys(OK,DOWN,DOWN);state("NUMBER_ACTIONS");frame("save");keys(OK);
        });
        checkHost(2,"NewContact","5550188");
        ui(()->{
            openMessage();keys(KEYCODE_CALL,DOWN);state("NUMBERS");frame("first-body-number");
            keys(OK,DOWN);state("NUMBER_ACTIONS");frame("send");keys(OK);
            Bundle editor=state("BODY");frame("composer");
            check("5550177".equals(editor.getBundle("number").getString("text")),"prefilled recipient");
            check("".equals(editor.getBundle("body").getString("text")),"composer must be empty");
            check(data.drafts()==6,"actions preserved saved drafts");
        });
        checkHost(2,"NewContact","5550188");
    }
    // Only replay the two checked editor arguments on the isolated launcher.
    // No action key, call request, permission grant or provider write follows.
    private void phoneEditors(){
        check(android.os.Build.HARDWARE.startsWith("ranchu"),"emulator required");
        for(String permission:new String[]{android.Manifest.permission.CALL_PHONE,
                android.Manifest.permission.WRITE_CONTACTS,android.Manifest.permission.READ_CONTACTS})
            check(stage.checkSelfPermission(permission)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"denied fixture");
        stage.home();
        Bundle args=new Bundle();args.putString("number","5550120");
        stage.openSonyApp("Dial",args);
        check("phone".equals(stage.activeApp().appId()),"dial editor");
        check("5550120".equals(stage.activeApp().save().getBundle("dial").getString("text")),"dial editor filled");
        frame("dial-editor");stage.home();
        args.putString("number","5550188");
        stage.openSonyApp("NewContact",args);
        Bundle card=stage.activeApp().save();
        check("5550188".equals(card.getString("editNumber"))&&card.getLong("contact")==-1
                &&!card.getBoolean("operationPending"),"unsaved contact prefilled");
        frame("new-contact");stage.home();
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            check(stage.originalView!=null,"launcher ready");
            ui(this::setup);waitForIdleSync();
            privateDrafts();inboxSearch();threadSearch();memberships();
            log.append("PASS private drafts, inbox and thread search, navigation, refresh and restore\n");
            ui(this::inline);checkHost(0,null,null);
            ui(this::reviewGuards);checkHost(0,null,null);
            ui(this::changedMessage);checkHost(0,null,null);
            handoffs();ui(this::phoneEditors);
            log.append("PASS number review, cancellation, stale data and isolated handoffs\n");
        }finally{
            ui(()->{if(data!=null)data.clear();stage.finish();});
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" mail action checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
