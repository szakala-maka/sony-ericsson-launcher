package dev.k770.nativeui.organizer;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;

/** One process lock, fresh reads and atomic rollback protect simultaneous UI/receiver updates. */
public final class OrganizerStore {
    private static final Object LOCK=new Object();
    // A receiver or the lock-screen activity may have changed a timer while HOME was visible.
    private static volatile long revision;
    static long revision(){return revision;}
    private final AtomicFile file;
    public interface Change { void apply(OrganizerData.State state)throws IOException; }
    public OrganizerStore(Context context) { file=new AtomicFile(new File(context.getFilesDir(),"sony-organizer-v1.bin")); }
    public OrganizerData.State read()throws IOException { synchronized(LOCK){return load();} }
    public OrganizerData.State change(Change change)throws IOException {
        synchronized(LOCK){OrganizerData.State s=load();change.apply(s);
            // Validate before touching the committed file; never silently replace unreadable data.
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();OrganizerData.write(s,bytes);byte[] encoded=bytes.toByteArray();if(encoded.length>8*1024*1024)throw new IOException("Organizer storage limit reached");OrganizerData.read(new ByteArrayInputStream(encoded));
            FileOutputStream out=null;try{out=file.startWrite();out.write(encoded);file.finishWrite(out);revision++;}catch(IOException ex){if(out!=null)file.failWrite(out);throw ex;}return s;
        }
    }
    private OrganizerData.State load()throws IOException {
        if(!file.getBaseFile().exists()&&!new File(file.getBaseFile().getPath()+".bak").exists())return new OrganizerData.State();
        try(FileInputStream in=file.openRead()){if(in.getChannel().size()>8*1024*1024)throw new IOException("Organizer file exceeds safe size");return OrganizerData.read(in);}
    }
}
