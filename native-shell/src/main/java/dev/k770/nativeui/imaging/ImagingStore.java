package dev.k770.nativeui.imaging;

import android.content.*;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Publishes a new image only; never opens an original image for writing. */
final class ImagingStore {
    interface Writer{void write(OutputStream output)throws IOException;}
    static Uri save(Context context,String prefix,Writer writer)throws IOException{
        ContentResolver resolver=context.getContentResolver();ContentValues values=new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME,prefix+new SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.ROOT).format(new Date())+".jpg");
        values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        if(Build.VERSION.SDK_INT>=29){values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Pictures/Sony Ericsson");values.put(MediaStore.MediaColumns.IS_PENDING,1);}
        Uri uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException("Image store unavailable");
        boolean success=false;
        try{
            try(OutputStream output=resolver.openOutputStream(uri,"w")){if(output==null)throw new IOException("Cannot create image");writer.write(output);}
            if(Build.VERSION.SDK_INT>=29){ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);if(resolver.update(uri,ready,null,null)<1)throw new IOException("Cannot publish image");}
            success=true;return uri;
        }finally{if(!success)try{resolver.delete(uri,null,null);}catch(RuntimeException ignored){}}
    }
}
