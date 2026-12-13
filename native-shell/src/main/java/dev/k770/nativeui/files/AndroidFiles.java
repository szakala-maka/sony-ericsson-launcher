package dev.k770.nativeui.files;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import dev.k770.nativeui.files.FilesTransfer.Info;

/** Routes each handle independently so a verified transfer may cross SAF and mounted storage. */
final class AndroidFiles implements FilesTransfer.Store, Closeable {
    private final Context context;
    private final SafFiles saf;
    private LocalFiles local;
    private FilesTransfer.RowCheck rowCheck;
    void limitListings(FilesTransfer.RowCheck check){rowCheck=check;}
    AndroidFiles(Context context,CancellationSignal signal){
        this.context=context;saf=new SafFiles(context.getContentResolver(),signal);
    }
    static boolean direct(String value){return value!=null&&value.startsWith("/");}
    static boolean permitted(Context context,boolean write){
        try {
            if(Build.VERSION.SDK_INT>=30)return Environment.isExternalStorageManager();
            if(Build.VERSION.SDK_INT==29&&!Environment.isExternalStorageLegacy())return false;
            return context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED
                    &&(!write||context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED);
        }catch(SecurityException denied){return false;}
    }
    static void require(Context context,boolean write) throws IOException {
        if(!permitted(context,write))throw new IOException("Storage access unavailable. Go back to File manager and select All files access or Choose folder.");
    }
    static List<LocalFiles.Root> roots(Context context) throws IOException {
        require(context,false);
        StorageManager manager=context.getSystemService(StorageManager.class);
        Map<String,LocalFiles.Root> result=new LinkedHashMap<>();
        boolean write=permitted(context,true);
        if(Build.VERSION.SDK_INT>=30){
            for(StorageVolume volume:manager.getStorageVolumes()){
                addRoot(result,volume.getDirectory(),volume.getDescription(context),volume.getState(),write,volume.isPrimary());
            }
        }else{
            // Before API 30 StorageVolume has no public directory getter. Only strip
            // the exact platform app-directory suffix, never guess a storage prefix.
            File primary=Environment.getExternalStorageDirectory();
            addRoot(result,primary,"Phone memory",Environment.getExternalStorageState(),write,true);
            for(File dir:context.getExternalFilesDirs(null)){
                if(dir==null)continue;
                StorageVolume volume=manager.getStorageVolume(dir);
                if(volume==null||volume.isPrimary())continue;
                File root=dir;
                for(String part:new String[]{"files",context.getPackageName(),"data","Android"}){
                    if(root==null||!part.equals(root.getName())){root=null;break;}
                    root=root.getParentFile();
                }
                addRoot(result,root,volume.getDescription(context),volume.getState(),write,volume.isPrimary());
            }
        }
        return new ArrayList<>(result.values());
    }
    private static void addRoot(Map<String,LocalFiles.Root> result,File dir,String label,String state,boolean write,boolean primary){
        if(dir==null||!(Environment.MEDIA_MOUNTED.equals(state)||Environment.MEDIA_MOUNTED_READ_ONLY.equals(state)))return;
        try{
            boolean writable=write&&Environment.MEDIA_MOUNTED.equals(state)&&dir.canWrite();
            LocalFiles.Root root=new LocalFiles.Root(dir,label+(writable?"":" (read-only)"),writable,primary);
            result.put(root.path.toString(),root);
        }catch(IOException|SecurityException unavailable){/* A volume can disappear during enumeration. */}
    }
    private LocalFiles local() throws IOException {
        if(local==null)local=new LocalFiles(roots(context),write->{
            if(saf.cancellation!=null)saf.cancellation.throwIfCanceled();
            require(context,write);
        });
        return local;
    }
    private FilesTransfer.Store store(String value) throws IOException {
        if(direct(value))return local();
        if(value==null||!"content".equals(Uri.parse(value).getScheme()))throw new IOException("Invalid document address.");
        return saf;
    }
    @Override public Info info(String value) throws Exception{return store(value).info(value);}
    @Override public List<Info> children(String folder) throws Exception{
        FilesTransfer.Store source=store(folder);
        return source==saf?saf.children(folder,rowCheck):local().children(folder,rowCheck);
    }
    @Override public String create(String folder,String mime,String name) throws Exception{return store(folder).create(folder,mime,name);}
    @Override public OutputStream write(String value) throws Exception{return store(value).write(value);}
    @Override public InputStream read(String value) throws Exception{return store(value).read(value);}
    @Override public boolean delete(String value) throws Exception{return store(value).delete(value);}
    String rename(String value,String name) throws Exception {
        if(direct(value))return local().rename(value,name);
        Uri original=Uri.parse(value),changed=DocumentsContract.renameDocument(saf.resolver,original,name);
        if(changed==null||!original.getAuthority().equals(changed.getAuthority()))
            throw new IOException("Provider did not confirm rename. Inspect the folder.");
        return changed.toString();
    }
    @Override public void close() throws IOException {if(local!=null)local.close();}
}
