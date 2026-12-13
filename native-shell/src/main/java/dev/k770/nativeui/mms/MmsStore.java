package dev.k770.nativeui.mms;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Atomic private records. Corrupt records are preserved and surfaced, never overwritten by an empty load. */
public final class MmsStore {
    private static final int LEGACY_MAGIC=0x4d4d5301, MAGIC=0x4d4d5302, MAX_RECORD=2*MmsMessage.MAX_BYTES+100000, MAX_MESSAGES=200;
    public final File directory;
    public MmsStore(File directory)throws IOException{this.directory=directory;if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Private MMS storage unavailable");}
    private File path(String id)throws IOException{if(!MmsMessage.validId(id))throw new IOException("Invalid MMS record ID");return new File(directory,id+".mms");}
    public synchronized List<MmsMessage> list()throws IOException{File[] files=directory.listFiles((d,n)->n.endsWith(".mms"));if(files==null||files.length>MAX_MESSAGES)throw new IOException("MMS archive bounds exceeded");List<MmsMessage> out=new ArrayList<>();for(File f:files)out.add(load(f.getName().substring(0,f.getName().length()-4)));out.sort((a,b)->Long.compare(b.created,a.created));return out;}
    public List<MmsMessage> folder(boolean drafts)throws IOException{
        List<MmsMessage> rows=new ArrayList<>();
        for(MmsMessage m:list())if(drafts=="Draft".equals(m.status))rows.add(m);
        return rows;
    }
    public void saveDraft(MmsMessage snapshot,boolean fresh)throws IOException{
        synchronized(MmsBackendLock.LOCK){
            if(snapshot.incoming||snapshot.pending||!"Draft".equals(snapshot.status))throw new IOException("Invalid draft");
            if(!fresh){
                MmsMessage existing=load(snapshot.id);
                if(existing.pending||existing.incoming||!"Draft".equals(existing.status))throw new IOException("Message is no longer editable");
            }else if(path(snapshot.id).exists())throw new IOException("Draft already exists");
            save(snapshot);
        }
    }
    public synchronized MmsMessage load(String id)throws IOException{File file=path(id);if(file.length()>MAX_RECORD)throw new IOException("MMS record too large");try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))){
        int format=in.readInt();
        if(format!=MAGIC&&format!=LEGACY_MAGIC)throw new IOException("Unknown MMS record format");
        MmsMessage m=new MmsMessage();m.id=id;m.recipient=string(in,256);m.sender=string(in,256);m.subject=string(in,1024);m.location=string(in,2048);m.transaction=string(in,1024);m.status=string(in,100);m.token=string(in,100);m.error=string(in,1000);m.created=in.readLong();m.declaredSize=in.readLong();m.subscription=in.readInt();m.incoming=in.readBoolean();m.pending=in.readBoolean();m.voice=in.readBoolean();m.raw=blob(in,MmsMessage.MAX_BYTES);int count=in.readInt();if(count<0||count>MmsMessage.MAX_SLIDES)throw new IOException("Invalid MMS slide count");int remaining=MmsMessage.MAX_BYTES;
        for(int i=0;i<count;i++){
            MmsMessage.Slide s=new MmsMessage.Slide();
            s.text=string(in,MmsMessage.MAX_TEXT);s.mime=string(in,100);s.name=string(in,256);
            s.seconds=in.readInt();s.textTop=in.readBoolean();
            remaining-=s.text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            s.media=blob(in,remaining);remaining-=s.media.length;
            if(format==MAGIC){
                s.extraMillis=in.readInt();s.background=in.readInt();s.foreground=in.readInt();
                s.audioMime=string(in,100);s.audioName=string(in,256);
                s.audio=blob(in,remaining);remaining-=s.audio.length;
            }
            s.validate();
            m.slides.add(s);
        }
        if(in.read()!=-1)throw new IOException("Trailing MMS record bytes");
        return m;
    }}
    public synchronized void save(MmsMessage m)throws IOException{
        File file=path(m.id);
        m.validateSlides();
        if(m.raw==null||m.raw.length>MmsMessage.MAX_BYTES)throw new IOException("MMS bounds exceeded");
        field(m.recipient,256);field(m.sender,256);field(m.subject,1024);field(m.location,2048);field(m.transaction,1024);field(m.status,100);field(m.token,100);field(m.error,1000);
        File[] records=directory.listFiles((d,n)->n.endsWith(".mms"));if(records==null)throw new IOException("Private MMS storage unavailable");long total=0;for(File r:records)total+=r.length();if((!file.exists()&&records.length>=MAX_MESSAGES)||total-file.length()>32L*1024*1024)throw new IOException("MMS archive full; delete old local messages");
        atomic(file,record(m));
    }
    /** A take can outlive the slide being recorded. Compare before committing it. */
    boolean replaceAudio(MmsMessage original,MmsMessage next)throws IOException{
        synchronized(MmsBackendLock.LOCK){
            if(!original.id.equals(next.id)||!path(original.id).isFile())return false;
            MmsMessage existing=load(original.id);
            if(existing.pending||existing.incoming||!"Draft".equals(existing.status)
                    ||!Arrays.equals(record(existing),record(original)))return false;
            saveDraft(next,false);
            return true;
        }
    }
    private static byte[] record(MmsMessage m)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(bytes)){out.writeInt(MAGIC);out.writeUTF(m.recipient);out.writeUTF(m.sender);out.writeUTF(m.subject);out.writeUTF(m.location);out.writeUTF(m.transaction);out.writeUTF(m.status);out.writeUTF(m.token);out.writeUTF(m.error);out.writeLong(m.created);out.writeLong(m.declaredSize);out.writeInt(m.subscription);out.writeBoolean(m.incoming);out.writeBoolean(m.pending);out.writeBoolean(m.voice);writeBlob(out,m.raw);out.writeInt(m.slides.size());
            for(MmsMessage.Slide s:m.slides){
                out.writeUTF(s.text);out.writeUTF(s.mime);out.writeUTF(s.name);
                out.writeInt(s.seconds);out.writeBoolean(s.textTop);writeBlob(out,s.media);
                out.writeInt(s.extraMillis);out.writeInt(s.background);out.writeInt(s.foreground);
                out.writeUTF(s.audioMime);out.writeUTF(s.audioName);writeBlob(out,s.audio);
            }
        }
        if(bytes.size()>MAX_RECORD)throw new IOException("MMS record bounds exceeded");return bytes.toByteArray();
    }
    public synchronized void delete(String id)throws IOException{MmsMessage m=load(id);if(m.pending)throw new IOException("Transport result is pending; this message cannot be deleted yet");Files.delete(path(id).toPath());}
    public static void atomic(File file,byte[] bytes)throws IOException{File temp=new File(file.getParentFile(),file.getName()+".new");try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);out.getFD().sync();}try{Files.move(temp.toPath(),file.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException unsupported){Files.move(temp.toPath(),file.toPath(),StandardCopyOption.REPLACE_EXISTING);}}
    private static String string(DataInputStream in,int max)throws IOException{String s=in.readUTF();if(s.length()>max)throw new IOException("MMS field bounds exceeded");return s;}
    private static void field(String s,int max)throws IOException{if(s==null||s.length()>max)throw new IOException("MMS field bounds exceeded");}
    private static byte[] blob(DataInputStream in,int max)throws IOException{int n=in.readInt();if(n<0||n>max)throw new IOException("MMS blob bounds exceeded");byte[] b=new byte[n];in.readFully(b);return b;}
    private static void writeBlob(DataOutputStream out,byte[] b)throws IOException{out.writeInt(b.length);out.write(b);}
    public static byte[] bounded(InputStream in,int max)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1){if(out.size()+n>max)throw new IOException("MMS attachment exceeds size limit");out.write(buffer,0,n);}return out.toByteArray();}
}
