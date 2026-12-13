package dev.k770.nativeui.files;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.files.FilesTransfer.Job;

/** In-memory provider with deterministic failures and cancellations at Store call boundaries. */
public final class FilesBatchTest {
    private static int checks;
    private static void check(boolean value,String reason) {
        checks++;
        if(!value)throw new AssertionError(reason);
    }
    private static Info file(String uri,String id,String name,long size,long time,boolean deletable) {
        return new Info(uri,id,name,"text/plain",size,time,false,true,true,deletable,false);
    }
    private static Info folder(String uri,String id,boolean creatable) {
        return new Info(uri,id,"Folder","directory",0,1,true,false,false,true,creatable);
    }
    private static final class Store implements FilesTransfer.Store {
        final Job job=new Job();
        final List<Info> rows=new ArrayList<>(),children=new ArrayList<>();
        final Map<String,Info> metadata=new HashMap<>();
        final Map<String,byte[]> data=new HashMap<>();
        final List<String> events=new ArrayList<>(),deleted=new ArrayList<>();
        int creates,writes;
        String trigger,alias,refuse,disconnect,corrupt;
        int occurrence;
        Runnable callback;
        Store(){this(3);}
        Store(int count) {
            metadata.put("dir",folder("dir","folder",true));
            for(int i=0;i<count;i++) {
                String uri="s"+i;
                byte[] bytes=new byte[i+1];Arrays.fill(bytes,(byte)(10+i));
                data.put(uri,bytes);
                rows.add(file(uri,"id"+i,i+".txt",bytes.length,1,true));
                metadata.put(uri,rows.get(i));
            }
        }
        void replace(int index,Info item) {rows.set(index,item);metadata.put(item.uri,item);}
        void on(String event,int number,Runnable action) {trigger=event;occurrence=number;callback=action;}
        void event(String event) {
            events.add(event);
            if(event.equals(trigger)&&--occurrence==0)callback.run();
        }
        @Override public Info info(String uri) {event("info "+uri);return metadata.get(uri);}
        @Override public List<Info> children(String uri) {event("list");return new ArrayList<>(children);}
        @Override public String create(String parent,String mime,String name) {
            String uri="d"+creates++;
            event("create "+uri);
            Info item=file(uri,alias==null?uri:alias,name,-1,1,true);
            metadata.put(uri,item);children.add(item);return uri;
        }
        @Override public InputStream read(String uri) throws IOException {
            event("read "+uri);
            if(!data.containsKey(uri))throw new IOException("Missing data");
            byte[] bytes=data.get(uri).clone();
            if(uri.equals(corrupt))bytes[0]^=1;
            return new ByteArrayInputStream(bytes);
        }
        @Override public OutputStream write(String uri) {
            writes++;event("write "+uri);
            return new ByteArrayOutputStream(){
                @Override public void close() throws IOException {
                    super.close();data.put(uri,toByteArray());event("close "+uri);
                }
            };
        }
        @Override public boolean delete(String uri) throws IOException {
            check(job.deletionStarted,"delete must be gated");
            event("delete "+uri);
            if(uri.equals(refuse))return false;
            deleted.add(uri);data.remove(uri);metadata.remove(uri);
            if(uri.equals(disconnect))throw new IOException("Disconnected after deletion");
            return true;
        }
        String run(String destination,boolean move) {return FilesBatch.run(this,rows,destination,move,job);}
        void untouched(String result,String reason) {
            check(result.contains(" 0 of ")&&result.contains("Stopped")&&creates==0&&writes==0&&deleted.isEmpty(),
                    reason+" / "+result);
        }
    }
    private static void invalid(Store store,boolean deleting,String reason) throws Exception {
        try {FilesBatch.validate(store,store.rows,deleting);throw new AssertionError(reason);}
        catch(IOException expected) {check(store.creates==0&&store.deleted.isEmpty(),reason);}
    }

