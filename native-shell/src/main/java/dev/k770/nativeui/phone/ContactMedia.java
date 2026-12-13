package dev.k770.nativeui.phone;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Looper;
import android.provider.ContactsContract.Contacts;
import android.provider.Settings;
import java.io.IOException;
import java.io.InputStream;

/** A transient preview for one saved contact. Never attach it to a draft or cache it. */
final class ContactMedia {
    private static final int EDGE=54, MAX_BYTES=256*1024, MAX_SIDE=1024;
    final Bitmap thumbnail;
    final String ringtone;

    private ContactMedia(Bitmap thumbnail,String ringtone){
        this.thumbnail=thumbnail;
        this.ringtone=ringtone;
    }

    private static Uri lookup(PhoneData.Contact contact){
        if(contact==null||contact.id<=0||contact.lookup==null||contact.lookup.trim().isEmpty())return null;
        return Contacts.getLookupUri(contact.id,contact.lookup);
    }

    private static final class Details {
        final long photoId;
        final String label;

        Details(ContentResolver resolver,Uri uri,PhoneData.Contact contact){
            String[] columns={Contacts._ID,Contacts.LOOKUP_KEY,Contacts.PHOTO_ID,Contacts.CUSTOM_RINGTONE};
            try(Cursor c=resolver.query(uri,columns,null,null,null)){
                if(c==null||!c.moveToFirst()||c.getLong(0)!=contact.id||!contact.lookup.equals(c.getString(1)))
                    throw new IllegalStateException("Contact changed");
                photoId=c.isNull(2)?0:c.getLong(2);
                String value=c.getString(3);
                if(value==null||Settings.System.DEFAULT_RINGTONE_URI.toString().equals(value))label="Android default";
                else label=value.isEmpty()?"Silent":"Custom";
                if(c.moveToNext())throw new IllegalStateException("Ambiguous contact");
            }
        }
    }

    /** Run via PhoneData.submit after checking READ_CONTACTS. */
    static ContactMedia read(ContentResolver resolver,PhoneData.Contact contact) throws Exception {
        if(Looper.myLooper()==Looper.getMainLooper())throw new IllegalStateException("Worker required");
        Uri uri=lookup(contact);
        if(uri==null)throw new IllegalStateException("Missing contact identity");
        Details before=new Details(resolver,uri,contact);
        if(before.photoId<=0)return new ContactMedia(null,before.label);
        Bitmap image=thumbnail(resolver,contact.id);
        // The thumbnail endpoint is keyed by numeric ID. Reject a concurrent merge or photo change.
        Details after=new Details(resolver,uri,contact);
        if(after.photoId!=before.photoId)throw new IllegalStateException("Contact photo changed");
        return new ContactMedia(image,after.label);
    }

    private static Bitmap thumbnail(ContentResolver resolver,long id){
        // Build only the local Contacts thumbnail endpoint, never follow a provider-supplied URI.
        Uri photo=Uri.withAppendedPath(Contacts.CONTENT_URI,id+"/"+Contacts.Photo.CONTENT_DIRECTORY);
        try(InputStream input=resolver.openInputStream(photo)){
            if(input==null)return null;
            byte[] data=new byte[MAX_BYTES];
            int size=0;
            while(size<data.length){
                int n=input.read(data,size,data.length-size);
                if(n<0)break;
                if(n==0)return null;
                size+=n;
            }
            if(size==0||(size==data.length&&input.read()!=-1))return null;
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,size,options);
            int side=Math.max(options.outWidth,options.outHeight);
            if(options.outWidth<=0||options.outHeight<=0||side>MAX_SIDE)return null;
            options.inJustDecodeBounds=false;
            options.inSampleSize=1;
            while(side/options.inSampleSize>=2*EDGE)options.inSampleSize*=2;
            Bitmap image=BitmapFactory.decodeByteArray(data,0,size,options);
            if(image==null)return null;
            int w=image.getWidth(),h=image.getHeight();
            if(Math.max(w,h)<=EDGE)return image;
            float scale=(float)EDGE/Math.max(w,h);
            return Bitmap.createScaledBitmap(image,Math.max(1,Math.round(w*scale)),
                    Math.max(1,Math.round(h*scale)),true);
        }catch(IOException|IllegalArgumentException unavailable){
            return null;
        }
    }

    /** Opens the system contact editor. Success only means the activity started. */
    static boolean edit(Activity activity,PhoneData.Contact contact){
        try{
            Uri uri=lookup(contact);
            if(uri==null)return false;
            Intent edit=new Intent(Intent.ACTION_EDIT).setDataAndType(uri,Contacts.CONTENT_ITEM_TYPE);
            int flags=PackageManager.MATCH_DEFAULT_ONLY|PackageManager.MATCH_SYSTEM_ONLY;
            for(ResolveInfo match:activity.getPackageManager().queryIntentActivities(edit,flags)){
                ActivityInfo target=match.activityInfo;
                if(target==null||!target.enabled||!target.exported||activity.getPackageName().equals(target.packageName))continue;
                try{
                    activity.startActivity(new Intent(edit).setClassName(target.packageName,target.name));
                    return true;
                }catch(RuntimeException denied){/* Another system editor may be accessible. */}
            }
        }catch(RuntimeException unavailable){/* Package visibility and policy vary by device. */}
        return false;
    }
}
