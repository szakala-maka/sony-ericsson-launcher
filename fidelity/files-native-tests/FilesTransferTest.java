package dev.k770.nativeui.files;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.files.FilesTransfer.Job;

/** Host tests with a deliberately hostile provider, exercising observable safety outcomes. */
public final class FilesTransferTest {
    private static int checks;
    private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private static byte[] bytes(String value){return value.getBytes(StandardCharsets.UTF_8);}
    private static final class Store implements FilesTransfer.Store {
        byte[] source=bytes("original bytes"),destination;
        final Map<String,Info> extra=new LinkedHashMap<>();
        boolean created,deleted,wrote,readClosed,writeClosed,replacedAfterVerification;
        boolean directory,virtual,unknownSize,unknownTime,readOnly,conflict,aliasSource,aliasExisting,
                incomplete,createThrows,writeThrows,flushThrows,readCloseThrows,writeCloseThrows,verifyCloseThrows,
                corruptDestination,mutateSource,metadataChange,sourceShrink,sourceGrow,deleteFalse,deleteThrows,
                concurrentConflict,nullRead,nullWrite,renamedDestination,badDestinationSize;
        Job cancelOnWrite,cancelOnVerify;
        int sourceReads,destReads;
        Info regular(String uri,String identity,String name,long size,long modified){return new Info(uri,identity,name,"text/plain",size,modified,false,true,true,true,false);}
        @Override public Info info(String uri) throws Exception {
            if(uri.equals("folder"))return new Info(uri,"provider/folder","Destination","vnd.android.document/directory",0,1,true,false,false,false,!readOnly);
            if(uri.equals("source")||uri.equals("alias"))return new Info(uri,"provider/source","original.txt","text/plain",unknownSize?-1:source.length,
                    unknownTime?0:metadataChange&&created?2:1,directory,!directory&&!virtual,true,true,false);
            if(uri.equals("existing"))return regular(uri,"provider/existing","unrelated.txt",3,1);
            if(uri.equals("new"))return regular(uri,replacedAfterVerification&&sourceReads>1?"provider/replaced":"provider/new",renamedDestination?"silently changed.txt":"copy.txt",destination==null?0:destination.length+(badDestinationSize?1:0),1);
            throw new IOException("No such document");
        }
        @Override public List<Info> children(String folder) throws Exception {
            if(incomplete)throw new IOException("Incomplete destination listing");
            List<Info> result=new ArrayList<>(extra.values());
            if(conflict)result.add(regular("old","provider/old","COPY.TXT",1,1));
            if(aliasExisting)result.add(info("existing"));
            if(created&&!aliasSource&&!aliasExisting)result.add(info("new"));
            if(created&&concurrentConflict)result.add(regular("raced","provider/raced","copy.txt",1,1));
            return result;
        }
        @Override public String create(String folder,String mime,String name) throws Exception {
            created=true;if(createThrows)throw new IOException("Disconnected after creation");
            return aliasSource?"alias":aliasExisting?"existing":"new";
        }
        @Override public InputStream read(String uri) throws Exception {
            if(nullRead)return null;
            boolean original=uri.equals("source");
            if(original)sourceReads++;else destReads++;
            if(!original&&cancelOnVerify!=null)cancelOnVerify.cancel();
            if(!original&&mutateSource)source=bytes("modified bytes");
            byte[] content=original?source:destination;
            if(original&&sourceReads==1&&sourceShrink)content=Arrays.copyOf(source,source.length-1);
            if(original&&sourceReads==1&&sourceGrow)content=Arrays.copyOf(source,source.length+1);
            if(!original&&corruptDestination){content=content.clone();content[0]^=1;}
            return new ByteArrayInputStream(content){@Override public void close() throws IOException {
                if(original)readClosed=true;
                if(original&&readCloseThrows||!original&&verifyCloseThrows)throw new IOException("Read close failed");super.close();
            }};
        }
        @Override public OutputStream write(String uri) throws Exception {
            wrote=true;if(nullWrite)return null;
            return new ByteArrayOutputStream(){
                @Override public void write(byte[] buffer,int offset,int length){
                    if(writeThrows)throw new IllegalStateException("Write failed");super.write(buffer,offset,length);if(cancelOnWrite!=null)cancelOnWrite.cancel();
                }
                @Override public void flush() throws IOException {if(flushThrows)throw new IOException("Flush failed");}
                @Override public void close() throws IOException {
                    writeClosed=true;destination=toByteArray();if(writeCloseThrows)throw new IOException("Write close failed");super.close();
                }
            };
        }
        @Override public boolean delete(String uri) throws Exception {
            check(readClosed&&writeClosed,"streams closed before deletion");check(destReads>0&&sourceReads>1,"destination and source re-read before deletion");
            if(deleteFalse)return false;deleted=true;if(deleteThrows)throw new IOException("Provider disconnected after delete");return true;
        }
        String run(boolean cut){return FilesTransfer.run(this,"source","folder","copy.txt",cut,new Job());}
    }
    public static void main(String[] args) throws Exception {
        Store store=new Store();String result=store.run(false);
        check(result.startsWith("Copied"),"copy success reported");check(Arrays.equals(store.source,store.destination),"copy preserves exact bytes");
        check(!store.deleted&&store.sourceReads==1&&store.destReads==0,"copy retains source without claiming cut");
        store=new Store();result=store.run(true);check(result.startsWith("Moved")&&store.deleted,"verified cut deletes source once");
        check(store.sourceReads==2&&store.destReads==1,"cut verifies closed destination and unchanged source bytes");
        store=new Store();store.conflict=true;result=store.run(true);check(!store.created&&!store.deleted&&result.contains("already exists"),"case insensitive conflict refused before create");
        store=new Store();store.incomplete=true;store.run(true);check(!store.created&&!store.deleted,"incomplete provider listing refuses transfer");
        store=new Store();result=FilesTransfer.run(store,"source","source","copy.txt",true,new Job());
        check(!store.created&&!store.deleted&&result.contains("same document"),"source/destination identity match refused");
        store=new Store();store.aliasSource=true;result=store.run(true);check(!store.wrote&&!store.deleted&&result.contains("existing document"),"source alias identity never opened for writing");
        store=new Store();store.aliasExisting=true;store.run(true);check(!store.wrote&&!store.deleted,"preexisting destination identity never opened for writing");
        store=new Store();store.concurrentConflict=true;store.run(true);check(!store.wrote&&!store.deleted,"concurrent name conflict refused before write");
        store=new Store();store.renamedDestination=true;store.run(true);check(!store.wrote&&!store.deleted,"provider silent rename refused");
        store=new Store();store.directory=true;result=store.run(true);check(!store.created&&result.contains("unsupported"),"directory copy explicitly unsupported");
        store=new Store();store.virtual=true;store.run(true);check(!store.created,"virtual or partial source refused");
        store=new Store();store.readOnly=true;store.run(true);check(!store.created,"read only destination refused");
        store=new Store();store.unknownSize=true;result=store.run(true);check(!store.deleted&&result.contains("Source kept"),"unknown source size prevents deletion");
        store=new Store();store.unknownTime=true;store.run(true);check(!store.deleted,"unknown source timestamp prevents deletion");
        store=new Store();store.createThrows=true;result=store.run(true);check(!store.deleted&&result.contains("may have created"),"unconfirmed creation preserves source and warns of partial destination");
        store=new Store();store.writeThrows=true;result=store.run(true);check(!store.deleted&&result.contains("partial"),"write failure preserves source and warns of partial");
        store=new Store();store.flushThrows=true;store.run(true);check(!store.deleted,"flush failure prevents deletion");
        store=new Store();store.writeCloseThrows=true;store.run(true);check(!store.deleted,"destination close failure prevents deletion");
        store=new Store();store.readCloseThrows=true;store.run(true);check(!store.deleted,"source close failure prevents deletion");
        store=new Store();store.verifyCloseThrows=true;store.run(true);check(!store.deleted,"verification close failure prevents deletion");
        store=new Store();store.corruptDestination=true;result=store.run(true);check(!store.deleted&&result.contains("verification failed"),"equal-size destination corruption caught by SHA-256");
        store=new Store();store.badDestinationSize=true;store.run(true);check(!store.deleted,"uncertain destination size prevents source deletion");
        store=new Store();store.replacedAfterVerification=true;result=store.run(true);
        check(!store.deleted&&result.contains("Destination changed"),"destination replaced during final verification");
        store=new Store();store.mutateSource=true;result=store.run(true);check(!store.deleted&&result.contains("Source bytes changed"),"same-size same-timestamp source mutation caught by source readback");
        store=new Store();store.metadataChange=true;store.run(true);check(!store.deleted,"changed source metadata prevents deletion");
        store=new Store();store.sourceShrink=true;store.run(true);check(!store.deleted,"short source read prevents deletion");
        store=new Store();store.sourceGrow=true;store.run(true);check(!store.deleted,"source growth prevents deletion");
        store=new Store();store.nullRead=true;store.run(true);check(!store.created&&!store.deleted,"null source stream prevents destination creation");
        store=new Store();store.nullWrite=true;store.run(true);check(!store.deleted,"null destination stream preserves source");
        store=new Store();store.deleteFalse=true;result=store.run(true);check(!store.deleted&&result.contains("not confirmed"),"false provider delete never claims move");
        store=new Store();store.deleteThrows=true;result=store.run(true);check(result.contains("uncertain"),"exception after delete warns uncertain source state");
        Job job=new Job();job.cancel();store=new Store();result=FilesTransfer.run(store,"source","folder","copy.txt",true,job);
        check(!store.created&&!store.deleted,"cancel before start creates nothing");
        job=new Job();store=new Store();store.cancelOnWrite=job;result=FilesTransfer.run(store,"source","folder","copy.txt",true,job);
        check(!store.deleted&&result.contains("partial"),"cancel during copy keeps source and reports possible partial file");
        job=new Job();store=new Store();store.cancelOnVerify=job;result=FilesTransfer.run(store,"source","folder","copy.txt",true,job);
        check(!store.deleted&&result.contains("Source kept"),"cancellation during closed-destination verification preserves source");
        job=new Job();check(job.beginDelete(),"deletion gate can be entered");check(!job.cancel()&&!job.cancelled,"cancellation refused after irreversible deletion begins");
        check(!job.beginDelete(),"deletion gate cannot be entered twice");
        job=new Job();check(job.cancel()&&!job.beginDelete(),"accepted cancellation prevents deletion gate");
        for(String bad:new String[]{""," "," name","name ",".","..","a/b","a\\b","a\u0000b","a\nb"}) {
            boolean refused=false;try{FilesTransfer.validName(bad);}catch(IOException expected){refused=true;}check(refused,"invalid name refused");
        }
        check(FilesTransfer.validName("My file.txt").equals("My file.txt"),"ordinary filename accepted");
        System.out.println("PASS "+checks+" file-transfer integrity checks");
    }
}
