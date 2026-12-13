package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.phone.BookFixture;
import dev.k770.nativeui.phone.SonyPhoneApp;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import static android.view.KeyEvent.*;

/** Isolated emulator. All system controls and data sources are synthetic. */
public final class PhonebookDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private final BookFixture fake=new BookFixture();
    private Fixture fixture;
    private SonyPhoneApp phone;
    private String route="";
    private Bundle args;
    private int checks,exits;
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
        try(FileOutputStream out=new FileOutputStream(new File(dir,"book26-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private static final class Fixture extends android.app.Activity {
        final String prefix="book-"+java.util.UUID.randomUUID()+"-";
        final java.util.Set<String> names=new java.util.HashSet<>();
        boolean allowed=true;
        Fixture(Context base){attachBaseContext(base);}
        @Override public Context getApplicationContext(){return this;}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){
            names.add(prefix+name);return getBaseContext().getSharedPreferences(prefix+name,mode);
        }
        @Override public SharedPreferences getPreferences(int mode){return getSharedPreferences("activity",mode);}
        @Override public int checkSelfPermission(String perm){
            return allowed&&(android.Manifest.permission.READ_CONTACTS.equals(perm)||
                    android.Manifest.permission.WRITE_CONTACTS.equals(perm))?0:-1;
        }
        void clean(){for(String name:names)getBaseContext().deleteSharedPreferences(name);}
    }
    private static Object field(Object owner,String name){
        try{
            Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
        }catch(Exception e){throw new AssertionError(e);}
    }
    private void state(String name){
        Object actual=field(field(phone,"card"),"page");
        check(name.equals(String.valueOf(actual)),name+" actual "+actual+" screen "+field(phone,"page"));
    }
    private void contacts(){check(phone.open("Phonebook",null),"Contacts route");}
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        fixture=new Fixture(stage);
        SonyUi ui=new SonyUi(fixture,view.artwork,view.chrome,view::invalidate,()->exits++,
                (id,b)->{route=id;args=b;});
        ui.motion=view.motion;
        phone=fake.create(ui);
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,phone);
        }catch(Exception e){throw new AssertionError(e);}
        contacts();phone.resume();
    }
    private void digits(String value){for(char c:value.toCharArray())keys(KEYCODE_0+c-'0');}
    private void create(){
        frame("contacts");keys(OK);state("FORM");frame("new");keys(MORE);
        check(fake.saves==0&&phone.save().getInt("page")==1,"blank discarded");
        keys(OK,OK);state("FIELD");keys(KEYCODE_2);frame("name");keys(YES,DOWN,OK);
        digits("000");frame("number");keys(YES);state("TYPE");frame("type");
        keys(OK);frame("mobile");keys(OK);digits("001");keys(YES,DOWN,DOWN);frame("work-type");
        keys(OK);state("FORM");frame("numbers");
        keys(RIGHT);frame("email");keys(RIGHT);frame("media");keys(RIGHT);frame("work");
        keys(OK,KEYCODE_3,YES,DOWN,DOWN,OK,KEYCODE_4,YES);frame("street");
        keys(RIGHT,DOWN,OK);state("DATE");digits("31022004");keys(YES);
        check(!field(field(phone,"card"),"notice").equals(""),"invalid date blocked");
        keys(YES);digits("29022004");frame("birthday");keys(YES);state("FORM");frame("info");
        keys(KEYCODE_DEL);state("CLEAR_FIELD");frame("delete-field");keys(MORE,BACK);
        state("CONFIRM");frame("confirm");keys(BACK);state("FORM");
        phone.key(SonyApp.RSK,0,1);check(fake.saves==0,"repeat Save");
        keys(MORE,MORE);state("SAVING");check(fake.saves==1&&fake.correct(),"copy of completed card");
        Bundle saved=phone.save();check(saved.size()==3&&saved.getBoolean("operationPending"),"no private card state");
        fake.finish(false);frame("conflict");keys(YES,MORE);check(fake.saves==2,"explicit retry");
        fake.finish(true);frame("saved");keys(OK);
        check(phone.save().getInt("page")==1,"success to contacts");
    }
    private void reader(){
        contacts();keys(DOWN,RIGHT);frame("switch");keys(OK);state("READER");frame("reader");
        keys(MORE);frame("options");keys(OK);
    }
    private void sms(){
        check(route.equals("Msg_WriteNew")&&"5550101".equals(args.getString("address")),"draft uses shown number");
        keys(DOWN,YES);
    }
    private void email(){
        check(route.equals("Msg_Email_WriteNew")&&"amy@example.invalid".equals(args.getString("to")),"draft email");
        keys(UP,MORE,DOWN,OK);state("FORM");frame("existing");
        keys(RIGHT);frame("web");keys(RIGHT,OK);state("ANDROID");frame("android");
        keys(MORE);check(fake.edits==0,"cancel Android");
        keys(OK,YES);check(fake.edits==1,"explicit editor handoff");
        phone.pause();phone.resume();state("FORM");
        check((int)field(field(phone,"card"),"tab")==2,"media tab restored");
        keys(DOWN,DOWN,OK);
        check(field(field(phone,"commands"),"key").equals("5550100"),"voice command for first number");
        keys(BACK,DOWN,OK);
        check(field(field(phone,"commands"),"key").equals("5550101"),"voice command for second number");
        keys(BACK,RIGHT,RIGHT,DOWN,OK);state("DATE");keys(YES,BACK);state("READER");check(fake.saves==2,"yearless birthday remained unchanged");
        phone.pause();fixture.allowed=false;phone.resume();
        check(phone.save().getInt("page")==1&&field(field(phone,"card"),"card")==null,"drop revoked contact");
        fixture.allowed=true;fake.limited=true;contacts();keys(DOWN,OK);state("READER");
        keys(MORE,DOWN,OK);state("ANDROID");keys(BACK,BACK);
        fake.limited=false;fake.missing=true;keys(OK);state("MISSING");keys(OK);fake.missing=false;
        contacts();keys(OK,OK,KEYCODE_2,YES,MORE);state("SAVING");contacts();fake.finish(true);
        check(phone.save().getInt("page")==1,"ignore stale completion");
    }
    private void groups(){
        contacts();keys(MORE);frame("book-options");keys(DOWN,DOWN,OK);frame("groups");
        keys(OK,KEYCODE_2,YES,OK);frame("choose");keys(OK,MORE,DOWN);frame("group");
        keys(OK,DOWN);frame("members");keys(OK);state("READER");keys(BACK,KEYCODE_DEL);
        frame("remove");keys(YES,MORE,BACK);
        contacts();keys(MORE,KEYCODE_STAR);digits("382");
    }
    private void search(){
        Object finder=field(phone,"finder");
        check("".equals(field(finder,"status")),"search ready");
        check("[Eva]".equals(field(finder,"names").toString()),"keypad name");
        frame("search");keys(OK);
        check(phone.save().getLong("selectedRowId")==92,"found Eva");
        contacts();keys(MORE,KEYCODE_STAR);digits("0101");
    }
    private void waitSearch(){
        long end=SystemClock.uptimeMillis()+6000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]="".equals(field(field(phone,"finder"),"status")));
            if(ready[0])return;
            SystemClock.sleep(40);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Search timeout");
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);ui(this::create);ui(this::reader);ui(this::sms);ui(this::email);ui(this::groups);
            waitSearch();ui(this::search);waitSearch();
            ui(()->{
                check("[Amy]".equals(field(field(phone,"finder"),"names").toString()),"number suffix");
                frame("search-number");keys(BACK,BACK);
                check(exits==0,"all keys remained in phonebook");
            });
            waitForIdleSync();
        }finally{ui(()->{stage.home();if(phone!=null)phone.destroy();if(fixture!=null)fixture.clean();stage.finish();});}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" phonebook checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}