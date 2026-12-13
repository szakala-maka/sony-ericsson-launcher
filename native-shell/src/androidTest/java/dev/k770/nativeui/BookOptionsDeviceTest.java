package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import dev.k770.nativeui.phone.BookFixture;
import dev.k770.nativeui.phone.SonyPhoneApp;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import static android.Manifest.permission.*;
import static android.view.KeyEvent.*;

/** Physical keys on the launcher, synthetic contacts and radio, disposable local card. */
public final class BookOptionsDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,OK=KEYCODE_DPAD_CENTER,
            YES=KEYCODE_SOFT_LEFT,MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private final BookFixture fake=new BookFixture();
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private Fixture fixture;
    private SonyPhoneApp phone;
    private int checks;

    private static final class Fixture extends android.app.Activity {
        final String prefix="book41-"+UUID.randomUUID()+"-";
        final Set<String> names=new HashSet<>();
        final File directory;
        boolean contacts=true;
        Fixture(Context base){
            attachBaseContext(base);
            directory=new File(base.getCacheDir(),prefix+"card");
            if(!directory.mkdir())throw new AssertionError("temporary card directory");
        }
        @Override public File getNoBackupFilesDir(){return directory;}
        @Override public Context getApplicationContext(){return this;}
        @Override public SharedPreferences getSharedPreferences(String name,int mode){
            names.add(prefix+name);
            return getBaseContext().getSharedPreferences(prefix+name,mode);
        }
        @Override public SharedPreferences getPreferences(int mode){return getSharedPreferences("activity",mode);}
        @Override public int checkSelfPermission(String perm){
            return READ_PHONE_STATE.equals(perm)||contacts&&(READ_CONTACTS.equals(perm)||WRITE_CONTACTS.equals(perm))?0:-1;
        }
        @Override public void startActivity(Intent intent){throw new AssertionError("unexpected external action");}
        @Override public void startActivityForResult(Intent intent,int code){throw new AssertionError("unexpected picker");}
        void clean(){
            for(String name:names)getBaseContext().deleteSharedPreferences(name);
            File[] files=directory.listFiles();
            if(files!=null)for(File file:files)if(!file.delete())throw new AssertionError("card cleanup");
            if(!directory.delete())throw new AssertionError("directory cleanup");
        }
    }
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
    private void frame(String name){
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        Bitmap b=view.copyNativeFrame();
        try(FileOutputStream out=new FileOutputStream(new File(dir,"book41-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private static Object field(Object owner,String name){
        try{
            Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
        }catch(Exception e){throw new AssertionError(e);}
    }
    private Object book(String name){return field(field(phone,"bookOptions"),name);}
    private String body(){return (String)book("body");}
    private void page(String panel,String expected){
        String actual=String.valueOf(field(field(phone,panel),"page"));
        check(expected.equals(actual),panel+" expected "+expected+" actual "+actual);
    }
    private void page(String expected){page("bookOptions",expected);}
    private void await(String expected){
        long end=SystemClock.uptimeMillis()+12000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=expected.equals(String.valueOf(book("page"))));
            if(ready[0])return;
            SystemClock.sleep(40);
        }while(SystemClock.uptimeMillis()<end);
        ui(()->page(expected));
    }
    private void setup(){
        stage.home();view=stage.originalView;view.freezeComparison(1748868000000L,0);
        fixture=new Fixture(stage);
        SonyUi ui=new SonyUi(fixture,view.artwork,view.chrome,view::invalidate,
                ()->{throw new AssertionError("unexpected exit");},
                (id,args)->{throw new AssertionError("unexpected route "+id);});
        ui.motion=view.motion;
        phone=fake.create(ui);
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,phone);
        }catch(Exception e){throw new AssertionError(e);}
        check(phone.open("Phonebook",null),"open Contacts");phone.resume();
        check((int)field(phone,"contactSelected")==0,"New contact selected");
        keys(MORE);page("ROOT");frame("options");
        keys(MORE);page("INFO");check(!body().isEmpty(),"Speed dial help");frame("info");
        keys(BACK,DOWN,DOWN);page("ROOT");check((int)book("root")==2,"Groups focused");frame("groups");
        keys(UP,OK);
    }
    private void personal(){
        await("MINE");
        ui(()->{
            check(field(book("mine"),"card")==null,"fresh local card");frame("personal-empty");
            keys(OK);page("card","FORM");
            keys(OK,KEYCODE_2,YES,DOWN,OK);
            keys(KEYCODE_STAR,KEYCODE_1,KEYCODE_POUND,YES);page("card","FIELD");
            check(((String)field(field(phone,"card"),"notice")).contains("service codes"),"invalid number retained for editing");
            keys(YES,BACK,OK);
            for(char c:"5550100".toCharArray())keys(KEYCODE_0+c-'0');
            keys(YES,OK);page("card","FORM");frame("personal-edit");keys(MORE);
        });
        await("INFO");
        ui(()->{
            frame("personal-saved");check(fake.saves==0,"private save bypassed Contacts");
            keys(OK,BACK,OK);
        });
        await("MINE");
        ui(()->{
            frame("personal");keys(DOWN,OK);page("card","FORM");
            check(Arrays.asList("A","5550100","").equals(field(field(phone,"card"),"values")),"reopened card");
            keys(OK,KEYCODE_3,YES,BACK);page("card","CONFIRM");keys(MORE);page("MINE");
            fixture.contacts=false;
            keys(UP,OK);page("exchange","SEND");keys(DOWN);frame("personal-send");
            keys(OK);page("exchange","FIELDS");frame("personal-fields");
            keys(KEYCODE_DPAD_RIGHT);page("exchange","REVIEW");
            String summary=(String)field(field(phone,"exchange"),"body");
            check(summary.contains(" A\n")&&summary.contains("5550100"),"discarded changes excluded");
            fixture.contacts=true;
            keys(BACK,BACK,BACK);page("exchange","CLOSED");
            page("MINE");
            keys(DOWN,DOWN,OK,YES);page("DELETE");
            frame("personal-delete");keys(OK);page("DELETE");keys(YES);page("DELETING");
        });
        await("MINE");
        ui(()->{keys(BACK,OK);});
        await("MINE");
        ui(()->{
            check(field(book("mine"),"card")==null&&fake.saves==0,"local deletion persisted");
            keys(BACK,DOWN,DOWN,OK);
        });
    }
    private void browse(){
        await("SIM");
        ui(()->{
            frame("sim");keys(DOWN);frame("sim-second");keys(OK);page("DETAIL");
            check(body().contains("Leo\n5550142"),"second SIM entry");frame("sim-detail");
            keys(MORE,MORE);page("card","FORM");
            check(fake.saves==0,"queued softkey cannot save an unseen SIM draft");
            keys(BACK,YES);page("card","CONFIRM");
            check(fake.saves==0,"unseen confirmation cannot create a contact");
            keys(MORE);page("DETAIL");check(body().contains("Leo"),"cancel restored SIM details");
            keys(BACK,BACK,DOWN,OK);page("SPECIAL");frame("special");
            keys(DOWN,DOWN,OK);
        });
        await("SIM");
        ui(()->{
            check(((String[])book("names"))[0].startsWith("Help"),"synthetic service list");
            frame("service");keys(BACK,DOWN,OK);
        });
        await("INFO");
        ui(()->{
            check(body().startsWith("5550190\n5550191\n"),"synthetic emergency list");
            frame("emergency");keys(OK);page("SPECIAL");
            keys(BACK,DOWN);page("ROOT");check((int)book("root")==5,"Advanced focused");
            frame("options-advanced");keys(OK);page("ADVANCED");frame("advanced");
        });
    }
    private void advanced(){
        ui(()->{
            SharedPreferences prefs=fixture.getSharedPreferences("phone_defaults",Context.MODE_PRIVATE);
            keys(OK);page("DEFAULT");frame("default");
            keys(DOWN,OK);page("DEFAULT");frame("default-sim");keys(OK);page("ADVANCED");
            check(prefs.getBoolean("book_sim",false),"SIM default selected");
            keys(OK);check((int)book("choice")==1,"default remembered");
            keys(UP);frame("default-phone");keys(OK);
            check(!prefs.getBoolean("book_sim",true),"phone default restored");
            keys(DOWN,OK);
        });
        await("INFO");
        ui(()->{
            String[] lines=body().split("\n");
            check(lines.length==5&&lines[1].endsWith(" 3")&&lines[2].endsWith(" 3")
                    &&lines[4].endsWith(" 2"),"three contacts, three phone and two SIM numbers");
            frame("memory");keys(OK,DOWN,OK);
        });
        await("SIM");
        ui(()->{
            frame("copy");keys(OK);page("DETAIL");frame("copy-detail");
            keys(YES);page("card","FORM");frame("copy-edit");
            keys(BACK);page("card","CONFIRM");frame("copy-confirm");
            check(fake.saves==0,"no write before confirmation");
            keys(YES);page("card","SAVING");check(fake.saves==1&&fake.copiedSim(),"detached SIM copy");
            fake.finish(true);page("INFO");frame("copy-saved");
            keys(OK,BACK,DOWN,OK);page("SORT");frame("sort");
            keys(DOWN);frame("sort-last");keys(OK);page("ADVANCED");
            check(fixture.getSharedPreferences("phone_defaults",Context.MODE_PRIVATE)
                    .getBoolean("book_last_name",false),"last name sort selected");
            keys(OK);check((int)book("choice")==1,"sort remembered");
            keys(BACK,BACK,BACK);
            check(fake.saves==1&&fake.edits==0,"only one fake save");
        });
    }
    private void run(){
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);personal();browse();advanced();waitForIdleSync();
        }finally{
            ui(()->{
                try{stage.home();if(phone!=null)phone.destroy();}
                finally{try{if(fixture!=null)fixture.clean();}finally{stage.finish();}}
            });
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();result.putString("stream","PASS "+checks+" phonebook options checks\n");}
        catch(Throwable e){code=1;result.putString("stream","FAIL "+android.util.Log.getStackTraceString(e));}
        finish(code,result);
    }
}
