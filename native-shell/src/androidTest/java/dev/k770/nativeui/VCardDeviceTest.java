package dev.k770.nativeui;

import android.app.Instrumentation;
import android.content.Intent;
import android.content.ContentResolver;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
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
public final class VCardDeviceTest extends Instrumentation {
    private static final int UP=KEYCODE_DPAD_UP,DOWN=KEYCODE_DPAD_DOWN,LEFT=KEYCODE_DPAD_LEFT,
            RIGHT=KEYCODE_DPAD_RIGHT,OK=KEYCODE_DPAD_CENTER,YES=KEYCODE_SOFT_LEFT,
            MORE=KEYCODE_SOFT_RIGHT,BACK=KEYCODE_BACK;
    private NativeLauncherActivity stage;
    private NativeLauncherView view;
    private final BookFixture fake=new BookFixture();
    private Fixture fixture;
    private SonyUi shell;
    private dev.k770.nativeui.files.SonyFilesApp files;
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
        try(FileOutputStream out=new FileOutputStream(new File(dir,"card40-"+name+".png"))){
            check(view.renderError()==null,name+" "+view.renderError());
            check(b.compress(Bitmap.CompressFormat.PNG,100,out),"encode "+name);
        }catch(Exception e){throw new AssertionError(e);}
        finally{b.recycle();}
    }
    private static final class Fixture extends android.app.Activity {
        final String prefix="book-"+java.util.UUID.randomUUID()+"-";
        final java.util.Set<String> names=new java.util.HashSet<>();
        boolean allowed=true;
        Intent launched;
        int code;
        @Override public void startActivity(Intent intent){launched=intent;}
        @Override public void startActivityForResult(Intent intent,int request){launched=intent;code=request;}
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
        shell=ui;phone=fake.create(ui);
        try{
            Field f=NativeLauncherActivity.class.getDeclaredField("activeApp");
            f.setAccessible(true);f.set(stage,phone);
        }catch(Exception e){throw new AssertionError(e);}
        contacts();phone.resume();
    }
    private void step(String expected){
        String page=String.valueOf(field(field(phone,"exchange"),"page"));
        check(expected.equals(page),expected+" actual "+page);
    }
    private void waitStep(String expected){
        long end=SystemClock.uptimeMillis()+12000;
        boolean[] ready={false};
        do{
            ui(()->ready[0]=expected.equals(String.valueOf(field(field(phone,"exchange"),"page"))));
            if(ready[0])return;
            SystemClock.sleep(60);
        }while(SystemClock.uptimeMillis()<end);
        ui(()->step(expected));
    }
    private void send(){
        contacts();keys(DOWN,MORE,DOWN,DOWN,DOWN,DOWN);frame("more");keys(OK);
        step("SEND");frame("methods");
    }
    private Uri shared;
    private void share(){
        send();keys(DOWN);frame("share");keys(OK);step("FIELDS");frame("initial");
        keys(DOWN,DOWN,DOWN);frame("email");keys(OK);frame("marked");
        keys(RIGHT);step("REVIEW");
        keys(YES);check(fixture.launched==null,"no action before review draw");
        frame("extra");keys(BACK);step("FIELDS");frame("change");keys(OK);frame("removed");
        keys(MORE);frame("review");phone.key(SonyApp.SELECT,0,1);
        check(fixture.launched==null,"no repeat send");
        phone.interruptForeground();keys(YES);check(fixture.launched==null,"interrupt cancels confirmation");
        frame("ready");keys(YES);step("SEND");
        Intent chooser=fixture.launched;
        check(Intent.ACTION_CHOOSER.equals(chooser.getAction()),"intercepted chooser");
        Intent target=chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        check(Intent.ACTION_SEND.equals(target.getAction())&&"text/x-vcard".equals(target.getType()),"VCF share MIME");
        check(target.getFlags()==Intent.FLAG_GRANT_READ_URI_PERMISSION,"read only");
        shared=target.getParcelableExtra(Intent.EXTRA_STREAM);
        check(shared.getAuthority().equals(stage.getPackageName()+".vcards")&&
                shared.equals(target.getClipData().getItemAt(0).getUri()),"exact content grant");
        fixture.launched=null;
        keys(BACK);check(fake.saves==0,"no save during share");
    }
    private String read(Uri uri)throws Exception{
        try(InputStream in=stage.getContentResolver().openInputStream(uri)){
            java.io.ByteArrayOutputStream data=new java.io.ByteArrayOutputStream();
            byte[] buf=new byte[512];
            for(int n;(n=in.read(buf))!=-1;)data.write(buf,0,n);
            return new String(data.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private void verify(String card){
        check(card.contains("FN:Amy\r\n")&&card.contains("TEL;TYPE=CELL:5550100\r\n"),"name and selected number");
        for(String excluded:new String[]{"5550101","EMAIL","ADR","URL","ORG","BDAY","NOTE","Designer"})
            check(!card.contains(excluded),"omitted "+excluded);
    }
    private void save(Uri to){
        send();keys(DOWN,DOWN);frame("save");keys(OK);frame("savefields");keys(RIGHT);frame("savereview");
        keys(OK);step("CREATE");
        check(Intent.ACTION_CREATE_DOCUMENT.equals(fixture.launched.getAction()),"document export");
        int request=fixture.code;
        phone.activityResult(request+1,-1,new Intent().setData(to));step("CREATE");
        phone.activityResult(request,0,null);step("FIELDS");
        frame("cancel");keys(RIGHT);frame("saveagain");keys(OK);
        check(request!=fixture.code,"new request");
        phone.activityResult(request,-1,new Intent().setData(to));step("CREATE");
        phone.pause();
        phone.activityResult(fixture.code,-1,new Intent().setData(to));
        phone.activityResult(fixture.code,-1,new Intent().setData(to));
        phone.resume();
    }
    private void picker(Uri uri){
        frame("saved");keys(OK);
        contacts();keys(MORE,DOWN,DOWN,DOWN);frame("options");keys(OK);step("PICK");
        check(Intent.ACTION_OPEN_DOCUMENT.equals(fixture.launched.getAction()),"import document");
        phone.activityResult(fixture.code,-1,new Intent().setData(uri));
    }
    private void received(){
        step("CHOOSE");frame("choose");keys(DOWN);frame("second");keys(OK);frame("ben");keys(BACK);step("CHOOSE");
        keys(UP);frame("first");keys(OK);step("FIELDS");frame("incoming");
        keys(MORE);step("REVIEW");frame("editreview");keys(OK);state("FORM");frame("edit");
        Bundle saved=phone.save();
        check(saved.getInt("page")==1&&!saved.toString().contains("Amy"),"private snapshot excluded");
        check(fake.saves==0,"no import before Save");
        keys(BACK);state("CONFIRM");keys(MORE);step("FIELDS");frame("discarded");
        check(fake.saves==0,"discarded draft");
        keys(MORE);frame("again");keys(OK);frame("new");keys(MORE);
        check(fake.saves==1&&fake.imported(),"one detached new contact");
        fake.finish(true);step("NOTICE");frame("added");keys(OK);step("CHOOSE");frame("left");
        keys(BACK);step("CLOSED");
    }
    private void reopen(){
        Bundle args=new Bundle();args.putParcelable("uri",shared);
        check(phone.open("ImportVCard",args),"file manager handoff");
    }
    private void more(){
        step("FIELDS");frame("file");keys(BACK);
        send();keys(DOWN);frame("revoke");keys(OK);frame("before");keys(RIGHT);frame("beforedeny");
        fixture.launched=null;fixture.allowed=false;keys(YES);
        check(fixture.launched==null,"revocation prevents share");step("CLOSED");fixture.allowed=true;
        contacts();keys(DOWN,MORE,DOWN,DOWN,OK);frame("kind");keys(DOWN,OK);
    }
    private static final String AUTHORITY="dev.k770.launcher.test.documents";
    private Bundle control(String command){
        Bundle flags=new Bundle();flags.putBoolean("testTree",true);
        return getTargetContext().getContentResolver().call(Uri.parse("content://"+AUTHORITY+"/fixture-control"),"fixture.control",command,flags);
    }
    private void fileManager(Uri root,Uri tree,String value)throws Exception{
        ContentResolver resolver=stage.getContentResolver();
        Uri folder=DocumentsContract.createDocument(resolver,root,DocumentsContract.Document.MIME_TYPE_DIR,"Cards");
        Uri file=DocumentsContract.createDocument(resolver,folder,"text/x-vcard","Amy.VCF");
        try(OutputStream out=resolver.openOutputStream(file,"wt")){
            out.write(value.getBytes(StandardCharsets.UTF_8));
        }
        resolver.takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{
            ui(()->{
                route="";args=null;
                files=new dev.k770.nativeui.files.SonyFilesApp(shell);
                Bundle state=new Bundle();state.putString("tree",tree.toString());
                state.putStringArrayList("path",new java.util.ArrayList<>(java.util.Arrays.asList(root.toString(),folder.toString())));
                files.restore(state);check(files.open("FileManager",null),"files opened");
            });
            waitForFiles(false);
            ui(()->check(files.key(SonyApp.SELECT,0,0),"open via Centre"));
            waitForFiles(true);
            ui(()->{
                check("ImportVCard".equals(route)&&file.equals(args.getParcelable("uri")),"exact document handoff");
                files.pause();
                check(phone.open(route,args),"phone accepted document");route="";
            });
            waitStep("FIELDS");
            ui(()->{frame("document");keys(BACK);});
            waitForIdleSync();
            ui(()->{
                check("FileManager".equals(route),"Back to File manager");
                check(files.open(route,args),"same File manager session");
                check(files.save().getStringArrayList("path").get(1).equals(folder.toString()),"folder retained");
            });
        }finally{
            ui(()->{if(files!=null)files.destroy();});
            resolver.releasePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        for(android.content.UriPermission permission:resolver.getPersistedUriPermissions())
            check(!tree.equals(permission.getUri()),"fixture grant released");
        log.append("PASS File manager Centre on Amy.VCF opens review, Back to same folder, test tree released\n");
    }
    private void waitForFiles(boolean routeReady){
        long end=SystemClock.uptimeMillis()+10000;
        boolean[] ready={false};
        do{
            ui(()->{
                Object session=field(files,"session");
                ready[0]=routeReady?!route.isEmpty():((java.util.List<?>)field(session,"entries")).size()==1;
            });
            if(ready[0])return;
            SystemClock.sleep(60);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("File manager timeout, route="+route);
    }
    private void run()throws Exception{
        stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            ui(this::setup);ui(this::share);
            ContentResolver resolver=stage.getContentResolver();
            String card=read(shared);verify(card);
            check("text/x-vcard".equals(resolver.getType(shared)),"grant type");
            try{OutputStream stream=resolver.openOutputStream(shared);if(stream!=null)stream.close();throw new AssertionError("write unexpectedly opened");}
            catch(java.io.FileNotFoundException|SecurityException denied){checks++;}
            check(control("reset")!=null,"fixture isolated");
            Uri root=DocumentsContract.buildDocumentUriUsingTree(DocumentsContract.buildTreeDocumentUri(AUTHORITY,"root"),"root");
            Uri to=DocumentsContract.createDocument(resolver,root,"text/x-vcard","Card.vcf");
            ui(()->save(to));waitStep("NOTICE");
            verify(read(to));check(control("stats").getInt("writes")==1,"one explicit document write");
            try(OutputStream out=resolver.openOutputStream(to,"wt")){
                out.write((card+card.replace("Amy","Ben").replace("5550100","5550199")).getBytes(StandardCharsets.UTF_8));
            }
            ui(()->picker(to));waitStep("CHOOSE");ui(this::received);
            fileManager(root,DocumentsContract.buildTreeDocumentUri(AUTHORITY,"root"),card);
            ui(this::reopen);waitStep("FIELDS");ui(this::more);waitForIdleSync();
            ui(()->{
                check("MmsCompose".equals(route)&&"5550100".equals(args.getString("recipient")),"MMS draft route");
                contacts();keys(DOWN,MORE,DOWN,OK);frame("video");
                check(fake.saves==1&&exits==0,"no other saves or exits");
            });
            log.append("PASS private grant, temporary document write, multi-card review, detached editor, revocation and MMS handoff\n");
        }finally{
            control("cleanup");
            ui(()->{stage.home();if(phone!=null)phone.destroy();if(fixture!=null)fixture.clean();stage.finish();});
        }
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" business card checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
