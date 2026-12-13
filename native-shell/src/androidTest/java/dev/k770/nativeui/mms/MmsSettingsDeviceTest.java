package dev.k770.nativeui.mms;

import android.app.Instrumentation;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static dev.k770.nativeui.SonyApp.*;

/** Isolated preferences and synthetic WAP traffic. No SIM, Android transport or broadcast required. */
public final class MmsSettingsDeviceTest extends Instrumentation implements MmsOperations.Transport {
    private final StringBuilder log=new StringBuilder();
    private PictureMessageDeviceTest.Fixture fixture;
    private MmsStore store;
    private SharedPreferences prefs;
    private SonyUi ui;
    private SonyMmsApp app;
    private int checks,exits,downloads;
    private byte[] sent;
    private File exports;
    private static final String SERVER="https://mms.example.invalid";
    public void send(MmsMessage m,byte[] pdu){sent=pdu;}
    public void download(MmsMessage m,String location){
        check(location.startsWith(SERVER+"/")&&m.subscription==7&&m.pending,"scoped download");
        downloads++;
    }
    private void check(boolean value,String what){
        if(!value)throw new AssertionError(what);
        checks++;
    }
    private static Field field(Object owner,String name)throws Exception{
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static Object get(Object owner,String name)throws Exception{return field(owner,name).get(owner);}
    private interface Step {void run()throws Exception;}
    private void main(Step step){
        Throwable[] error={null};
        runOnMainSync(()->{try{step.run();}catch(Throwable e){error[0]=e;}});
        if(error[0]!=null)throw new AssertionError(error[0]);
    }
    private ExecutorService worker()throws Exception{return (ExecutorService)get(app,"worker");}
    private void setup()throws Exception{
        fixture=new PictureMessageDeviceTest.Fixture(getTargetContext());
        store=MmsBackend.store(fixture);
        exports=new File(getTargetContext().getFilesDir(),"display-checks");
        check(exports.isDirectory()||exports.mkdirs(),"LCD directory");
        NativeArtwork art=new NativeArtwork(fixture);
        NativeChrome chrome=new NativeChrome(fixture,art);
        field(chrome,"frozenStatus").setBoolean(chrome,true);
        field(chrome,"signalLevel").setInt(chrome,4);
        field(chrome,"batteryPercent").setInt(chrome,100);
        ui=new SonyUi(fixture,art,chrome,()->{},()->exits++,(id,b)->{throw new AssertionError(id);});
        app=new SonyMmsApp(ui,true);
        prefs=MmsPolicy.prefs(fixture);
    }
    private void frame(String name)throws Exception{
        Bitmap image=Bitmap.createBitmap(240,320,Bitmap.Config.RGB_565);
        image.setDensity(Bitmap.DENSITY_NONE);
        try{
            Canvas c=new Canvas(image);
            ui.background(c);ui.chrome.drawStatus(c,false,1748868000000L);
            c.clipRect(0,28,240,320);app.draw(c);
            if(name!=null)try(FileOutputStream file=new FileOutputStream(new File(exports,"settings33-"+name+".png"))){
                check(image.compress(Bitmap.CompressFormat.PNG,100,file),"encode "+name);
            }
        }finally{image.recycle();}
    }
    private void keys(int... codes){
        for(int code:codes)check(app.key(code<0?code:0,code>=0?code:0,0),"key "+code);
    }
    private Bundle page(String name){
        Bundle b=app.save();
        check(name.equals(b.getString("page")),name+" got "+b.getString("page"));
        return b;
    }
    private void open(String id){
        check(app.open("Msg_Sett_Unified_"+id,null),"open "+id);
    }
    private void menus()throws Exception{
        open("Filter");frame("both");
        keys(LSK);frame("anonymous");
        Bundle b=page("FILTER");app.restore(b);
        check(page("FILTER").getInt("acceptMask")==2,"staged marks survive recreation");
        keys(RSK);
        check(MmsPolicy.accepted(prefs)==2,"save explicitly");
        open("Filter");keys(DOWN,SELECT);frame("neither");keys(BACK);
        check(MmsPolicy.accepted(prefs)==2,"discard on back");
        open("ValidityPeriod");
        dev.k770.nativeui.MenuMotion motion=new dev.k770.nativeui.MenuMotion();
        java.lang.reflect.Method begin=motion.getClass().getDeclaredMethod("begin",long.class);
        begin.setAccessible(true);field(ui,"motion").set(ui,motion);
        begin.invoke(motion,0L);frame(null);
        begin.invoke(motion,500L);frame("maximum");
        begin.invoke(motion,1650L);frame("pan");
        field(ui,"motion").set(ui,null);
        keys(UP,UP);frame("day");keys(SELECT);
        check(MmsPolicy.seconds(prefs)==86400,"day");
        open("ValidityPeriod");frame("saved");keys(DOWN,BACK);
        check(MmsPolicy.seconds(prefs)==86400,"cancel validity");
        check(app.open("Msg_Sett_MMS",null),"MMS settings");
        keys(DOWN,SELECT);frame("manual");
        check(page("DOWNLOAD").getInt("row")==3,"manual by default");
        keys(UP,UP,UP,SELECT);frame("first");keys(LSK);page("DOWNLOAD");keys(BACK);
        check(page("SETTINGS").getInt("row")==1&&MmsPolicy.mode(prefs)==3,"no trusted server");
        keys(BACK);
        MmsMessage m=new MmsMessage();m.subscription=7;m.location=SERVER+"/private";m.incoming=true;
        m.status="Download available";MmsPolicy.remember(prefs,m);
        check(!prefs.contains("lastServer"),"unretrieved location is never trusted");
        m.status="Received";MmsPolicy.remember(prefs,m);
        check(SERVER.equals(prefs.getString("lastServer","")),"only origin");
        open("AutoDownload");keys(UP,UP,UP,SELECT,LSK);page("APPROVE");frame("charges");
        app.key(LSK,0,1);page("APPROVE");keys(SELECT);page("APPROVE");
        app.restore(app.save());page("DOWNLOAD");
        check(MmsPolicy.mode(prefs)==3,"no held, unseen, center or restored approval");
        keys(SELECT);frame(null);keys(RSK);page("DOWNLOAD");
        keys(SELECT);frame(null);keys(LSK);
        check(MmsPolicy.mode(prefs)==0&&prefs.getInt("approvedSim",-1)==7,"approved");
        open("AutoDownload");frame("always");keys(DOWN);frame("roaming");keys(BACK);
    }
    private byte[] notice(int id,boolean ad,boolean anonymous,String origin)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(new byte[]{-116,-126,-104,(byte)id,0,-115,-110,-118,(byte)(ad?129:128)});
        if(!anonymous)out.write(new byte[]{-119,3,-128,49,0});
        out.write(new byte[]{-114,2,4,0,-120,4,-127,2,14,16,-125});
        out.write((origin+"/msg/"+id).getBytes("US-ASCII"));out.write(0);
        return out.toByteArray();
    }
    private void transport()throws Exception{
        MmsMessage draft=new MmsMessage();draft.recipient="2025550100";
        MmsMessage.Slide slide=new MmsMessage.Slide();slide.text="Fixture";draft.slides.add(slide);
        store.saveDraft(draft,true);
        new MmsOperations(store,this).send(draft.id,MmsPolicy.seconds(prefs));
        MmsPdu.Decoded d=MmsPdu.decode(sent);
        check(d.relativeExpiry&&d.expirySeconds==86400,"selected validity on actual wire");
        int home=MmsNetwork.HOME,away=MmsNetwork.ROAMING;
        byte[] raw=notice(65,false,false,SERVER);
        check(!MmsBackend.index(store,prefs,notice(66,true,false,SERVER),7,home,this),"filtered ad");
        prefs.edit().putInt("accept",0).apply();
        check(!MmsBackend.index(store,prefs,notice(67,false,true,SERVER),7,home,this),"filtered anonymous");
        check(MmsPolicy.FILTERED.equals(store.list().get(0).error),"filtered still recoverable");
        check(MmsBackend.index(store,prefs,notice(68,false,false,SERVER+".other"),7,home,this),"wrong server manual");
        check(MmsBackend.index(store,prefs,raw,8,home,this),"other SIM manual");
        check(MmsBackend.index(store,prefs,notice(69,false,false,SERVER),7,-1,this),"unknown manual");
        check(downloads==0,"no implicit downloads");
        check(MmsBackend.index(store,prefs,raw,7,away,this)&&downloads==1,"approved roaming");
        check(!MmsBackend.index(store,prefs,raw,7,away,this)&&downloads==1,"duplicate silent");
        check(MmsBackend.index(store,prefs,notice(70,false,false,SERVER),7,home,this)&&downloads==1,"rate limit");
        prefs.edit().remove("lastAuto").apply();
        d=MmsPdu.decode(raw);
        long now=System.currentTimeMillis();
        for(int mode=0;mode<5;mode++){
            prefs.edit().putInt("download",mode).apply();
            check(MmsPolicy.automatic(prefs,d,7,home,now)==(mode<3),"home "+mode);
            check(MmsPolicy.automatic(prefs,d,7,away,now)==(mode==0),"roaming "+mode);
            check(MmsPolicy.alerts(mode,away)==(mode!=2&&mode!=4),"alerts "+mode);
        }
        prefs.edit().putInt("download",0).apply();
        d.expirySeconds=-1;check(!MmsPolicy.automatic(prefs,d,7,home,now),"expiry unknown");
        d.relativeExpiry=false;d.expirySeconds=now/1000;check(!MmsPolicy.automatic(prefs,d,7,home,now),"expired");
        d.expirySeconds+=10;d.size=307201;check(!MmsPolicy.automatic(prefs,d,7,home,now),"size");
        d.size=32;d.messageClass="";check(!MmsPolicy.automatic(prefs,d,7,home,now),"unknown class");
        main(()->{open("AutoDownload");keys(UP,SELECT);check(!prefs.contains("approvedServer")
                &&MmsPolicy.mode(prefs)==4,"Off revokes approval");});
        check(fixture.launches==0,"no handoff");
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        int code=0;Bundle result=new Bundle();
        try{
            try{
                main(this::setup);main(this::menus);
                waitForIdleSync();check(exits==7,"menu exits "+exits);
                transport();
            }finally{
                if(app!=null){
                    ExecutorService queue=worker();
                    main(app::destroy);check(queue.awaitTermination(10,TimeUnit.SECONDS),"worker cleanup");
                }
                if(fixture!=null)fixture.clear();
            }
            log.append("PASS ").append(checks).append(" MMS settings checks\n");
        }catch(Throwable failure){
            code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(failure));
        }
        result.putString("stream",log.toString());finish(code,result);
    }
}