package dev.k770.nativeui.mms;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Non-exported URI-grant-only transport; tokenized exact path, one write, capped reliable pipe. */
public final class MmsTransferProvider extends ContentProvider {
    private static final Object TRANSFERS=new Object();
    private static final ExecutorService WRITES=Executors.newFixedThreadPool(1,r->{Thread t=new Thread(r,"sony-mms-pipe");t.setDaemon(true);return t;});
    public static Uri uri(Context c,String token,String kind){return new Uri.Builder().scheme("content").authority(c.getPackageName()+".mms.transfer").appendPath(token).appendPath(kind).build();}
    public static File file(Context c,String token,String kind)throws IOException{if(!MmsMessage.validId(token)||!(kind.equals("request")||kind.equals("response")||kind.equals("ready")||kind.equals("claimed")||kind.equals("error")))throw new IOException("Invalid MMS transport path");File dir=new File(c.getFilesDir(),"mms-transfer");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("MMS transport unavailable");return new File(dir,token+"."+kind);}
    private String[] check(Uri uri)throws FileNotFoundException{List<String> segments=uri.getPathSegments();if(!"content".equals(uri.getScheme())||!(getContext().getPackageName()+".mms.transfer").equals(uri.getAuthority())||uri.getQuery()!=null||uri.getFragment()!=null||segments.size()!=2||!uri.equals(uri(getContext(),segments.get(0),segments.get(1)))||!MmsMessage.validId(segments.get(0))||!(segments.get(1).equals("request")||segments.get(1).equals("response")))throw new FileNotFoundException("Invalid MMS transport URI");return new String[]{segments.get(0),segments.get(1)};}
    private boolean active(String token,boolean incoming)throws IOException{for(MmsMessage m:MmsBackend.store(getContext()).list())if(m.pending&&m.token.equals(token)&&m.incoming==incoming)return true;return false;}
    @Override public boolean onCreate(){return true;}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        String[] parts=check(uri);String token=parts[0],kind=parts[1];try{synchronized(TRANSFERS){
            if(kind.equals("request")&&mode.equals("r")&&active(token,false)){File f=file(getContext(),token,kind);if(f.length()>MmsMessage.MAX_BYTES)throw new IOException("Transport size limit");return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}
            if(!kind.equals("response")||!(mode.equals("w")||mode.equals("wt"))||!active(token,true)||!file(getContext(),token,"claimed").createNewFile())throw new IOException("Inactive MMS transport grant");
            ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createReliablePipe();
            WRITES.execute(()->{
                try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(pipe[0])){
                    byte[] bytes=MmsStore.bounded(in,MmsMessage.MAX_BYTES);
                    synchronized(TRANSFERS){
                        // Revocation can race the end of a write. Never recreate revoked files.
                        if(!file(getContext(),token,"claimed").exists()||!active(token,true))return;
                        MmsStore.atomic(file(getContext(),token,"response"),bytes);
                        MmsStore.atomic(file(getContext(),token,"ready"),new byte[]{1});
                    }
                }catch(IOException bad){
                    synchronized(TRANSFERS){
                        try{if(file(getContext(),token,"claimed").exists())MmsStore.atomic(file(getContext(),token,"error"),new byte[]{1});}
                        catch(IOException ignored){}
                    }
                }
            });
            return pipe[1];
        }}catch(IOException|RuntimeException bad){throw new FileNotFoundException("MMS transport access refused");}
    }
    public static void revoke(Context c,String token){
        if(!MmsMessage.validId(token))return;
        for(String kind:new String[]{"request","response"}){
            try{c.revokeUriPermission(uri(c,token,kind),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}
            catch(SecurityException ignored){}
        }
        synchronized(TRANSFERS){
            for(String kind:new String[]{"claimed","request","response","ready","error"}){
                try{java.nio.file.Files.deleteIfExists(file(c,token,kind).toPath());}catch(IOException ignored){}
            }
        }
    }
    @Override public String getType(Uri uri){try{check(uri);return "application/vnd.wap.mms-message";}catch(FileNotFoundException bad){return null;}}
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){return null;}
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException();}
}
