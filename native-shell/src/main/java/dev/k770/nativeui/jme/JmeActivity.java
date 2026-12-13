package dev.k770.nativeui.jme;
import android.app.Activity;
import android.app.ActivityManager;
import android.graphics.*;
import android.os.*;
import android.util.SparseIntArray;
import android.view.*;
import android.widget.Toast;
import dalvik.system.DexClassLoader;
import dev.k770.nativeui.jme.midp.midlet.MIDlet;
import dev.k770.nativeui.keypad.HardwareKeys;
import java.io.*;
import java.util.Properties;
import java.util.jar.JarFile;
import java.util.concurrent.atomic.AtomicBoolean;

/** Manifest-private host for a single bundled suite, running in :jme. */
public final class JmeActivity extends Activity implements JmeRuntime.Host {
    private final HandlerThread events=new HandlerThread("MIDP events");
    private final AtomicBoolean ending=new AtomicBoolean();
    private Handler queue;
    private JmeRuntime runtime;
    private MIDlet midlet;
    private Lcd lcd;
    private static final int EXIT_KEY=-9; // Host control, never sent to MIDP.
    private final SparseIntArray pressed=new SparseIntArray();
    private boolean started;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        String app=getIntent().getStringExtra("suite");
        if(app==null||!app.matches("solitaire|fotoquest|photomate|facewarp")){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN|WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        lcd=new Lcd();setContentView(lcd);
        runtime=new JmeRuntime(app,new File(getFilesDir(),"jme/"+app),this);
        events.start();queue=new Handler(events.getLooper());
        queue.post(()->{
            try{midlet=load(this,runtime,getCodeCacheDir());}catch(Throwable e){failure(e);}
        });
    }
    static MIDlet load(android.content.Context context,JmeRuntime runtime,File cache)throws Exception{
        String app=runtime.app;
        String base="jme/"+app+"/";
        Properties metadata=new Properties();
        try(InputStream input=context.getAssets().open(base+"metadata.properties")){metadata.load(input);}
        if(!app.equals(metadata.getProperty("app")))throw new IOException("Suite mismatch");
        File jar=new File(cache,"jme-"+app+".jar");
        if(jar.exists()&&!jar.delete())throw new IOException("Cannot replace suite");
        // Open first and mark read-only before writing, as required by Android 14.
        try(InputStream in=context.getAssets().open(base+"suite.jar");FileOutputStream out=new FileOutputStream(jar)){
            if(!jar.setReadOnly())throw new IOException("Cannot protect suite");
            byte[] buf=new byte[32768];int n;
            while((n=in.read(buf))!=-1)out.write(buf,0,n);
        }
        try(JarFile z=new JarFile(jar,false)){
            runtime.installResources(z);
        }
        runtime.loader=new DexClassLoader(jar.getPath(),cache.getPath(),null,context.getClassLoader());
        Thread.currentThread().setContextClassLoader(runtime.loader);
        return runtime.loader.loadClass(metadata.getProperty("main")).asSubclass(MIDlet.class).getConstructor().newInstance();
    }
    @Override protected void onResume(){
        super.onResume();
        if(queue!=null)queue.post(()->{
            if(midlet==null||ending.get())return;
            try{started=true;midlet.startOriginal();}catch(Throwable e){failure(e);}
        });
    }
    @Override protected void onPause(){
        if(queue!=null)queue.post(()->{
            if(started&&!runtime.stopped){
                try{midlet.pauseOriginal();}catch(Throwable e){failure(e);}
            }
        });
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(queue!=null){
            boolean dedicated=false;
            ActivityManager manager=(ActivityManager)getSystemService(ACTIVITY_SERVICE);
            java.util.List<ActivityManager.RunningAppProcessInfo> processes=manager.getRunningAppProcesses();
            if(processes!=null)for(ActivityManager.RunningAppProcessInfo p:processes)
                if(p.pid==android.os.Process.myPid()&&p.processName.equals(getPackageName()+":jme"))dedicated=true;
            final boolean terminate=dedicated&&isFinishing();
            Runnable stop=()->{if(terminate)android.os.Process.killProcess(android.os.Process.myPid());};
            if(terminate)new Handler(Looper.getMainLooper()).postDelayed(stop,1500);
            queue.post(()->{
                try{if(midlet!=null&&!runtime.stopped)midlet.destroyOriginal();}
                catch(Throwable e){android.util.Log.w("K770Jme","Destroy failed",e);}
                finally{runtime.close();events.quitSafely();stop.run();}
            });
        }
        super.onDestroy();
    }
    public void frame(Bitmap image){if(!ending.get())lcd.present(image);}
    public void ended(){if(ending.compareAndSet(false,true))runOnUiThread(this::finish);}
    public void failure(Throwable error){
        if(!ending.compareAndSet(false,true))return;
        android.util.Log.e("K770Jme",runtime.app,error);
        runOnUiThread(()->{
            Toast.makeText(this,"Java application error: "+error.getClass().getSimpleName(),Toast.LENGTH_LONG).show();
            finish();
        });
    }
    private int translate(KeyEvent event){
        int code=event.getKeyCode();
        if(code==KeyEvent.KEYCODE_SOFT_LEFT||code==KeyEvent.KEYCODE_MENU)return -6;
        if(code==KeyEvent.KEYCODE_SOFT_RIGHT)return -7;
        switch(code){
            case KeyEvent.KEYCODE_DPAD_UP:return -1;
            case KeyEvent.KEYCODE_DPAD_DOWN:return -2;
            case KeyEvent.KEYCODE_DPAD_LEFT:return -3;
            case KeyEvent.KEYCODE_DPAD_RIGHT:return -4;
            case KeyEvent.KEYCODE_DPAD_CENTER:case KeyEvent.KEYCODE_ENTER:case KeyEvent.KEYCODE_NUMPAD_ENTER:return -5;
            case KeyEvent.KEYCODE_CLEAR:case KeyEvent.KEYCODE_DEL:return -8;
            case KeyEvent.KEYCODE_PLUS:return '+';
            case KeyEvent.KEYCODE_STAR:return '*';
            case KeyEvent.KEYCODE_POUND:return '#';
            default:return event.getUnicodeChar();
        }
    }
    @Override public boolean dispatchKeyEvent(KeyEvent raw){
        KeyEvent event=HardwareKeys.normalize(this,raw);
        int code=event.getKeyCode();
        if(code==KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(event);
        if(event.getAction()!=KeyEvent.ACTION_DOWN&&event.getAction()!=KeyEvent.ACTION_UP)
            return super.dispatchKeyEvent(event);
        // Pair releases with the MIDP key originally pressed, even if modifiers change.
        int source=raw.getKeyCode()==KeyEvent.KEYCODE_UNKNOWN?-raw.getScanCode():raw.getKeyCode();
        int held=pressed.get(source);
        boolean first=event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0;
        boolean exit=code==KeyEvent.KEYCODE_ESCAPE||code==KeyEvent.KEYCODE_ENDCALL;
        int key=!first&&held!=0?held:exit?EXIT_KEY:translate(event);
        if(key==EXIT_KEY){
            if(first&&!event.isCanceled())pressed.put(source,EXIT_KEY);
            if(event.getAction()==KeyEvent.ACTION_UP){
                pressed.delete(source);
                if(held==EXIT_KEY&&exit&&!event.isCanceled()&&event.getRepeatCount()==0)ended();
            }
            return true;
        }
        if(key==0||queue==null)return super.dispatchKeyEvent(event);
        int action;
        if(event.getAction()==KeyEvent.ACTION_UP){
            // A canceled UP still releases a held Canvas key. Never invent a press.
            if(held==0)return true;
            pressed.delete(source);
            action=1;
        }else if(event.isCanceled())return true;
        else if(event.getRepeatCount()>0){
            if(held==0)return true;
            action=2;
        }else{
            pressed.put(source,key);
            action=0;
        }
        queue.post(()->runtime.key(key,action));return true;
    }
    private final class Lcd extends View {
        final Bitmap front=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        final Canvas buffer=new Canvas(front);
        final Paint pixels=new Paint();
        Lcd(){super(JmeActivity.this);pixels.setFilterBitmap(false);setBackgroundColor(Color.BLACK);}
        synchronized void present(Bitmap frame){buffer.drawBitmap(frame,0,0,pixels);postInvalidateOnAnimation();}
        @Override protected synchronized void onDraw(Canvas c){
            int w=Math.min(getWidth(),getHeight()*3/4),h=w*4/3;
            int x=(getWidth()-w)/2,y=(getHeight()-h)/2;
            c.drawBitmap(front,null,new Rect(x,y,x+w,y+h),pixels);
        }
    }
}
