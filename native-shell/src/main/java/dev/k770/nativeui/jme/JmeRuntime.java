package dev.k770.nativeui.jme;

import android.app.Activity;
import android.graphics.Bitmap;
import java.io.*;
import java.util.*;
import dev.k770.nativeui.jme.midp.lcdui.*;

/** One original suite per Activity/class loader. All storage is private to the suite. */
public final class JmeRuntime {
    public interface Host { void frame(Bitmap image); void ended(); void failure(Throwable error); }
    public static volatile JmeRuntime current;
    public final String app;
    public final File directory;
    public final Properties manifest = new Properties();
    public final Host host;
    public volatile ClassLoader loader;
    public volatile Displayable display;
    public volatile boolean stopped;
    public final java.util.List<Closeable> handles = new ArrayList<>();
    public JmeRuntime(String app, File directory, Host host) {
        this.app=app; this.directory=directory; this.host=host; directory.mkdirs(); current=this;
        // The bundled Photo Mate JAR lacks two required installer attributes.
        // module_0 through module_2 are supplied. Manifest values take precedence.
        if("photomate".equals(app)){
            manifest.setProperty("MODULECOUNT","3");
            // Static navigation requires navBackground.png and navRing.png, absent here.
            manifest.setProperty("moduleNavigatorStyle","dynamic");
        }
    }
    public void installResources(java.util.jar.JarFile jar)throws IOException{
        jar.getManifest().getMainAttributes().forEach((k,v)->manifest.setProperty(k.toString(),v.toString()));
        if(!"photomate".equals(app))return;
        String base=manifest.getProperty("storagePath");
        for(java.util.jar.JarEntry entry:Collections.list(jar.entries())){
            String name=entry.getName();
            if(entry.isDirectory()||!("index.data".equals(name)||name.startsWith("module_")))continue;
            File target=resolve(base+name);
            if(target.isFile()&&target.length()==entry.getSize())continue;
            target.getParentFile().mkdirs();
            try(InputStream in=jar.getInputStream(entry)){
                java.nio.file.Files.copy(in,target.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }
    public InputStream resource(String name) throws IOException {
        String path=name.startsWith("/")?name.substring(1):name;
        InputStream in=loader.getResourceAsStream(path);
        if(in==null) throw new FileNotFoundException(name); return in;
    }
    public void show(Displayable next) {
        Displayable old=display; if(old instanceof Canvas)((Canvas)old).hidden();
        display=next; if(next instanceof Canvas)((Canvas)next).shown();
        repaint();
    }
    private final java.util.concurrent.atomic.AtomicBoolean painting=new java.util.concurrent.atomic.AtomicBoolean();
    private long nextFrame;
    public void repaint() {
        Displayable view=display;
        if(stopped||view==null||!painting.compareAndSet(false,true))return;
        try {
            // Some MIDlets call repaint/serviceRepaints in a tight loop.
            long wait=nextFrame-System.nanoTime();
            if(wait>0)java.util.concurrent.locks.LockSupport.parkNanos(wait);
            nextFrame=System.nanoTime()+16_666_667L;
            Bitmap b=view.render();
            if(b!=null&&view==display&&!stopped)host.frame(b);
        } catch(Throwable e){host.failure(e);}
        finally{painting.set(false);}
        if(view!=display)repaint();
    }
    public void key(int key, int action) {
        Displayable d=display; if(d==null||stopped)return;
        try{d.dispatchKey(key,action); repaint();}catch(Throwable e){host.failure(e);}
    }
    public synchronized void close() {
        stopped=true;
        for(Closeable c:handles)try{c.close();}catch(IOException ignored){}
        handles.clear();
    }
    /** Never maps a MIDlet path to Android shared storage. */
    public File resolve(String url) throws IOException {
        if(!url.startsWith("file:///"))throw new IOException("Only private file URLs are supported");
        String path=url.substring(8).replace(':','_');
        File base=new File(directory,"files"); base.mkdirs();
        File target=new File(base,path).getCanonicalFile();
        if(!target.getPath().startsWith(base.getCanonicalPath()+File.separator)&&!target.equals(base.getCanonicalFile()))
            throw new IOException("Path outside suite");
        return target;
    }
}
