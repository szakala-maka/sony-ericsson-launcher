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
    /** Re-resolve the exact identity. Never search by title, _data, or redirect outside our provider. */
    static MediaItem audio(Context context,TrackRef ref)throws IOException{
        if(!TrackRef.supported(ref.uri))throw new IOException("Unsupported audio source");
        Uri uri=Uri.parse(ref.uri);
        if("file".equals(uri.getScheme())){
            File root=new File(context.getFilesDir(),"recordings").getCanonicalFile();
            File file=new File(uri.getPath()).getCanonicalFile();
            if(!root.equals(file.getParentFile())||!file.getName().endsWith(".m4a")||!file.isFile()||!file.canRead())throw new IOException("Recording missing or unreadable");
            return new MediaItem(uri,file.getName(),"Sound recorder","Recordings",ref.duration,0);
        }
        try(Cursor row=context.getContentResolver().query(uri,new String[]{"_id","title","artist","album","duration"},null,null,null)){
            if(row==null||!row.moveToFirst())throw new IOException("Track missing from media library");
            String id=uri.getLastPathSegment();if(id==null||row.getLong(0)!=Long.parseLong(id))throw new IOException("Media identity changed");
            try(AssetFileDescriptor opened=context.getContentResolver().openAssetFileDescriptor(uri,"r")){
                if(opened==null)throw new IOException("Track unreadable");
            }
            return new MediaItem(uri,row.getString(1),row.getString(2),row.getString(3),row.getLong(4),0);
        }catch(RuntimeException unavailable){throw new IOException("Track missing or unreadable",unavailable);}
    }
    static List<MediaItem> query(ContentResolver resolver,int kind){
        Uri base=kind==AUDIO?MediaStore.Audio.Media.EXTERNAL_CONTENT_URI:kind==IMAGES?
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        String[] columns=kind==AUDIO?new String[]{"_id","title","artist","album","duration"}:
            kind==IMAGES?new String[]{"_id",MediaStore.MediaColumns.DISPLAY_NAME,"orientation"}:new String[]{"_id",MediaStore.MediaColumns.DISPLAY_NAME,"duration"};
        List<MediaItem> rows=new ArrayList<>();
        String sort=kind==IMAGES?"date_added DESC, _id DESC":kind==AUDIO?"title COLLATE NOCASE ASC, _id ASC":MediaStore.MediaColumns.DISPLAY_NAME+" COLLATE NOCASE ASC, _id ASC";
        try(Cursor c=resolver.query(base,columns,null,null,sort)){
            if(c!=null)while(c.moveToNext())rows.add(new MediaItem(ContentUris.withAppendedId(base,c.getLong(0)),c.getString(1),
                kind==AUDIO?c.getString(2):null,kind==AUDIO?c.getString(3):null,
                kind==AUDIO?c.getLong(4):kind==VIDEO?c.getLong(2):0,kind==IMAGES?c.getInt(2):0));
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
        MediaMetadataRetriever metadata=new MediaMetadataRetriever();
        try{
            metadata.setDataSource(context,item.uri);byte[] bytes=metadata.getEmbeddedPicture();
            if(bytes==null||bytes.length>8*1024*1024)return null;
            BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);options.inSampleSize=sample(options.outWidth,options.outHeight,160);options.inJustDecodeBounds=false;
            Bitmap value=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(value!=null)value.setDensity(Bitmap.DENSITY_NONE);return value;
        }catch(RuntimeException unavailable){return null;}finally{try{metadata.release();}catch(IOException|RuntimeException ignored){}}
    }
    private MediaLibrary(){}
}