    private static void selections() throws Exception {
        invalid(new Store(0),false,"empty");
        Store oversized=new Store(33);
        invalid(oversized,false,"oversized");
        oversized.untouched(oversized.run(null,false),"oversized delete");
        Store full=new Store(32);
        FilesBatch.validate(full,full.rows,false);
        check(full.events.size()==32&&full.creates==0,"share checks each file without writes");
        check(full.run(null,false).equals("Deleted 32 of 32.")&&full.deleted.size()==32,"limit inclusive");
        Store duplicate=new Store();duplicate.rows.set(2,duplicate.rows.get(0));
        invalid(duplicate,false,"duplicate URI");
        Store alias=new Store();alias.replace(2,file("alias","id0","2.txt",3,1,true));
        invalid(alias,false,"different URI for the same document");
        alias.untouched(alias.run(null,false),"alias delete");
        Store dir=new Store();dir.replace(2,folder("s2","id2",true));
        invalid(dir,true,"directory");
        dir.untouched(dir.run(null,false),"no folder deletion");
        Store virtual=new Store();
        virtual.replace(2,new Info("s2","id2","2.txt","text/plain",3,1,false,false,true,true,false));
        invalid(virtual,false,"virtual or partial file");
        Store changed=new Store();changed.metadata.put("s2",file("s2","id2","2.txt",3,2,true));
        invalid(changed,false,"changed version");
        changed.untouched(changed.run("dir",false),"last source changed before copy");
        changed.untouched(changed.run(null,false),"last source changed before deletion");
        Store wrongUri=new Store();wrongUri.metadata.put("s2",file("other","id2","2.txt",3,1,true));
        invalid(wrongUri,false,"provider returned a different URI");
        Store protectedFile=new Store();protectedFile.metadata.put("s2",file("s2","id2","2.txt",3,1,false));
        FilesBatch.validate(protectedFile,protectedFile.rows,false);
        invalid(protectedFile,true,"lost delete capability");
        protectedFile.untouched(protectedFile.run("dir",true),"nondeletable last move");
        protectedFile.untouched(protectedFile.run(null,false),"nondeletable last delete");
        check(protectedFile.run("dir",false).equals("Copied 3 of 3."),"copy does not need delete capability");
    }

    private static void destinations() {
        Store duplicates=new Store();duplicates.replace(2,file("s2","id2","0.TXT",3,1,true));
        duplicates.untouched(duplicates.run("dir",true),"case-insensitive intra-batch conflict");
        Store invalid=new Store();invalid.replace(2,file("s2","id2","../bad",3,1,true));
        invalid.untouched(invalid.run("dir",false),"invalid last name");
        Store collision=new Store();collision.children.add(file("old","old","2.TXT",1,1,true));
        collision.untouched(collision.run("dir",true),"existing last name");
        Store incomplete=new Store();incomplete.children.add(null);
        incomplete.untouched(incomplete.run("dir",false),"incomplete listing");
        Store readOnly=new Store();readOnly.metadata.put("dir",folder("dir","folder",false));
        readOnly.untouched(readOnly.run("dir",true),"read-only destination");
        Store unverified=new Store();unverified.replace(2,file("s2","id2","2.txt",3,0,true));
        unverified.untouched(unverified.run("dir",true),"unverifiable later move");
        Store alias=new Store();alias.alias="id2";
        String result=alias.run("dir",true);
        check(result.contains("Moved 0 of 3")&&alias.writes==0&&alias.deleted.isEmpty(),"creation aliases later source");
        Store race=new Store();
        race.on("close d0",1,()->race.children.add(file("other","other","1.TXT",1,1,true)));
        check(race.run("dir",false).contains("Copied 1 of 3")&&race.creates==1,"new conflict checked per item");
        Store replaced=new Store();
        replaced.on("close d0",1,()->replaced.metadata.put("dir",folder("dir","different",true)));
        check(replaced.run("dir",false).contains("Copied 1 of 3")&&replaced.creates==1,"folder replacement stops batch");
    }

    private static void transfers() {
        Store copied=new Store();
        check(copied.run("dir",false).equals("Copied 3 of 3.")&&copied.deleted.isEmpty(),"copy all");
        for(int i=0;i<3;i++)check(Arrays.equals(copied.data.get("s"+i),copied.data.get("d"+i)),"exact copy "+i);
        Store moved=new Store();
        check(moved.run("dir",true).equals("Moved 3 of 3."),"multi-file move");
        check(moved.deleted.equals(Arrays.asList("s0","s1","s2")),"delete each source once in order");
        for(int i=0;i<3;i++) {
            List<String> before=moved.events.subList(0,moved.events.indexOf("delete s"+i));
            check(before.indexOf("close d"+i)<before.indexOf("read d"+i)
                    &&Collections.frequency(before,"read s"+i)==2,"destination and source read back before deletion "+i);
        }
        Store corrupt=new Store();corrupt.corrupt="d1";
        String result=corrupt.run("dir",true);
        check(result.contains("Moved 1 of 3")&&result.contains("verification failed")&&corrupt.creates==2
                &&corrupt.deleted.equals(Collections.singletonList("s0")),"failed second hash stops, keeps source");
        Store refused=new Store();refused.refuse="s1";
        result=refused.run("dir",true);
        check(result.contains("Moved 1 of 3")&&result.contains("not confirmed")&&refused.creates==2
                &&refused.data.containsKey("s1")&&refused.data.containsKey("d1"),"completed copy is not a confirmed move");
        Store uncertain=new Store();uncertain.disconnect="s1";
        result=uncertain.run("dir",true);
        check(result.contains("Moved 1 of 3")&&result.contains("uncertain")&&uncertain.creates==2,"uncertain second move");
        Store changed=new Store();
        changed.on("close d0",1,()->changed.metadata.put("s1",file("s1","id1","1.txt",2,4,true)));
        check(changed.run("dir",false).contains("Copied 1 of 3")&&changed.creates==1,"recheck selection before next copy");
        Store failed=new Store();
        failed.on("write d1",1,()->{throw new IllegalStateException("Copied 3 of 3.");});
        check(failed.run("dir",false).startsWith("Copied 1 of 3. Stopped.")&&failed.creates==2,"write failure stops despite misleading message");
    }

