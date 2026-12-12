package dev.k770.nativeui.jme.midp.midlet;
import dev.k770.nativeui.jme.JmeRuntime;
public abstract class MIDlet {
    protected MIDlet(){}
    protected abstract void startApp() throws MIDletStateChangeException;
    protected abstract void pauseApp();
    protected abstract void destroyApp(boolean unconditional) throws MIDletStateChangeException;
    public final String getAppProperty(String name){return JmeRuntime.current.manifest.getProperty(name);}
    public final void notifyDestroyed(){JmeRuntime.current.close();JmeRuntime.current.host.ended();}
    public final void notifyPaused(){}public final void resumeRequest(){}
    public final int checkPermission(String permission){return 0;}
    public final boolean platformRequest(String url)throws dev.k770.nativeui.jme.midp.io.ConnectionNotFoundException{throw new dev.k770.nativeui.jme.midp.io.ConnectionNotFoundException("External actions require native confirmation");}
    public final void startOriginal()throws MIDletStateChangeException{startApp();}
    public final void pauseOriginal(){pauseApp();}
    public final void destroyOriginal()throws MIDletStateChangeException{destroyApp(true);}
}
