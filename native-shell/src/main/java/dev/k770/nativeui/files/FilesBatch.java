package dev.k770.nativeui.files;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import dev.k770.nativeui.files.FilesTransfer.Info;
import dev.k770.nativeui.files.FilesTransfer.Job;
import dev.k770.nativeui.files.FilesTransfer.Store;

/** Worker-only operations on an ordered selection of regular files. No recursive actions or rollback. */
final class FilesBatch {
    static final int MAX=32;
    private FilesBatch() {}

    static void validate(Store store,List<Info> rows,boolean deleting) throws Exception {
        validate(store,rows,deleting,null);
    }

    private static boolean missing(String value) {return value==null||value.trim().isEmpty();}

    private static void checkSource(Store store,Info row,boolean deleting) throws Exception {
        Info now=store.info(row.uri);
        if(now==null||now.directory||!row.uri.equals(now.uri)||!row.sameVersion(now))
            throw new IOException("Selected file changed. Refresh and select it again.");
        if(deleting&&(!row.deletable||!now.deletable))throw new IOException("A selected file cannot be deleted.");
    }

    private static Set<String> validate(Store store,List<Info> rows,boolean deleting,Job job) throws Exception {
        if(rows==null||rows.isEmpty()||rows.size()>MAX)throw new IOException("Select 1 to "+MAX+" files.");
        Set<String> uris=new HashSet<>(),identities=new HashSet<>();
        for(Info row:rows) {
            if(job!=null)job.check();
            if(row==null||!row.regular||row.directory||missing(row.uri)||missing(row.identity)||missing(row.name)||missing(row.mime))
                throw new IOException("Select regular files with complete identities and names.");
            if(!uris.add(row.uri)||!identities.add(row.identity))throw new IOException("The same file was selected twice.");
            checkSource(store,row,deleting);
        }
        return identities;
    }

    private static String checkDestination(Store store,List<Info> rows,String folder,boolean move,
                                           Set<String> reserved,Job job) throws Exception {
        Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(Info row:rows) {
            if(!names.add(FilesTransfer.validName(row.name)))throw new IOException("Selected files have conflicting names.");
            if(move&&(row.size<0||row.modified<=0))throw new IOException("Cannot verify a selected file for moving. Use Copy.");
        }
        job.check();
        Info parent=store.info(folder);
        if(parent==null||!folder.equals(parent.uri)||missing(parent.identity)||!parent.directory||!parent.creatable)
            throw new IOException("Destination is unavailable or cannot create files.");
        if(reserved.contains(parent.identity))throw new IOException("Source and destination are the same document.");
        job.check();
        List<Info> existing=store.children(folder);
        if(existing==null)throw new IOException("Destination listing unavailable.");
        for(Info child:existing) {
            job.check();
            if(child==null||missing(child.identity)||missing(child.name))throw new IOException("Incomplete destination listing.");
            if(names.contains(child.name))throw new IOException("A selected name already exists in the destination.");
            reserved.add(child.identity);
        }
        return parent.identity;
    }

    private static void delete(Store store,Info row,Job job) throws Exception {
        checkSource(store,row,true);
        job.phase="Deleting "+row.name;
        if(!job.beginDelete())throw new IOException("Deletion cancelled.");
        boolean confirmed;
        try {confirmed=store.delete(row.uri);}
        catch(Exception error) {throw new IOException("Deletion is uncertain. Inspect the folder before retrying.",error);}
        if(!confirmed)throw new IOException("Deletion was not confirmed. Inspect the folder before retrying.");
    }

    static String run(Store store,List<Info> rows,String destination,boolean move,Job job) {
        boolean deleting=destination==null;
        String verb=deleting?"Deleted":move?"Moved":"Copied";
        int done=0,total=0;
        try {
            total=rows==null?0:rows.size();
            if(total<1||total>MAX)throw new IOException("Select 1 to "+MAX+" files.");
            List<Info> selection=new ArrayList<>(rows);
            job.check();
            Set<String> reserved=validate(store,selection,deleting||move,job);
            String folderIdentity=deleting?null:checkDestination(store,selection,destination,move,reserved,job);
            for(Info row:selection) {
                job.startBatchItem(done+1<total);
                if(deleting)delete(store,row,job);
                else {
                    FilesTransfer.Result result=FilesTransfer.run(store,row.uri,destination,row.name,move,job,row,folderIdentity,reserved);
                    if(!result.completed)return verb+" "+done+" of "+total+". Stopped. "+result.message;
                }
                done++;
                job.finishBatchItem();
            }
            return verb+" "+done+" of "+total+".";
        } catch(Exception error) {
            String reason=error.getMessage()==null?error.getClass().getSimpleName():error.getMessage();
            return verb+" "+done+" of "+total+". Stopped. "+reason;
        }
    }
}
