package dev.k770.nativeui.imaging;

import android.Manifest;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import dev.k770.nativeui.*;
import java.io.File;
import java.io.FileOutputStream;

import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.imaging.CameraOption.*;

/** No camera, microphone, shared storage, external intents or Android permissions. */
public final class CameraDeviceTest extends Instrumentation implements CameraPanel.Host {
    private int checks,opens,closes,shots,starts,stops,requests,focuses;
    private boolean camera,mic;
    private CameraOption action;
    private Uri reviewed;
    private CameraConfig current;
    private CameraPanel panel;
    private SonyUi sony;
    private NativeLauncherActivity stage;
    private SharedPreferences prefs;
    private final StringBuilder log=new StringBuilder();
    private final Uri photo=Uri.parse("content://fixture/photo"),movie=Uri.parse("content://fixture/movie");
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;}
    public boolean allowed(String permission){
        if(permission.equals(Manifest.permission.CAMERA))return camera;
        if(permission.equals(Manifest.permission.RECORD_AUDIO))return mic;
        return false;
    }
    public void request(String permission){requests++;}
    public void open(CameraConfig config){current=config;opens++;}
    public void close(){closes++;}
    public void update(CameraConfig config){current=config;}
    public void focus(){focuses++;}
    public void capture(){shots++;}
    public void startVideo(){starts++;}
    public void stopVideo(){stops++;}
    public void review(Uri uri,boolean video){reviewed=uri;}
    public boolean action(CameraOption option,Uri uri,boolean video){action=option;return true;}
    public void invalidate(){}
    public void exit(){panel.pause();}
    private void keys(int... keys){
        for(int key:keys)panel.key(key<0?key:0,key>=0?key:0,0);
    }
    private void ready(){
        CameraConfig.Caps caps=new CameraConfig.Caps();
        caps.front=caps.back=caps.flash=caps.focus=caps.video=true;
        caps.width=current.video?1280:current.size==0?640:current.size==1?1024:2048;
        caps.height=current.video?720:caps.width*3/4;
        if(current.video&&current.videoSize!=0){
            caps.width=current.videoSize>>>16;caps.height=current.videoSize&65535;
        }
        caps.maxZoom=2;caps.minExposure=-2;caps.maxExposure=2;
        caps.videoSizes=new int[]{(176<<16)|144,(640<<16)|480,(1280<<16)|720};
        caps.effects=new int[]{0,1,2,4};caps.whiteBalances=new int[]{1,5,6};
        panel.ready(caps);
        check(panel.live(),"finder ready");
    }
    private static Bitmap landscape(){
        Bitmap b=Bitmap.createBitmap(240,262,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0,0,0,165,0xff20709c,0xffffdab0,Shader.TileMode.CLAMP));
        c.drawPaint(p);p.setShader(null);p.setColor(0xffffefc4);c.drawCircle(175,97,22,p);
        p.setColor(0xff50648b);Path hills=new Path();hills.moveTo(0,90);hills.lineTo(83,141);
        hills.lineTo(151,115);hills.lineTo(196,140);hills.lineTo(240,105);hills.lineTo(240,168);
        hills.lineTo(0,168);hills.close();c.drawPath(hills,p);
        p.setColor(0xff24435b);c.drawCircle(4,233,108,p);c.drawCircle(212,264,128,p);
        p.setShader(new LinearGradient(0,159,0,262,0xff6ba5ae,0xff16354d,Shader.TileMode.CLAMP));
        c.drawRect(0,159,240,262,p);p.setShader(null);p.setColor(0xffffe8be);
        for(int i=0;i<16;i++)c.drawRect(166+i%3*3,162+3*i,185-i%4*3,163+3*i,p);
        return b;
    }
    private void frame(String name)throws Exception{
        Bitmap b=Bitmap.createBitmap(240,320,Bitmap.Config.RGB_565);
        Canvas c=new Canvas(b);sony.background(c);
        if(panel.live())c.drawBitmap(landscape(),0,28,null);
        panel.draw(c);sony.chrome.drawStatus(c,false,System.currentTimeMillis());
        check(c.getSaveCount()==1,"balanced canvas "+name);
        if(name.equals("finder"))check(Color.blue(b.getPixel(90,40))<65&&Color.blue(b.getPixel(112,114))>100,"overlay");
        File dir=new File(stage.getFilesDir(),"display-checks");
        check(dir.isDirectory()||dir.mkdirs(),"export folder");
        try(FileOutputStream stream=new FileOutputStream(new File(dir,"camera31-"+name+".png"))){
            check(b.compress(Bitmap.CompressFormat.PNG,100,stream),"encode "+name);
        }
        b.recycle();
    }
    private void runPanel()throws Exception{
        sony=new SonyUi(stage,stage.originalView.artwork,stage.originalView.chrome,()->{},()->{},(id,args)->{});
        panel=new CameraPanel(sony,this,prefs,false);panel.resume();
        check(opens==0,"permission required");frame("access");keys(SELECT);
        panel.key(SELECT,0,1);check(requests==1,"one explicit prompt");
        camera=true;panel.permissionResult();check(opens==1&&shots==0,"no grant replay");
        ready();frame("finder");
        keys(RSK);frame("settings");keys(DOWN,DOWN,SELECT);frame("size");
        keys(UP,SELECT);check(current.size==1&&opens==2,"resolution");ready();
        keys('4','9','9','9','9','9',RIGHT,RIGHT,RIGHT,'#','*');
        check(focuses==1&&current.zoom==2&&current.exposure==2&&current.grid&&current.flash==1,"controls");
        frame("grid");keys('3');frame("effects");keys(DOWN,SELECT);
        check(current.effect==1,"filtered effects");
        keys('2');frame("timer");keys(DOWN,SELECT,SELECT);frame("countdown");
        check(shots==0&&panel.ticking(),"armed");keys(BACK);panel.tick(Long.MAX_VALUE);
        check(shots==0&&!panel.ticking(),"cancel timer");
        keys(SELECT);panel.pause();panel.tick(Long.MAX_VALUE);
        check(shots==0&&closes>0,"pause timer");panel.resume();ready();
        keys(LSK);panel.tick(Long.MAX_VALUE);panel.tick(Long.MAX_VALUE);keys(SELECT);
        check(shots==1,"one shot");panel.saved(photo);
        check(photo.equals(reviewed)&&!panel.live()&&action==null,"explicit review");
        panel.preview(photo,landscape());frame("review");keys(RSK);frame("more");keys(DOWN,SELECT);
        check(action==SEND,"send action");keys(SELECT);check(action==EDIT,"edit action");
        keys(BACK);ready();keys('5');check(current.front,"lens");ready();
        keys(UP);check(current.video&&!current.audio,"silent video");ready();frame("video");
        keys('1');frame("clips");keys(DOWN,DOWN,SELECT);
        check(current.videoSize==((640<<16)|480),"choose supported video size");ready();
        keys(RSK,DOWN,DOWN);frame("mic");keys(SELECT);
        check(requests==2&&!current.audio,"audio prompt");mic=true;panel.permissionResult();
        check(!current.audio&&starts==0,"audio not replayed");
        keys(RSK,DOWN,DOWN,SELECT);check(current.audio,"explicit mic");panel.pause();panel.resume();ready();
        check(!current.audio,"pause revokes mic");panel.key(SELECT,0,2);check(starts==0,"ignore repeats");
        keys(SELECT,SELECT);check(starts==1,"one start");panel.recording();frame("recording");
        keys(RSK,UP);check(stops==0&&current.video,"recording locked");keys(BACK,SELECT);
        check(stops==1,"one stop");panel.stopped();panel.saved(movie);
        check(movie.equals(reviewed)&&action==EDIT,"no autoplay");keys(LSK);check(action==PLAY,"play action");
        keys(BACK);ready();keys(SELECT);panel.recording();panel.pause();panel.stopped();panel.saved(movie);
        check(panel.result()==null,"late movie ignored");panel.resume();ready();
        panel.failed("Camera unavailable");frame("error");keys(SELECT);ready();check(!current.video,"recover still");
        keys('0');frame("help");keys(BACK,RSK,UP,SELECT);frame("reset");keys(SELECT);
        check(current.grid,"default no");keys(RSK,UP,SELECT,UP,SELECT);ready();
        check(!current.grid&&current.size==2,"confirmed reset");panel.pause();
        panel=new CameraPanel(sony,this,prefs,true);panel.resume();ready();
        keys(UP);check(!current.video&&current.size==0,"MMS still VGA");
        action=null;keys(SELECT);panel.saved(photo);panel.preview(photo,landscape());frame("mms");
        check(action==null,"await Use");keys(BACK);check(action==null,"cancel attachment");
        panel=new CameraPanel(sony,this,prefs,true);panel.restore(photo,false);panel.resume();keys(SELECT);
        check(action==USE&&photo.equals(panel.result()),"explicit Use after restore");panel.pause();
        check(CameraConfig.load(prefs).size==2,"MMS settings isolated");
    }
    private void run()throws Exception{
        Context base=getTargetContext();prefs=base.getSharedPreferences("camera_test_31",Context.MODE_PRIVATE);
        try{
            check(prefs.edit().clear().commit(),"isolated preferences");
            stage=(NativeLauncherActivity)startActivitySync(new Intent(base,NativeLauncherActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            long end=SystemClock.uptimeMillis()+30000;
            while(stage.originalView==null&&SystemClock.uptimeMillis()<end)SystemClock.sleep(80);
            check(stage.originalView!=null,"launcher ready");
            Throwable[] error={null};
            runOnMainSync(()->{try{runPanel();}catch(Throwable e){error[0]=e;}});
            if(error[0]!=null)throw new AssertionError(error[0]);
            log.append(MovieEncoderChecks.run(base)).append('\n');
        }finally{
            runOnMainSync(()->{if(stage!=null)stage.finish();});
            check(prefs.edit().clear().commit(),"preferences cleaned");
        }
    }
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();int code=0;
        try{run();log.append("PASS ").append(checks).append(" camera checks\n");}
        catch(Throwable e){code=1;log.append("FAIL ").append(android.util.Log.getStackTraceString(e));}
        result.putString("stream",log.toString());finish(code,result);
    }
}
