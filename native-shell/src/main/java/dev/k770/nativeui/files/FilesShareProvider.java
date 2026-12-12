package dev.k770.nativeui.files;

import android.content.*;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.system.*;
import java.io.*;
import java.util.*;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Read-only, exact URI grants. An incoming URI never supplies a filesystem path. */
public final class FilesShareProvider extends ContentProvider {
    private static final Map<Uri,Info> grants=new LinkedHashMap<>();
    static Uri grant(Context context,Info item){
        Uri uri=new Uri.Builder().scheme("content").authority(context.getPackageName()+".files.share")
                .appendPath(UUID.randomUUID().toString()).appendPath(item.name).build();
        synchronized(grants){
            if(grants.size()>=64)grants.remove(grants.keySet().iterator().next());
            grants.put(uri,item);
        }
        return uri;
    }
    private Info lookup(Uri uri){
        synchronized(grants){return grants.get(uri);}
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){Info item=lookup(uri);return item==null?null:item.mime;}
    @Override public Cursor query(Uri uri,String[] columns,String selection,String[] args,String order){
        Info item=lookup(uri);
        if(columns==null)columns=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(columns);
        if(item!=null){
            MatrixCursor.RowBuilder row=cursor.newRow();
            for(String key:columns)row.add(OpenableColumns.DISPLAY_NAME.equals(key)?item.name:
                    OpenableColumns.SIZE.equals(key)?item.size:null);
        }
        return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        Info item=lookup(uri);
        if(!"r".equals(mode)||item==null)throw new FileNotFoundException("No read grant.");
        try(AndroidFiles files=new AndroidFiles(getContext(),null)){
            if(!item.sameVersion(files.info(item.uri)))throw new IOException("File changed.");
            StructStat expected=Os.lstat(item.uri);
            FileDescriptor fd=Os.open(item.uri,OsConstants.O_RDONLY|OsConstants.O_NOFOLLOW|OsConstants.O_NONBLOCK,0);
            try {
                StructStat actual=Os.fstat(fd);
                if(!OsConstants.S_ISREG(actual.st_mode)||actual.st_dev!=expected.st_dev||actual.st_ino!=expected.st_ino
                        ||!item.sameVersion(files.info(item.uri)))throw new IOException("File changed.");
                return ParcelFileDescriptor.dup(fd);
            }finally{Os.close(fd);}
        }catch(Exception unavailable){throw new FileNotFoundException("Shared file unavailable. Send it again.");}
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
