package dev.k770.nativeui.files;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

/** Provider-independent transfer safety policy. All Store calls belong on a worker. */
public final class FilesTransfer {
    private FilesTransfer() {}
    public static final class Info {
        public final String uri, identity, name, mime;
        public final long size, modified;
        public final boolean directory, regular, writable, deletable, creatable;
        public Info(String uri,String identity,String name,String mime,long size,long modified,
                    boolean directory,boolean regular,boolean writable,boolean deletable,boolean creatable) {
            this.uri=uri;this.identity=identity;this.name=name;this.mime=mime;this.size=size;this.modified=modified;
            this.directory=directory;this.regular=regular;this.writable=writable;this.deletable=deletable;this.creatable=creatable;
        }
        boolean sameVersion(Info other) {
            return regular&&other.regular&&identity.equals(other.identity)&&name.equals(other.name)
                    &&mime.equals(other.mime)&&size==other.size&&modified==other.modified;
        }
    }
    interface RowCheck { void check(List<Info> rows) throws IOException; }
    public interface Store {
        Info info(String uri) throws Exception;
        /** Must reject null/incomplete/loading/error listings and unknown identities/names. */
        List<Info> children(String folder) throws Exception;
        String create(String folder,String mime,String name) throws Exception;
        InputStream read(String uri) throws Exception;
        OutputStream write(String uri) throws Exception;
        boolean delete(String uri) throws Exception;
    }
    public static final class Job {
        public volatile long bytes,size=-1;
        public volatile String phase="Checking source and destination";
        public volatile boolean cancelled,deletionStarted;
        private boolean moreItems;
        // A delete already in progress cannot be undone. Cancellation can still stop later items.
        public synchronized boolean cancel() {if(deletionStarted&&!moreItems)return false;cancelled=true;return true;}
        public synchronized boolean beginDelete() {if(cancelled||deletionStarted)return false;deletionStarted=true;return true;}
        public void check() throws IOException {if(cancelled)throw new IOException("Transfer cancelled.");}
        synchronized void startBatchItem(boolean more) throws IOException {
            check();moreItems=more;bytes=0;size=-1;phase="Checking source and destination";
        }
        synchronized void finishBatchItem() {deletionStarted=false;moreItems=false;}
    }
    public static String validName(String value) throws IOException {
        if(value==null||value.trim().isEmpty()||!value.equals(value.trim())||value.equals(".")||value.equals("..")
                ||value.indexOf('/')>=0||value.indexOf('\\')>=0||value.length()>180)
            throw new IOException("Use a name without slashes, leading/trailing spaces, or dot-only names (180 characters maximum).");
        for(int i=0;i<value.length();i++)if(Character.isISOControl(value.charAt(i)))throw new IOException("Names cannot contain control characters.");
        return value;
    }
    public static Set<String> checkNames(Store store,String folder,String name,String exceptIdentity) throws Exception {
        validName(name);Set<String> ids=new HashSet<>();
        for(Info item:store.children(folder)) {
            if(item.identity==null||item.name==null)throw new IOException("Incomplete destination listing. Refresh before retrying.");
            ids.add(item.identity);
            if(!item.identity.equals(exceptIdentity)&&name.equalsIgnoreCase(item.name))throw new IOException("That name already exists. Choose a different name.");
        }
        return ids;
    }
    private static InputStream requireRead(Store store,String uri) throws Exception {
        InputStream stream=store.read(uri);if(stream==null)throw new IOException("Provider returned no readable stream.");return stream;
    }
    private static OutputStream requireWrite(Store store,String uri) throws Exception {
        OutputStream stream=store.write(uri);if(stream==null)throw new IOException("Provider returned no writable stream.");return stream;
    }
    private static byte[] hash(Store store,String uri,long expected,Job job) throws Exception {
        MessageDigest digest=MessageDigest.getInstance("SHA-256");long bytes=0;
        try(InputStream input=requireRead(store,uri)) {
            byte[] buffer=new byte[65536];int count;
            while(true){job.check();count=input.read(buffer);if(count<0)break;if(count==0)continue;
                if(count>expected-bytes)throw new IOException("Verification found unexpected extra bytes.");
                digest.update(buffer,0,count);bytes+=count;}
        }
        job.check();if(bytes!=expected)throw new IOException("Verification found missing bytes.");return digest.digest();
    }
    public static String run(Store store,String sourceUri,String folder,String name,boolean cut,Job job) {
        return run(store,sourceUri,folder,name,cut,job,null);
    }
    static String run(Store store,String sourceUri,String folder,String name,boolean cut,Job job,Info selection) {
        return run(store,sourceUri,folder,name,cut,job,selection,null,null).message;
    }
    static final class Result {
        final boolean completed;
        final String message;
        Result(boolean completed,String message){this.completed=completed;this.message=message;}
    }
    // A batch pins the destination folder and guards all selected and previously seen identities.
    static Result run(Store store,String sourceUri,String folder,String name,boolean cut,Job job,Info selection,
                      String folderIdentity,Set<String> reserved) {
        String created=null;boolean attempted=false,closed=false;
        try {
            validName(name);job.check();Info source=store.info(sourceUri),parent=store.info(folder);
            if(selection!=null&&!selection.sameVersion(source))throw new IOException("Selected source changed. Select it again.");
            if(folderIdentity!=null&&(!folderIdentity.equals(parent.identity)||!folder.equals(parent.uri)||!sourceUri.equals(source.uri)))
                throw new IOException("Source or destination changed. Select it again.");
            if(!source.regular||source.directory)throw new IOException("Directory, virtual, and partial-document transfers are unsupported. Select a regular file.");
            if(source.identity.equals(parent.identity))throw new IOException("Source and destination are the same document.");
            if(cut&&!source.deletable)throw new IOException("Source cannot be deleted. Use Copy.");
            if(!parent.directory||!parent.creatable)throw new IOException("Destination is read-only or cannot create files.");
            Set<String> previous=checkNames(store,folder,name,null);job.check();job.size=source.size;
            MessageDigest digest=MessageDigest.getInstance("SHA-256");Info destination;
            // Opening the source precedes creation. Successful close of BOTH streams precedes verification/deletion.
            try(InputStream input=requireRead(store,sourceUri)) {
                job.check();attempted=true;created=store.create(folder,source.mime,name);
                if(created==null)throw new IOException("Provider did not confirm creation.");
                destination=store.info(created);
                if(destination.identity.equals(source.identity)||destination.identity.equals(parent.identity)
                        ||previous.contains(destination.identity)||(reserved!=null&&!reserved.add(destination.identity)))
                    throw new IOException("Provider returned an existing document; nothing was written.");
                if(!destination.regular||destination.directory||!destination.writable||!name.equals(destination.name)
                        ||destination.identity.isEmpty()||!created.equals(destination.uri))
                    throw new IOException("Provider did not create the requested writable regular file/name.");
                // Detect a concurrent name collision after creation, before writing.
                checkNames(store,folder,name,destination.identity);
                job.check();job.phase="Copying "+name;
                try(OutputStream output=requireWrite(store,created)) {
                    byte[] buffer=new byte[65536];int count;
                    while(true){job.check();count=input.read(buffer);if(count<0)break;if(count==0)continue;job.check();
                        if(source.size>=0&&count>source.size-job.bytes)throw new IOException("Source grew while copying.");
                        output.write(buffer,0,count);digest.update(buffer,0,count);job.bytes+=count;}
                    job.check();if(source.size>=0&&job.bytes!=source.size)throw new IOException("Source length changed or data is incomplete.");
                    output.flush();job.phase="Closing destination";
                }
            }
            closed=true;job.check();
            String copied="Copied "+name+" ("+job.bytes+" bytes). ";
            if(!cut)return new Result(true,copied+"Source kept.");
            job.phase="Verifying destination (SHA-256)";
            byte[] expected=digest.digest();
            Info afterDestination=store.info(created);
            if(!destination.identity.equals(afterDestination.identity)||!afterDestination.regular||(afterDestination.size>=0&&afterDestination.size!=job.bytes))
                throw new IOException("Destination size/state is uncertain.");
            if(!MessageDigest.isEqual(expected,hash(store,created,job.bytes,job)))throw new IOException("Destination byte verification failed.");
            job.phase="Checking original before deletion";
            Info after=store.info(sourceUri);
            if(!source.sameVersion(after)||!after.deletable||source.size<0||source.modified<=0)
                throw new IOException("Source identity/version or metadata cannot be verified; inspect both files.");
            // Re-read the original too: unchanged metadata alone is not proof of unchanged content.
            if(!MessageDigest.isEqual(expected,hash(store,sourceUri,job.bytes,job)))throw new IOException("Source bytes changed while copying.");
            Info latest=store.info(sourceUri);
            if(!source.sameVersion(latest)||!latest.deletable||latest.directory||!sourceUri.equals(latest.uri))
                throw new IOException("Source metadata changed during verification.");
            if(!afterDestination.sameVersion(store.info(created)))throw new IOException("Destination changed during verification.");
            if(!job.beginDelete())return new Result(false,copied+"Cut cancelled; source kept.");
            job.phase="Removing original";
            if(!store.delete(sourceUri))return new Result(false,copied+"Source deletion was not confirmed. Inspect both locations before retrying.");
            return new Result(true,"Moved "+name+" ("+job.bytes+" bytes). Source deletion confirmed.");
        } catch(Exception error) {
            String reason=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();
            if(job.deletionStarted)return new Result(false,"Copy completed. Source deletion is uncertain; inspect both locations. "+reason);
            if(closed)return new Result(false,"Copy completed. Source kept; final verification/cancellation: "+reason);
            return new Result(false,"Source kept. "+(created!=null?"Destination may be partial; inspect or delete it before retrying. ":attempted
                    ?"Provider may have created a partial destination; inspect the folder before retrying. ":"No destination created. ")+reason);
        }
    }
}
