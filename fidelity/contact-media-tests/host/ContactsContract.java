package android.provider;
import android.net.Uri;
public final class ContactsContract {
    public static final class Contacts {
        public static final Uri CONTENT_URI=new Uri("content://com.android.contacts/contacts");
        public static Uri getLookupUri(long id,String key){
            return Uri.withAppendedPath(CONTENT_URI,"lookup/"+key+"/"+id);
        }
    }
}
