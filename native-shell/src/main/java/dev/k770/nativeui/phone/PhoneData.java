package dev.k770.nativeui.phone;

import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Content-provider operations are serialized off the UI thread; cursors never escape. */
final class PhoneData {
    static final class Number {
        final long dataId, rawId; final String value;
        final int type;
        Number(long dataId,long rawId,String value,int type){
            this.dataId=dataId;this.rawId=rawId;this.value=value==null?"":value;this.type=type;
        }
        // Original number-type chooser, pim-followup-01 step 796.
        int icon(){
            switch(type){
                case Phone.TYPE_MOBILE:case Phone.TYPE_WORK_MOBILE:return 60268;
                case Phone.TYPE_HOME:return 60259;
                case Phone.TYPE_WORK:case Phone.TYPE_COMPANY_MAIN:return 60305;
                case Phone.TYPE_FAX_HOME:case Phone.TYPE_FAX_WORK:case Phone.TYPE_OTHER_FAX:return 60258;
                default:return 60272;
            }
        }
    }
    static final class Contact {
        final long id; final String name,lookup; final List<Number> numbers=new ArrayList<>();
        Contact(long id,String name,String lookup){this.id=id;this.name=name==null?"":name;this.lookup=lookup;}
    }
    static final class Recent {
        final String name,number;
        final int type,presentation;
        final long id,date,duration;
        Recent(long id,String name,String number,int type,int presentation,long date,long duration){
            this.id=id;this.type=type;this.presentation=presentation;
            this.date=date;this.duration=Math.max(0,duration);
            // Never retain cached names or numbers hidden by the provider.
            boolean visible=presentation==CallLog.Calls.PRESENTATION_ALLOWED;
            this.name=visible?line(name,256):"";
            this.number=visible?line(number,128):"";
        }
        private static String line(String value,int limit){
            if(value==null||value.length()>limit)return "";
            for(int i=0;i<value.length();i++){
                char c=value.charAt(i);
                if(Character.isISOControl(c)||c=='\u2028'||c=='\u2029'||c>='\u202a'&&c<='\u202e'
                        ||c>='\u2066'&&c<='\u2069')return "";
            }
            return value.trim();
        }
        String label(){
            if(presentation==CallLog.Calls.PRESENTATION_RESTRICTED)return "Private number";
            if(!name.isEmpty())return name;
            return number.isEmpty()?"Unknown":number;
        }
        String target(){return PhoneLogic.historyNumber(number);}
    }
    interface Result<T>{void done(T value,String error);}
    interface Work<T>{T run()throws Exception;}
    private final ContentResolver resolver;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean closed,observing;
    private final ContentObserver observer;
    PhoneData(ContentResolver resolver,Runnable changed){
        this.resolver=resolver;observer=new ContentObserver(main){@Override public void onChange(boolean self){changed.run();}};
    }
    void observe(boolean contacts,boolean logs){
        stopObserving();
        try{
            if(contacts)resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI,true,observer);
            if(logs)resolver.registerContentObserver(CallLog.Calls.CONTENT_URI,true,observer);
            observing=contacts||logs;
        }catch(SecurityException ex){stopObserving();}
    }
    void stopObserving(){resolver.unregisterContentObserver(observer);observing=false;}
    void close(){closed=true;stopObserving();worker.shutdown();}
    <T> void submit(Work<T> work,Result<T> result){
        if(closed)return;
        worker.execute(()->{T value=null;String error=null;try{value=work.run();}
            catch(SecurityException ex){error="Permission denied. Allow access in Android app permissions.";}
            catch(Exception ex){error="Phone storage is unavailable or this contact is read-only.";}
            final T answer=value;final String failure=error;main.post(()->{if(!closed)result.done(answer,failure);});});
    }
    void contacts(Result<List<Contact>> result){contacts(false,result);}
    void contacts(boolean lastName,Result<List<Contact>> result){submit(()->{
        Map<Long,Contact> rows=new LinkedHashMap<>();
        try(Cursor c=resolver.query(ContactsContract.Contacts.CONTENT_URI,new String[]{"_id",lastName?"display_name_alt":"display_name","lookup"},null,null,(lastName?"sort_key_alt":"sort_key")+" COLLATE LOCALIZED ASC")){
            if(c==null)throw new IllegalStateException("No contacts provider");
            while(c.moveToNext())rows.put(c.getLong(0),new Contact(c.getLong(0),c.getString(1),c.getString(2)));
        }
        try(Cursor c=resolver.query(Phone.CONTENT_URI,new String[]{Phone._ID,Phone.CONTACT_ID,Phone.RAW_CONTACT_ID,Phone.NUMBER,Phone.TYPE},null,null,Phone.IS_SUPER_PRIMARY+" DESC, "+Phone._ID+" ASC")){
            if(c==null)throw new IllegalStateException("No phone provider");
            while(c.moveToNext()){Contact contact=rows.get(c.getLong(1));if(contact!=null)contact.numbers.add(new Number(c.getLong(0),c.getLong(2),c.getString(3),c.getInt(4)));}
        }
        return new ArrayList<>(rows.values());
    },result);}
    void recents(int type,Result<List<Recent>> result){submit(()->{
        List<Recent> rows=new ArrayList<>();
        try(Cursor c=resolver.query(CallLog.Calls.CONTENT_URI,new String[]{CallLog.Calls.CACHED_NAME,CallLog.Calls.NUMBER,CallLog.Calls.TYPE,CallLog.Calls.NUMBER_PRESENTATION,CallLog.Calls.DATE,CallLog.Calls.DURATION,CallLog.Calls._ID},type==0?null:CallLog.Calls.TYPE+"=?",type==0?null:new String[]{Integer.toString(type)},CallLog.Calls.DATE+" DESC, "+CallLog.Calls._ID+" DESC")){
            if(c==null)throw new IllegalStateException("No call-log provider");
            // Bound the in-memory list; the provider query itself stays off the UI thread.
            while(rows.size()<500&&c.moveToNext()){
                int presentation=c.getInt(3);
                boolean visible=presentation==CallLog.Calls.PRESENTATION_ALLOWED;
                rows.add(new Recent(c.getLong(6),visible?c.getString(0):null,visible?c.getString(1):null,
                        c.getInt(2),presentation,c.getLong(4),c.getLong(5)));
            }
        }
        return rows;
    },result);}
    void save(Contact original,Number selected,String name,String number,Result<Boolean> result){submit(()->{
        List<ContentProviderOperation> ops=new ArrayList<>();
        long rawId=-1;
        if(original!=null){
            if(selected!=null)rawId=selected.rawId;
            else try(Cursor c=resolver.query(ContactsContract.RawContacts.CONTENT_URI,new String[]{"_id"},"contact_id=? AND deleted=0",new String[]{Long.toString(original.id)},"_id ASC")){
                if(c!=null&&c.moveToFirst())rawId=c.getLong(0);
            }
            if(rawId<0)throw new IllegalStateException("Contact removed");
            // Refuse to claim success for read-only directory/account contacts.
            try(Cursor c=resolver.query(ContactsContract.RawContacts.CONTENT_URI,new String[]{ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY},"_id=?",new String[]{Long.toString(rawId)},null)){
                if(c==null||!c.moveToFirst()||c.getInt(0)!=0)throw new IllegalStateException("Read-only contact");
            }
        }
        if(original==null)ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE,null).withValue(ContactsContract.RawContacts.ACCOUNT_NAME,null).build());
        long nameId=-1;
        if(rawId>=0)try(Cursor c=resolver.query(ContactsContract.Data.CONTENT_URI,new String[]{"_id"},"raw_contact_id=? AND mimetype=?",new String[]{Long.toString(rawId),StructuredName.CONTENT_ITEM_TYPE},null)){
            if(c!=null&&c.moveToFirst())nameId=c.getLong(0);
        }
        ContentProviderOperation.Builder nameOp=nameId>=0?ContentProviderOperation.newUpdate(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI,nameId))
                :ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValue(ContactsContract.Data.MIMETYPE,StructuredName.CONTENT_ITEM_TYPE);
        if(nameId<0){if(rawId<0)nameOp.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID,0);else nameOp.withValue(ContactsContract.Data.RAW_CONTACT_ID,rawId);}
        nameOp.withValue(StructuredName.DISPLAY_NAME,name);
        // Clear stale structured components so providers rebuild the edited display name.
        nameOp.withValue(StructuredName.GIVEN_NAME,null).withValue(StructuredName.FAMILY_NAME,null)
                .withValue(StructuredName.MIDDLE_NAME,null).withValue(StructuredName.PREFIX,null).withValue(StructuredName.SUFFIX,null);
        if(nameId>=0)nameOp.withExpectedCount(1);
        ops.add(nameOp.build());
        if(selected!=null){
            if(number.isEmpty())ops.add(ContentProviderOperation.newDelete(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI,selected.dataId)).withExpectedCount(1).build());
            else ops.add(ContentProviderOperation.newUpdate(ContentUris.withAppendedId(ContactsContract.Data.CONTENT_URI,selected.dataId))
                    .withValue(Phone.NUMBER,number).withExpectedCount(1).build());
        }else if(!number.isEmpty()){
            ContentProviderOperation.Builder phone=ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValue(ContactsContract.Data.MIMETYPE,Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER,number).withValue(Phone.TYPE,Phone.TYPE_MOBILE);
            if(rawId<0)phone.withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID,0);else phone.withValue(ContactsContract.Data.RAW_CONTACT_ID,rawId);
            ops.add(phone.build());
        }
        resolver.applyBatch(ContactsContract.AUTHORITY,new ArrayList<>(ops));return true;
    },result);}
    void delete(Contact contact,Result<Boolean> result){submit(()->{
        try(Cursor c=resolver.query(ContactsContract.RawContacts.CONTENT_URI,new String[]{ContactsContract.RawContacts.RAW_CONTACT_IS_READ_ONLY},
                "contact_id=? AND deleted=0",new String[]{Long.toString(contact.id)},null)){
            if(c==null)throw new IllegalStateException("Contact unavailable");
            while(c.moveToNext())if(c.getInt(0)!=0)throw new IllegalStateException("Read-only contact");
        }
        // Stable lookup URI prevents deleting an unrelated ID after contact aggregation.
        Uri target=ContactsContract.Contacts.getLookupUri(contact.id,contact.lookup);
        if(target==null)throw new IllegalStateException("Contact unavailable");
        int count=resolver.delete(target,null,null);
        if(count==0)throw new IllegalStateException("Contact read-only or removed");
        return true;
    },result);}
}
