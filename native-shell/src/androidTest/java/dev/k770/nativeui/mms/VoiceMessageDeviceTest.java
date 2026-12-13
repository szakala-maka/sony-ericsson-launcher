package dev.k770.nativeui.mms;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import static dev.k770.nativeui.SonyApp.*;

/** A synthetic microphone and contacts source. No provider, permissions, playback or sends. */
public final class VoiceMessageDeviceTest extends Instrumentation implements VoiceCapture,VoicePanel.Access {
    private final StringBuilder log=new StringBuilder();
    private PictureMessageDeviceTest.Fixture fixture;
    private MmsStore store;
    private SonyUi ui;
    private SonyMmsApp app;
    private Listener callback;
    private byte[] sound;
    private boolean grant,busy,closed;
    private int checks,starts,stops,cancels,requests,exits;
    private File exports;

    public boolean busy(){return busy;}
    public boolean allowed(){return grant;}
    public void request(){requests++;}
    public void start(int size,Listener listener){
        check(grant&&!closed&&!busy&&size>sound.length&&size<=96006,"recorder preconditions");
        starts++;callback=listener;
    }
    public void stop(){stops++;}
    public void cancel(){cancels++;}
    public void close(){closed=true;}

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
    private void settle()throws Exception{
        for(int i=0;i<5;i++){
            worker().submit(()->{}).get(10,TimeUnit.SECONDS);
            waitForIdleSync();
            boolean[] done={false};
            main(()->done[0]=!"BUSY".equals(app.save().getString("page")));
            if(done[0])return;
        }
        throw new AssertionError("MMS worker stuck");
    }
    private void waitContacts(){
        long end=SystemClock.uptimeMillis()+5000;
        while(SystemClock.uptimeMillis()<end){
            boolean[] done={false};
            main(()->done[0]="CONTACTS".equals(get(get(app,"contacts"),"page").toString()));
            if(done[0])return;
            SystemClock.sleep(20);
        }
        throw new AssertionError("Contact worker stuck");
    }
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
        app=new SonyMmsApp(ui,true,this,this,rows->{
            rows.add(1,11,"Ada","+1 202 555 0100");rows.add(1,12,"Ada","2025550101");
            rows.add(2,21,"Bob","2025550102");rows.add(3,31,"Cleo","2025550103");
        });
    }
    private void frame(String name)throws Exception{
        Bitmap image=Bitmap.createBitmap(240,320,Bitmap.Config.RGB_565);
        image.setDensity(Bitmap.DENSITY_NONE);
        try{
            Canvas c=new Canvas(image);
            ui.background(c);ui.chrome.drawStatus(c,false,1748868000000L);
            c.clipRect(0,28,240,320);app.draw(c);
            if(name!=null)try(FileOutputStream file=new FileOutputStream(new File(exports,"voice32-"+name+".png"))){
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
    private void state(String name)throws Exception{
        page("VOICE");
        String actual=get(get(app,"voice"),"state").toString();
        check(name.equals(actual),name+" got "+actual);
    }
    private void open(String number){
        Bundle b=new Bundle();b.putBoolean("voice",true);b.putString("recipient",number);
        check(app.open("MmsCompose",b),"voice launch");
    }
    private void take()throws Exception{
        keys(SELECT);callback.started();state("RECORDING");
        keys(LSK);state("STOPPING");callback.ready(sound);state("REVIEW");
    }
    private void standalone()throws Exception{
        main(()->{
            open("");state("READY");frame("allow");
            keys(LSK);app.key(LSK,0,1);check(requests==1&&starts==0,"explicit permission request");
            app.pause();grant=true;app.resume();check(starts==0,"grant never records");
            busy=true;keys(SELECT);check(starts==0,"call mode");frame("busy");
            busy=false;keys(LSK);state("STARTING");frame("starting");
            app.interruptVoice();callback.started();callback.ready(sound);state("READY");
            check(cancels==1,"overlay while starting");
            keys(SELECT);callback.started();app.pause();app.resume();callback.ready(sound);
            state("READY");check(cancels==2,"pause invalidates the first session");
            keys(SELECT);callback.started();keys(BACK);state("READY");check(cancels==3,"back cancels");
            keys(SELECT);callback.started();keys(SELECT);callback.ready(new byte[]{1,2});
            state("READY");frame("failed");keys(BACK);
        });
        waitForIdleSync();
        check(exits==1&&store.list().isEmpty(),"cancel produces no empty draft");
        main(()->{
            open("");frame("ready");keys(SELECT);callback.started();state("RECORDING");
            Object panel=get(app,"voice");
            for(int i=0;i<6;i++){
                field(panel,"start").setLong(panel,SystemClock.elapsedRealtime()-i*150-20);
                callback.level(4000+i*5000);frame("reel"+i);
            }
            field(panel,"start").setLong(panel,SystemClock.elapsedRealtime()-55000);frame("limit");
            int count=stops;app.key(SELECT,0,1);state("RECORDING");
            keys(SELECT,SELECT);check(stops==count+1,"single stop");
            callback.ready(sound);state("REVIEW");frame("review");
            check(!page("VOICE").containsKey("id"),"no clip in saved state");
            keys(SELECT);state("PLAYING");field(panel,"start").setLong(panel,SystemClock.elapsedRealtime()-1100);frame("playing");app.pause();app.resume();state("REVIEW");
            keys(RSK);callback.started();keys(RSK);state("REVIEW");
            keys(RSK);callback.failed("Recording failed");state("REVIEW");
            check(Arrays.equals(sound,(byte[])get(panel,"take")),"old take survives failed retake");
            keys(DOWN);frame("more");keys(BACK,BACK);state("DISCARD");frame("discard");
            keys(SELECT);state("REVIEW");app.key(LSK,0,1);state("REVIEW");keys(LSK);
        });
        settle();
        MmsMessage draft=store.list().get(0);
        check(draft.voice&&draft.recipient.isEmpty()&&draft.slides.size()==1,"private voice draft");
        check(Arrays.equals(draft.slides.get(0).audio,sound)&&draft.slides.get(0).durationMs()==VoiceClip.duration(sound),"exact clip");
        main(()->{page("ADDRESS");frame("send-to");keys(SELECT);page("CONTACTS");});
        waitContacts();
        main(()->{
            frame("contacts");keys('2','3','2');frame("filter");keys(SELECT);frame("numbers");
            keys(DOWN);frame("selected");keys(SELECT);page("NUMBER");frame("number");
            keys(LSK);
        });
        settle();
        MmsMessage addressed=store.load(draft.id);
        check(addressed.recipient.equals("2025550101")&&!addressed.pending&&addressed.status.equals("Draft"),"chosen recipient, no send");
        MmsMessage decoded=new MmsMessage();
        MmsPdu.presentation(MmsPdu.decode(MmsPdu.send(addressed,"voice-fixture")),decoded);
        check(Arrays.equals(sound,MmsPicture.sound(decoded.slides.get(0))),"audio survived MMS payload");
        main(()->{
            page("REVIEW");app.key(LSK,0,1);page("REVIEW");frame("confirm");
            keys(BACK);page("COMPOSE");frame("composer");keys(LSK,RSK);
            page("CONTACTS");app.pause();app.resume();
        });
        waitContacts();
        main(()->{frame(null);keys('0','1','0','2');frame(null);keys(SELECT);page("NUMBER");keys(LSK);});
        settle();
        check("2025550102".equals(store.load(draft.id).recipient),"single number and resumed search");
        main(()->{
            open("+12025550103");keys(SELECT);callback.started();
            Bundle saved=page("VOICE");app.pause();app.restore(saved);app.resume();callback.ready(sound);
            state("READY");take();keys(LSK);
        });
        settle();
        main(()->{
            page("NUMBER");frame("prefilled");keys(LSK);
        });
        settle();
        check("+12025550103".equals(store.list().get(0).recipient),"standby number preserved");
        main(()->{open("");take();keys(DOWN,DOWN,DOWN,SELECT);});
        settle();main(()->page("INBOX"));
        check(store.folder(true).size()==3,"explicit save to drafts");
    }
    private void slide()throws Exception{
        MmsMessage base=new MmsMessage();
        MmsMessage.Slide first=new MmsMessage.Slide();first.text="First";base.slides.add(first);
        MmsMessage.Slide second=new MmsMessage.Slide();second.text="Second";base.slides.add(second);
        store.saveDraft(base,true);
        main(()->{Bundle b=new Bundle();b.putString("draft",base.id);app.open("MmsCompose",b);});
        settle();
        main(()->{
            keys(RIGHT,DOWN,RIGHT,RIGHT,SELECT);page("SOUND");frame("sound");
            keys(LSK);state("READY");frame("insert");take();frame("use");keys(LSK);
        });
        settle();
        MmsMessage updated=store.load(base.id);
        check(updated.slides.get(0).audio.length==0&&Arrays.equals(updated.slides.get(1).audio,sound)
                &&"Second".equals(updated.slides.get(1).text),"only chosen slide changed");
        main(()->{
            page("COMPOSE");keys(SELECT);page("SOUND");frame("replace");
            keys(DOWN,DOWN,SELECT);check(page("PREVIEW").getInt("slide")==1,"play current slide");
            keys(BACK,UP,UP,SELECT);state("READY");take();keys(BACK,LSK);page("SOUND");
            keys(DOWN,DOWN,DOWN,SELECT);
        });
        settle();
        check(store.load(base.id).slides.get(1).audio.length==0,"remove only selected sound");
        check(fixture.launches==0,"no external action");
    }
    private void changedDraft()throws Exception{
        MmsMessage draft=new MmsMessage();
        MmsMessage.Slide slide=new MmsMessage.Slide();slide.text="Before";draft.slides.add(slide);
        store.saveDraft(draft,true);
        main(()->{
            Bundle b=new Bundle();b.putString("draft",draft.id);app.open("MmsCompose",b);
        });
        settle();
        main(()->{keys(DOWN,RIGHT,RIGHT,SELECT,SELECT);take();});
        slide.text="Revised";store.saveDraft(draft,false);
        main(()->keys(LSK));settle();
        main(()->{
            page("VOICE_COPY");frame("conflict");app.key(LSK,0,1);page("VOICE_COPY");keys(LSK);
        });
        settle();
        MmsMessage original=store.load(draft.id);
        check(original.slides.get(0).audio.length==0&&original.slides.get(0).text.equals("Revised"),"external edit intact");
        String[] id={null};
        main(()->id[0]=page("COMPOSE").getString("id"));
        MmsMessage copy=store.load(id[0]);
        check(!id[0].equals(draft.id)&&"Before".equals(copy.slides.get(0).text)
                &&Arrays.equals(copy.slides.get(0).audio,sound),"explicit independent copy");
    }
    private void template()throws Exception{
        PictureTemplates library=new PictureTemplates(fixture);
        PictureTemplates.Item template=library.list().get(0);
        int drafts=store.list().size();
        MmsMessage stock=library.open(template.key,template.revision);
        main(()->{
            Bundle b=new Bundle();
            b.putString("pictureTemplate",template.key);b.putLong("revision",template.revision);
            b.putBoolean("templateEdit",true);b.putString("title",template.title);
            app.open("MmsCompose",b);
        });
        settle();
        main(()->{
            keys(DOWN,RIGHT,RIGHT,SELECT,SELECT);take();keys(LSK);page("COMPOSE");
            MmsMessage edited=(MmsMessage)get(app,"message");
            check(Arrays.equals(edited.slides.get(0).audio,sound)
                    &&Arrays.equals(edited.slides.get(0).media,stock.slides.get(0).media),"replace sound, keep image");
            frame("template");
        });
        check(store.list().size()==drafts&&Arrays.equals(library.open(template.key,template.revision).slides.get(0).audio,
                stock.slides.get(0).audio),"stock template unchanged, no draft");
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){
        int code=0;Bundle result=new Bundle();
        try{
            try{
                sound=VoiceCodecChecks.run(log);
                check(VoiceClip.duration(sound)>=2000,"encoded duration");
                main(this::setup);standalone();slide();changedDraft();template();
            }finally{
                if(app!=null){
                    ExecutorService queue=worker();
                    main(app::destroy);check(queue.awaitTermination(10,TimeUnit.SECONDS)&&closed,"worker cleanup");
                }
                if(fixture!=null)fixture.clear();
            }
            log.append("PASS ").append(checks).append(" voice message checks\n");
        }catch(Throwable failure){
            code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(failure));
        }
        result.putString("stream",log.toString());finish(code,result);
    }
}
