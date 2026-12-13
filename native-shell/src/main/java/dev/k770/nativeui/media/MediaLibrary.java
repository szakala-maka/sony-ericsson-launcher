package dev.k770.nativeui.media;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.InputStream;
import java.io.File;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import java.util.ArrayList;
import java.util.List;

/** Blocking provider and decoding operations. All callers must use a worker. */
final class MediaLibrary {
    static final int AUDIO=0,IMAGES=1,VIDEO=2;
    private static final String[] AUDIO_COLUMNS={"_id","title","artist","album","duration","_size","date_added","_display_name"};
    private static MediaItem audioRow(Uri uri,Cursor c){
        String name=c.getString(7);
        String format=name!=null&&name.lastIndexOf('.')>0?name.substring(name.lastIndexOf('.')+1):"";
        return new MediaItem(uri,c.getString(1),c.getString(2),c.getString(3),c.getLong(4),0,
                c.isNull(5)?-1:c.getLong(5),c.isNull(6)?-1:c.getLong(6)*1000L,format,"Android");
    }
    static MediaItem stock(int index){
        String[] ids={"wonderful","climb_message","drops_message"};
        String[] titles={"Wonderful alarm","Climb message","Drops message"};
        int[] duration={16254,2786,1579},size={67392,17779,10434};
        return new MediaItem(Uri.parse(TrackRef.STOCK+ids[index]),titles[index],"","",duration[index],0,
                size[index],-1,"m4a","Phone memory");
    }
    static MediaItem original(String uri){
        if(!TrackRef.stock(uri))throw new IllegalArgumentException("Invalid bundled track");
        return stock(uri.endsWith("wonderful")?0:uri.endsWith("climb_message")?1:2);
    }
    /** Re-resolve the exact identity. Never search by title, _data, or redirect outside our provider. */
    static MediaItem audio(Context context,TrackRef ref)throws IOException{
        if(!TrackRef.supported(ref.uri))throw new IOException("Unsupported audio source");
        if(TrackRef.stock(ref.uri))return original(ref.uri);
        Uri uri=Uri.parse(ref.uri);
        if("file".equals(uri.getScheme())){
            File root=new File(context.getFilesDir(),"recordings").getCanonicalFile();
            File file=new File(uri.getPath()).getCanonicalFile();
            if(!root.equals(file.getParentFile())||!file.getName().endsWith(".m4a")||!file.isFile()||!file.canRead())throw new IOException("Recording missing or unreadable");
            return new MediaItem(uri,file.getName(),"Sound recorder","Recordings",ref.duration,0);
        }
        try(Cursor row=context.getContentResolver().query(uri,AUDIO_COLUMNS,null,null,null)){
            if(row==null||!row.moveToFirst())throw new IOException("Track missing from media library");
            String id=uri.getLastPathSegment();if(id==null||row.getLong(0)!=Long.parseLong(id))throw new IOException("Media identity changed");
            try(AssetFileDescriptor opened=context.getContentResolver().openAssetFileDescriptor(uri,"r")){
                if(opened==null)throw new IOException("Track unreadable");
            }
            return audioRow(uri,row);
        }catch(RuntimeException unavailable){throw new IOException("Track missing or unreadable",unavailable);}
    }
    static List<MediaItem> query(ContentResolver resolver,int kind){
        Uri base=kind==AUDIO?MediaStore.Audio.Media.EXTERNAL_CONTENT_URI:kind==IMAGES?
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        String[] columns=kind==AUDIO?AUDIO_COLUMNS:
            kind==IMAGES?new String[]{"_id",MediaStore.MediaColumns.DISPLAY_NAME,"orientation"}:new String[]{"_id",MediaStore.MediaColumns.DISPLAY_NAME,"duration"};
        List<MediaItem> rows=new ArrayList<>();
        String sort=kind==IMAGES?"date_added DESC, _id DESC":kind==AUDIO?"title COLLATE NOCASE ASC, _id ASC":MediaStore.MediaColumns.DISPLAY_NAME+" COLLATE NOCASE ASC, _id ASC";
        try(Cursor c=resolver.query(base,columns,null,null,sort)){
            if(c!=null)while(c.moveToNext()){
                Uri uri=ContentUris.withAppendedId(base,c.getLong(0));
                rows.add(kind==AUDIO?audioRow(uri,c):new MediaItem(uri,c.getString(1),null,null,
                        kind==VIDEO?c.getLong(2):0,kind==IMAGES?c.getInt(2):0));
            }
        }return rows;
    }
    static int sample(int width,int height,int bound){
        if(width<=0||height<=0||width>100000||height>100000)throw new IllegalArgumentException("Invalid image dimensions");
        int sample=1;while(width/sample>bound*2||height/sample>bound*2)sample*=2;return sample;
    }
    static Bitmap image(ContentResolver resolver,MediaItem item,int bound)throws IOException{
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(item.uri)){if(in==null)throw new IOException("Image unavailable");BitmapFactory.decodeStream(in,null,options);}
        options.inSampleSize=sample(options.outWidth,options.outHeight,bound);options.inJustDecodeBounds=false;
        Bitmap value;
        try(InputStream in=resolver.openInputStream(item.uri)){value=BitmapFactory.decodeStream(in,null,options);}
        if(value==null)throw new IOException("Image format unavailable");
        if(item.orientation!=0){Matrix matrix=new Matrix();matrix.postRotate(item.orientation);Bitmap rotated=Bitmap.createBitmap(value,0,0,value.getWidth(),value.getHeight(),matrix,false);if(rotated!=value)value.recycle();value=rotated;}
        value.setDensity(Bitmap.DENSITY_NONE);return value;
    }
    static Bitmap art(android.content.Context context,MediaItem item){
        // Artwork is optional. A provider thumbnail avoids copying an entire APIC
        // frame into this process, especially for large audio files.
        try{
            if(android.os.Build.VERSION.SDK_INT>=29&&"content".equals(item.uri.getScheme())){
                try{
                    Bitmap thumb=context.getContentResolver().loadThumbnail(item.uri,new android.util.Size(160,160),null);
                    if(thumb!=null){thumb.setDensity(Bitmap.DENSITY_NONE);return thumb;}
                }catch(IOException|RuntimeException unavailable){/* Small local files can still use embedded art. */}
            }
            return embeddedArt(context,item);
        }catch(IOException|RuntimeException|OutOfMemoryError unavailable){return null;}
    }
    private static Bitmap embeddedArt(Context context,MediaItem item)throws IOException{
        // getEmbeddedPicture allocates before it returns. Check the actual descriptor
        // first, including its APK offset and length for a bundled track.
        try(AssetFileDescriptor file=context.getContentResolver().openAssetFileDescriptor(item.uri,"r")){
            if(file==null)return null;
            long length=file.getLength();
            if(length<=0||length>8*1024*1024)return null;
            MediaMetadataRetriever metadata=new MediaMetadataRetriever();
            try{
                metadata.setDataSource(file.getFileDescriptor(),file.getStartOffset(),length);
                return decodeArt(metadata.getEmbeddedPicture());
            }finally{metadata.release();}
        }
    }
    private static Bitmap decodeArt(byte[] bytes){
            if(bytes==null||bytes.length>8*1024*1024)return null;
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);options.inSampleSize=sample(options.outWidth,options.outHeight,160);options.inJustDecodeBounds=false;
            Bitmap value=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(value!=null)value.setDensity(Bitmap.DENSITY_NONE);return value;

    }
    private MediaLibrary(){}
}
