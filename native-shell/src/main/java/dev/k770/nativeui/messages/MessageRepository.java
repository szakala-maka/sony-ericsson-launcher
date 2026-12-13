package dev.k770.nativeui.messages;

import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.telephony.SubscriptionManager;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** All provider I/O and telephony dispatch run on this shared serial executor. */
final class MessageRepository {
    static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"SonyMessagesStore");t.setDaemon(true);return t;});
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    interface Result<T>{void complete(T value,String error);}
    interface Task<T>{T run()throws Exception;}
    final Context context;
    final SharedPreferences preferences;
    private final TemplateStore templateStore;
    MessageRepository(Context c){this(c,c.getSharedPreferences("sony_messages",Context.MODE_PRIVATE));}
    MessageRepository(Context c,SharedPreferences file){
        context=c.getApplicationContext();
        preferences=file;
        templateStore=new TemplateStore(preferences);
    }
    static <T> void async(Task<T> task,Result<T> callback){IO.execute(()->{T result=null;String error=null;try{result=task.run();}catch(Exception e){error=explain(e);}final T value=result;final String problem=error;MAIN.post(()->callback.complete(value,problem));});}
    static String explain(Exception e){if(e instanceof SecurityException)return "SMS access denied. Check default app and permissions.";String s=e.getMessage();return s==null?e.getClass().getSimpleName():s;}
    static final class Message {
        long id,thread,date;String address,body,error;int type,status;boolean read,saved;
        String summary(){String s=body==null?"":body.replace('\n',' ');return s.length()>45?s.substring(0,45)+"…":s;}
    }
    List<Message> load() {
        if(!SmsAccess.canRead(context))throw new SecurityException("READ_SMS required");
        List<Message> out=localDrafts();Set<String> saved=preferences.getStringSet("saved",new HashSet<>());
        String[] columns={"_id","thread_id","address","body","date","type","read","status"};
        try(Cursor c=context.getContentResolver().query(Telephony.Sms.CONTENT_URI,columns,null,null,"date DESC, _id DESC")){
            if(c==null)throw new IllegalStateException("SMS provider unavailable");
            // Deliberate bounded snapshot; see fidelity/messages-native.md.
            while(c.moveToNext()&&out.size()<1000){Message m=new Message();m.id=c.getLong(0);m.thread=c.getLong(1);m.address=c.getString(2);m.body=c.getString(3);m.date=c.getLong(4);m.type=c.getInt(5);m.read=c.getInt(6)!=0;m.status=c.getInt(7);m.saved=saved.contains(Long.toString(m.id));m.error=preferences.getString("error."+m.id,"");out.add(m);}
        }return out;
    }
    Message find(long id){if(id<0){for(Message m:localDrafts())if(m.id==id)return m;return null;}try(Cursor c=context.getContentResolver().query(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id),new String[]{"_id","thread_id","address","body","date","type","read","status"},null,null,null)){
        if(c==null||!c.moveToFirst())return null;Message m=new Message();m.id=c.getLong(0);m.thread=c.getLong(1);m.address=c.getString(2);m.body=c.getString(3);m.date=c.getLong(4);m.type=c.getInt(5);m.read=c.getInt(6)!=0;m.status=c.getInt(7);return m;
    }}
    void requireDefault(){if(!SmsAccess.isDefault(context))throw new SecurityException("Set as default SMS app to change messages");}
    /** Compare the reviewed draft with the current row before deleting it. */
    void deleteDraft(Message row){
        if(row.type!=Telephony.Sms.MESSAGE_TYPE_DRAFT||row.id==-1)throw new IllegalArgumentException("Expected a saved draft");
        if(row.id<-1){
            synchronized(this){
                String key="local."+row.id+".";
                if(preferences.getLong(key+"date",-1)!=row.date||
                        !preferences.getString(key+"body","").equals(row.body)||
                        !preferences.getString(key+"address","").equals(row.address))
                    throw new IllegalStateException("Draft changed. Refresh and try again.");
                deleteLocal(row.id);
            }
            return;
        }
        deleteReviewed(row);
    }
    void deleteReviewed(Message row){
        requireDefault();
        if(row.id<0)throw new IllegalArgumentException("Expected provider row");
        List<String> args=new ArrayList<>();
        args.add(Integer.toString(row.type));args.add(Long.toString(row.date));
        String where="type=? AND date=?";
        if(row.body==null)where+=" AND body IS NULL";else{where+=" AND body=?";args.add(row.body);}
        if(row.address==null)where+=" AND address IS NULL";else{where+=" AND address=?";args.add(row.address);}
        int n=context.getContentResolver().delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,row.id),
                where,args.toArray(new String[0]));
        if(n!=1)throw new IllegalStateException("Message changed. Refresh and try again.");
        saveItem(row.id,false);
        if(row.type!=Telephony.Sms.MESSAGE_TYPE_DRAFT)MessageNotifications.cancel(context,row.id);
    }
    void markRead(long id){requireDefault();ContentValues v=new ContentValues();v.put("read",1);v.put("seen",1);context.getContentResolver().update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id),v,null,null);MessageNotifications.cancel(context,id);}
    void saveItem(long id,boolean yes){Set<String> values=new HashSet<>(preferences.getStringSet("saved",new HashSet<>()));if(yes)values.add(Long.toString(id));else values.remove(Long.toString(id));preferences.edit().putStringSet("saved",values).apply();}
    synchronized void journal(String address,String body,long draftId){
        // Lifecycle snapshots, cursor motion and rejected inputs must not re-date a draft.
        if(address.equals(preferences.getString("draft.address",""))
                &&body.equals(preferences.getString("draft.body",""))
                &&draftId==preferences.getLong("draft.id",-1))return;
        preferences.edit().putLong("draft.date",System.currentTimeMillis())
                .putString("draft.address",address).putString("draft.body",body)
                .putLong("draft.id",draftId).apply();
    }
    synchronized void clearJournal(){preferences.edit().remove("draft.address").remove("draft.body").remove("draft.id").remove("draft.date").apply();}
    List<MessageContacts.Contact> contacts(){
        if(!SmsAccess.canReadContacts(context))throw new SecurityException("Contacts permission required.");
        MessageContacts.Builder rows=new MessageContacts.Builder();
        // Bound provider work as well as retained rows. Never expose a silently truncated picker.
        android.net.Uri uri=android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI.buildUpon().appendQueryParameter("limit",Integer.toString(MessageContacts.MAX_ROWS+1)).build();
        try(Cursor c=context.getContentResolver().query(uri,new String[]{"contact_id","_id","display_name","data1"},null,null,"sort_key COLLATE LOCALIZED ASC, contact_id ASC, _id ASC")){
            if(c==null)throw new IllegalStateException("Contacts provider unavailable");
            int scanned=0;while(c.moveToNext()){
                if(++scanned>MessageContacts.MAX_ROWS)throw new IllegalStateException("Too many contact numbers. Refine contacts in Phone first.");
                rows.add(c.getLong(0),c.getLong(1),c.getString(2),c.getString(3));
            }
        }return rows.build();
    }
    synchronized void clearJournalIfMatches(String address,String body,long id){if(address.equals(preferences.getString("draft.address",""))&&body.equals(preferences.getString("draft.body",""))&&id==preferences.getLong("draft.id",-1))clearJournal();}
    synchronized List<Message> localDrafts(){
        List<Message> out=new ArrayList<>();
        for(String key:preferences.getStringSet("local.ids",new HashSet<>())){try{Message m=new Message();m.id=Long.parseLong(key);m.type=Telephony.Sms.MESSAGE_TYPE_DRAFT;m.read=true;m.address=preferences.getString("local."+key+".address","");m.body=preferences.getString("local."+key+".body","");m.date=preferences.getLong("local."+key+".date",0);out.add(m);}catch(NumberFormatException ignored){}}
        out.sort((a,b)->Long.compare(b.date,a.date));return out;
    }
    /** Preserve the previous local editor before an external intent or Reply opens another. */
    synchronized void archiveJournal(){
        String address=preferences.getString("draft.address",""),body=preferences.getString("draft.body","");if(address.isEmpty()&&body.isEmpty())return;
        long id=preferences.getLong("draft.id",-1);if(id>=-1)id=preferences.getLong("local.next",-2);
        String key=Long.toString(id);Set<String> ids=new HashSet<>(preferences.getStringSet("local.ids",new HashSet<>()));ids.add(key);
        preferences.edit().putStringSet("local.ids",ids).putLong("local.next",Math.min(preferences.getLong("local.next",-2),id-1)).putString("local."+key+".address",address).putString("local."+key+".body",body).putLong("local."+key+".date",System.currentTimeMillis()).remove("draft.address").remove("draft.body").remove("draft.id").remove("draft.date").apply();
    }
    synchronized void deleteLocal(long id){String key=Long.toString(id);Set<String> ids=new HashSet<>(preferences.getStringSet("local.ids",new HashSet<>()));ids.remove(key);preferences.edit().putStringSet("local.ids",ids).remove("local."+key+".address").remove("local."+key+".body").remove("local."+key+".date").apply();}
    long saveDraft(String address,String body,long id){
        requireDefault();ContentValues v=new ContentValues();v.put("address",address);v.put("body",body);v.put("date",System.currentTimeMillis());v.put("type",Telephony.Sms.MESSAGE_TYPE_DRAFT);v.put("read",1);
        if(MessageRules.recipient(address)!=null)v.put("thread_id",Telephony.Threads.getOrCreateThreadId(context,MessageRules.recipient(address)));
        if(id>0){int changed=context.getContentResolver().update(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,id),v,"type=?",new String[]{Integer.toString(Telephony.Sms.MESSAGE_TYPE_DRAFT)});if(changed>0)return id;}
        Uri result=context.getContentResolver().insert(Telephony.Sms.Draft.CONTENT_URI,v);if(result==null)throw new IllegalStateException("Draft not saved");if(id<-1)deleteLocal(id);return ContentUris.parseId(result);
    }
    long send(String address,String body,long draftId){
        requireDefault();if(!SmsAccess.canSend(context))throw new SecurityException("SEND_SMS required");
        String recipient=MessageRules.recipient(address);if(!MessageRules.canSend(recipient,body))throw new IllegalArgumentException("Enter one phone number and a message");
        int subscription=SubscriptionManager.getDefaultSmsSubscriptionId();
        // isValidSubscriptionId was only made public in API29; preserve the
        // numeric range on the supported API26 baseline as well.
        boolean validSubscription=subscription>=0&&subscription<Integer.MAX_VALUE;
        SmsManager manager=validSubscription?SmsManager.getSmsManagerForSubscriptionId(subscription):SmsManager.getDefault();
        ArrayList<String> parts=manager.divideMessage(body);if(parts.isEmpty())throw new IllegalArgumentException("Empty message");
        final MessageDispatchPolicy policy=new MessageSettings(preferences).dispatchPolicy();
        ContentValues v=new ContentValues();v.put("address",recipient);v.put("body",body);v.put("date",System.currentTimeMillis());v.put("read",1);v.put("seen",1);v.put("type",Telephony.Sms.MESSAGE_TYPE_OUTBOX);v.put("status",MessageDispatchPolicy.sentStatus(policy.deliveryReports,0));v.put("thread_id",Telephony.Threads.getOrCreateThreadId(context,recipient));
        if(validSubscription)v.put("sub_id",subscription);
        Uri row=context.getContentResolver().insert(Telephony.Sms.Outbox.CONTENT_URI,v);if(row==null)throw new IllegalStateException("Message not stored; nothing sent");
        long id=ContentUris.parseId(row);String token=UUID.randomUUID().toString();
        if(!SmsStatusReceiver.initialize(context,token,id,parts.size(),policy.deliveryReports)){v.clear();v.put("type",Telephony.Sms.MESSAGE_TYPE_FAILED);context.getContentResolver().update(row,v,null,null);throw new IllegalStateException("Could not save send tracking; nothing sent");}
        ArrayList<PendingIntent> sent=new ArrayList<>(),delivered=new ArrayList<>();
        for(int i=0;i<parts.size();i++){sent.add(SmsStatusReceiver.pending(context,token,id,i,false));if(policy.deliveryReports)delivered.add(SmsStatusReceiver.pending(context,token,id,i,true));}
        try{
            policy.dispatch(new MessageDispatchPolicy.Transport<PendingIntent>() {
                public void text(String address,String centre,String text,PendingIntent sent,PendingIntent delivered) { manager.sendTextMessage(address,centre,text,sent,delivered); }
                public void multipart(String address,String centre,ArrayList<String> text,ArrayList<PendingIntent> sent,ArrayList<PendingIntent> delivered) { manager.sendMultipartTextMessage(address,centre,text,sent,delivered); }
            },recipient,parts,sent,delivered);
        }catch(Exception e){SmsStatusReceiver.failDispatch(context,token,id,explain(e));for(PendingIntent p:sent)p.cancel();for(PendingIntent p:delivered)p.cancel();throw e;}
        if(draftId>0)try{context.getContentResolver().delete(ContentUris.withAppendedId(Telephony.Sms.CONTENT_URI,draftId),"type=?",new String[]{Integer.toString(Telephony.Sms.MESSAGE_TYPE_DRAFT)});}catch(RuntimeException e){android.util.Log.w("SonyMessages","Message dispatched; previous draft cleanup failed",e);}
        if(draftId<-1)deleteLocal(draftId);
        clearJournalIfMatches(address,body,draftId);return id;
    }
    List<String> templates(){return templateStore.bodies();}
    List<String> templateTitles(){return templateStore.titles();}
    void saveTemplate(String body){putTemplate(-1,"",body);}
    void putTemplate(int index,String title,String body){templateStore.put(index,title,body);}
    void deleteTemplate(int index){templateStore.delete(index);}
}
