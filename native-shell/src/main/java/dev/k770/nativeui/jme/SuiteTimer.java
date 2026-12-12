package dev.k770.nativeui.jme;
import java.util.Timer;
import java.util.TimerTask;

/** Photo Mate starts the animation timer while its module worker sleeps for 100 ms. */
public final class SuiteTimer extends Timer {
    public SuiteTimer(){super();}
    @Override public void scheduleAtFixedRate(TimerTask task,long delay,long period){
        if(!task.getClass().getName().equals("com.sonyericsson.photomate.k")){
            super.scheduleAtFixedRate(task,delay,period);
            return;
        }
        // Defer scheduling the original task until its worker publishes the sprite owner.
        // Schedule the task itself so TimerTask.cancel() continues to work.
        try{
            Class<?> gui=task.getClass().getClassLoader().loadClass("com.sonyericsson.photomate.z");
            Object owner=gui.getMethod("a").invoke(null);
            java.lang.reflect.Field navigator=gui.getField("d");
            schedule(new TimerTask(){
                public void run(){
                    try{
                        if(navigator.get(owner)==null)return;
                        cancel();
                        SuiteTimer.super.scheduleAtFixedRate(task,delay,period);
                    }catch(IllegalAccessException e){cancel();JmeRuntime.current.host.failure(e);}
                    catch(IllegalStateException cancelled){cancel();}
                }
            },0,period);
        }catch(ReflectiveOperationException e){JmeRuntime.current.host.failure(e);}
    }
}