    private static void deletions() {
        Store refused=new Store();refused.refuse="s1";
        String result=refused.run(null,false);
        check(result.contains("Deleted 1 of 3")&&result.contains("not confirmed")&&refused.deleted.size()==1,"delete false");
        Store uncertain=new Store();uncertain.disconnect="s1";
        result=uncertain.run(null,false);
        check(result.contains("Deleted 1 of 3")&&result.contains("uncertain")&&uncertain.data.containsKey("s2"),"delete throws after effect");
        Store changed=new Store();
        changed.on("delete s0",1,()->changed.metadata.put("s1",file("s1","replaced","1.txt",2,1,true)));
        check(changed.run(null,false).contains("Deleted 1 of 3")&&changed.deleted.size()==1,"recheck immediately before deletion");
        Store snapshot=new Store();
        snapshot.on("delete s0",1,snapshot.rows::clear);
        check(snapshot.run(null,false).equals("Deleted 3 of 3."),"selection isolated from caller edits");
    }

    private static void cancellation() {
        Store initial=new Store();initial.job.cancel();
        initial.untouched(initial.run("dir",true),"cancel before preflight");
        Store preflight=new Store();preflight.on("info s1",1,preflight.job::cancel);
        preflight.untouched(preflight.run(null,false),"cancel during preflight");
        Store explicit=new Store();explicit.on("info s1",2,explicit.job::cancel);
        String result=explicit.run(null,false);
        check(result.contains("Deleted 1 of 3")&&result.contains("cancelled")&&explicit.deleted.size()==1,"second deletion gated");
        Store between=new Store();between.on("delete s0",1,between.job::cancel);
        check(between.run(null,false).contains("Deleted 1 of 3")&&between.deleted.size()==1,"cancel remaining during provider delete");
        Store duringMove=new Store();duringMove.on("delete s0",1,duringMove.job::cancel);
        check(duringMove.run("dir",true).contains("Moved 1 of 3")&&duringMove.creates==1,"cancel remaining during move delete");
        Store verify=new Store();verify.on("read d1",1,verify.job::cancel);
        result=verify.run("dir",true);
        check(result.contains("Moved 1 of 3")&&result.contains("cancelled")&&verify.creates==2
                &&verify.deleted.size()==1&&verify.data.containsKey("s1"),"cancel in second verification");
        Store gate=new Store();gate.on("info d1",3,gate.job::cancel);
        result=gate.run("dir",true);
        check(result.contains("Moved 1 of 3")&&result.contains("cancelled")&&gate.deleted.size()==1,"cancel just before second move deletion");
        Store copy=new Store();copy.on("write d1",1,copy.job::cancel);
        check(copy.run("dir",false).contains("Copied 1 of 3")&&copy.creates==2&&copy.deleted.isEmpty(),"cancel in second copy");
    }

    private static void localFiles(Path temp) throws Exception {
        Path root=Files.createTempDirectory(temp,"batch-").toRealPath();
        Path source=Files.createDirectory(root.resolve("source")),target=Files.createDirectory(root.resolve("target"));
        Path copies=Files.createDirectory(root.resolve("copies"));
        List<byte[]> contents=Arrays.asList(new byte[0],new byte[]{7},new byte[65537]);
        contents.get(2)[65536]=42;
        try(LocalFiles store=new LocalFiles(Collections.singletonList(new LocalFiles.Root(root.toFile(),"Fixture",true)),write->{})) {
            for(int i=0;i<contents.size();i++)Files.write(source.resolve(i+".bin"),contents.get(i));
            String result=FilesBatch.run(store,store.children(source.toString()),target.toString(),true,new Job());
            check(result.equals("Moved 3 of 3.")&&store.children(source.toString()).isEmpty(),"direct move / "+result);
            List<Info> moved=store.children(target.toString());
            result=FilesBatch.run(store,moved,copies.toString(),false,new Job());
            check(result.equals("Copied 3 of 3."),"direct copy / "+result);
            for(int i=0;i<contents.size();i++) {
                check(Arrays.equals(contents.get(i),Files.readAllBytes(target.resolve(i+".bin"))),"direct move bytes");
                check(Arrays.equals(contents.get(i),Files.readAllBytes(copies.resolve(i+".bin"))),"direct copy bytes");
            }
            result=FilesBatch.run(store,moved,null,false,new Job());
            check(result.equals("Deleted 3 of 3.")&&store.children(target.toString()).isEmpty()
                    &&store.children(copies.toString()).size()==3,"direct delete leaves copies / "+result);
        }
    }

    public static void main(String[] args) throws Exception {
        selections();destinations();transfers();deletions();cancellation();
        localFiles(Paths.get(args[0]));
        System.out.println("PASS "+checks+" file batch checks (synthetic provider and temporary direct storage)");
    }
}
