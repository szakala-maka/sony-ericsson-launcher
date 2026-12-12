package dev.k770.nativeui.jme;

import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.File;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import dev.k770.nativeui.jme.midp.midlet.MIDlet;

/** One suite per instrumentation process. Never use a user's saved RMS data. */
public final class JmeStartupDeviceTest extends Instrumentation implements JmeRuntime.Host {
    private final AtomicInteger frames=new AtomicInteger();
    private final AtomicReference<Throwable> error=new AtomicReference<>();
    private String app;
    public void frame(Bitmap image){
        if(image.getWidth()!=240||image.getHeight()!=320)failure(new AssertionError("Unexpected frame size"));
        else frames.incrementAndGet();
    }
    public void ended(){failure(new AssertionError("Unexpected suite exit"));}
    public void failure(Throwable t){error.compareAndSet(null,t);}
    @Override public void onCreate(Bundle args){super.onCreate(args);app=args.getString("suite");start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        int code=0;
        JmeRuntime runtime=null;
        try{
            if(app==null||!app.matches("solitaire|fotoquest|photomate|facewarp"))throw new IllegalArgumentException("suite");
            File dir=Files.createTempDirectory(getTargetContext().getCodeCacheDir().toPath(),"startup-").toFile();
            runtime=new JmeRuntime(app,dir,this);
            MIDlet midlet=JmeActivity.load(getTargetContext(),runtime,dir);
            new Thread(()->{
                try{midlet.startOriginal();}catch(Throwable t){failure(t);}
            },"MIDP startup").start();
            long until=SystemClock.elapsedRealtime()+30000;
            while(frames.get()==0&&error.get()==null&&SystemClock.elapsedRealtime()<until)SystemClock.sleep(100);
            if(error.get()!=null)throw error.get();
            if(frames.get()==0)throw new AssertionError("No frame within 30 seconds");
            SystemClock.sleep(800);
            for(int key:new int[]{-2,-5}){
                runtime.key(key,0);SystemClock.sleep(80);runtime.key(key,1);
            }
            SystemClock.sleep(800);
            if(error.get()!=null)throw error.get();
            result.putString("stream","PASS "+app+" frames="+frames.get()+" display="+runtime.display.getClass().getName()+"\n");
            code=-1;
        }catch(Throwable t){result.putString("stream","FAIL "+app+" "+android.util.Log.getStackTraceString(t));}
        finally{if(runtime!=null)runtime.close();finish(code,result);}
    }
}
