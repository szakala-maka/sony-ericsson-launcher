package dev.k770.nativeui.videodj;

import android.content.Context;
import android.net.Uri;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;

/** Private bounded input copies and user-created outputs. Never writes to input URIs. */
public final class VideoDjStore {
    public static final long MAX_INPUT_BYTES=64L*1024*1024,MAX_MEDIA_BYTES=192L*1024*1024;
    public final File root,media,outputs;
    private final Context context;
    public interface Cancellation {void check()throws IOException;}
    public VideoDjStore(Context context)throws IOException{this(context,"videodj");}
    /** Isolated namespaces support device checks without touching a person's working video. */
    public VideoDjStore(Context context,String namespace)throws IOException{
        if(namespace==null||!namespace.matches("videodj(?:-test-[a-f0-9]{32})?"))throw new IOException("Invalid VideoDJ workspace");
        this.context=context.getApplicationContext();root=new File(context.getFilesDir(),namespace);media=new File(root,"media");outputs=new File(root,"outputs");
        if(!media.isDirectory()&&!media.mkdirs()||!outputs.isDirectory()&&!outputs.mkdirs())throw new IOException("VideoDJ storage is unavailable");
    }
    public File source(String token)throws IOException{if(!VideoDjTimeline.validSource(token))throw new IOException("Invalid media reference");File f=new File(media,token);if(!f.isFile())throw new IOException("A source picture or video is missing");return f;}
    public VideoDjTimeline.Clip importMedia(Uri uri,boolean video,Cancellation cancel)throws IOException{
        if(uri==null||!("content".equals(uri.getScheme())))throw new IOException("Select a document using the file picker");
        long total=0;File[] existing=media.listFiles();if(existing!=null)for(File f:existing)total+=f.length();
        String token=UUID.randomUUID().toString().replace("-","")+(video?".vid":".pic");File file=new File(media,token);boolean good=false;
        try{
            try(InputStream in=context.getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(file)){
                if(in==null)throw new IOException("Cannot read selected document");byte[] buffer=new byte[32768];long bytes=0;int n;
                while((n=in.read(buffer))!=-1){cancel.check();bytes+=n;if(bytes>MAX_INPUT_BYTES||bytes+total>MAX_MEDIA_BYTES)throw new IOException("VideoDJ input storage limit reached");out.write(buffer,0,n);}if(bytes==0)throw new IOException("Selected document is empty");out.getFD().sync();
            }
            cancel.check();VideoDjTimeline.Clip clip;
            if(video){
                MediaMetadataRetriever r=new MediaMetadataRetriever();try{
                    r.setDataSource(file.getAbsolutePath());long ms=number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                    long w=number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)),h=number(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    if(w<1||h<1||w*h>1920L*1080||ms<1||ms>300000)throw new IOException("Use a video up to 1920x1080 and five minutes");
                    Bitmap frame=r.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST);if(frame==null)throw new IOException("This device cannot decode the selected video");frame.recycle();
                    clip=VideoDjTimeline.Clip.video(token,ms*1000);
                }catch(RuntimeException ex){throw new IOException("This device cannot decode the selected video",ex);}finally{try{r.release();}catch(Exception ignored){}}
            }else{
                BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(file.getAbsolutePath(),options);
                if(options.outWidth<1||options.outHeight<1||options.outWidth>16384||options.outHeight>16384)throw new IOException("Unsupported picture dimensions");
                options.inSampleSize=1;while(options.outWidth/options.inSampleSize>512||options.outHeight/options.inSampleSize>512)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;Bitmap image=BitmapFactory.decodeFile(file.getAbsolutePath(),options);if(image==null)throw new IOException("This device cannot decode the selected picture");image.recycle();clip=VideoDjTimeline.Clip.picture(token);
            }
            cancel.check();good=true;return clip;
        }finally{if(!good)file.delete();}
    }
    private static long number(String value)throws IOException{try{return Long.parseLong(value);}catch(Exception ex){throw new IOException("Missing media metadata",ex);}}
    public void recover(VideoDjTimeline timeline)throws IOException{
        AtomicFile file=new AtomicFile(new File(root,"working.vdjn"));FileOutputStream out=null;
        try{out=file.startWrite();out.write(VideoDjProjectCodec.encode(timeline));file.finishWrite(out);}catch(IOException ex){if(out!=null)file.failWrite(out);throw ex;}
    }
    public VideoDjTimeline recovery()throws IOException{
        AtomicFile file=new AtomicFile(new File(root,"working.vdjn"));if(!file.getBaseFile().exists())return new VideoDjTimeline();
        byte[] bytes;try(InputStream in=file.openRead();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>128*1024)throw new IOException("Native project is too large");out.write(b,0,n);}bytes=out.toByteArray();}VideoDjTimeline timeline=VideoDjProjectCodec.decode(bytes);for(VideoDjTimeline.Clip c:timeline.clips()){if(!c.source.isEmpty())source(c.source);if(!c.backgroundPicture.isEmpty())source(c.backgroundPicture);}return timeline;
    }
    public static boolean validName(String name){return name!=null&&name.length()>=1&&name.length()<=48&&!name.trim().isEmpty()&&!name.endsWith(".")&&!name.endsWith(" ")&&!name.matches(".*[\\x00-\\x1f\\\\/:*?\"<>|].*")&&!name.equals(".")&&!name.equals("..");}
    public File output(String name)throws IOException{if(!validName(name))throw new IOException("Filename contains illegal characters");return new File(outputs,name+".mp4");}
    public List<File> saved(){File[] files=outputs.listFiles((dir,name)->name.endsWith(".mp4"));if(files==null)return Collections.emptyList();Arrays.sort(files,Comparator.comparing(File::getName));return Arrays.asList(files);}
    /** Copies only a user-created output into a fresh empty SAF document; never truncates an existing one. */
    public void copyOutput(File owned,Uri uri,Cancellation cancel)throws IOException{
        if(uri==null||!"content".equals(uri.getScheme())||!owned.getCanonicalFile().getParentFile().equals(outputs.getCanonicalFile())||!owned.isFile())throw new IOException("Invalid export destination");
        boolean written=false;
        try(android.os.ParcelFileDescriptor fd=context.getContentResolver().openFileDescriptor(uri,"rw")){
            if(fd==null)throw new IOException("Cannot open destination");if(fd.getStatSize()!=0)throw new IOException("Choose a new empty document; existing files are not replaced");
            try(FileOutputStream out=new FileOutputStream(fd.getFileDescriptor());FileInputStream in=new FileInputStream(owned)){
                byte[] buffer=new byte[32768];int n;written=true;while((n=in.read(buffer))!=-1){cancel.check();out.write(buffer,0,n);}out.getFD().sync();
            }
        }catch(IOException|RuntimeException ex){if(written)try{android.provider.DocumentsContract.deleteDocument(context.getContentResolver(),uri);}catch(Exception ignored){}throw new IOException("Export copy failed: "+ex.getMessage(),ex);}
    }
}
