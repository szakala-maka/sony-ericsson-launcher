package dev.k770.nativeui.messages;
import android.content.SharedPreferences;
import dev.k770.nativeui.SonyUi.FakeActivity;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.List;
/** In-memory controller boundary. Production repository and Android adapters compile separately. */
final class MessageRepository {
    final SharedPreferences preferences;
    static int sends,archiveCalls,journalWrites,draftSaves;
    static boolean allowDispatch;
    static String lastAddress,lastBody;
    static final List<Message> archived=new ArrayList<>();
    static final ArrayDeque<Runnable> tasks=new ArrayDeque<>();
    MessageRepository(FakeActivity activity){preferences=activity.preferences;}
    interface Result<T>{void complete(T value,String error);}
    interface Task<T>{T run()throws Exception;}
    static <T> void async(Task<T> work,Result<T> callback){tasks.add(()->{try{callback.complete(work.run(),null);}catch(Exception e){callback.complete(null,explain(e));}});}
    static void drain(){while(!tasks.isEmpty())tasks.remove().run();}
    static String explain(Exception e){return e.getMessage();}
    static final class Message {
        long id,thread,date;String address,body,error;int type,status;boolean read,saved;
        String summary(){return body==null?"":body;}
    }
    static MessageContacts.Builder book=new MessageContacts.Builder();
    List<MessageContacts.Contact> contacts(){return book.build();}
    List<Message> localDrafts(){return new ArrayList<>(archived);}
    List<Message> load(){return localDrafts();}
    Message find(long id){return null;}
    void journal(String address,String body,long id){journalWrites++;preferences.edit().putString("draft.address",address).putString("draft.body",body).putLong("draft.id",id).commit();}
    void clearJournalIfMatches(String address,String body,long id){
        if(address.equals(preferences.getString("draft.address",""))&&body.equals(preferences.getString("draft.body",""))&&id==preferences.getLong("draft.id",-1))clearJournal();
    }
    void clearJournal(){preferences.edit().putString("draft.address","").putString("draft.body","").putLong("draft.id",-1).commit();}
    void archiveJournal(){archiveCalls++;String address=preferences.getString("draft.address",""),body=preferences.getString("draft.body","");if(address.isEmpty()&&body.isEmpty())return;Message copy=new Message();copy.address=address;copy.body=body;copy.id=-2-archived.size();copy.type=3;copy.read=true;archived.add(copy);clearJournal();}
    List<String> templates(){return new TemplateStore(preferences).bodies();}
    List<String> templateTitles(){return new TemplateStore(preferences).titles();}
    void putTemplate(int i,String title,String body){new TemplateStore(preferences).put(i,title,body);}
    void deleteDraft(Message m){archived.remove(m);}
    void saveTemplate(String body){}
    void deleteTemplate(int index){new TemplateStore(preferences).delete(index);}
    void markRead(long id){}
    void deleteReviewed(Message m){}
    void deleteLocal(long id){}
    void saveItem(long id,boolean yes){}
    long saveDraft(String address,String body,long id){draftSaves++;return id>0?id:73;}
    long send(String address,String body,long id){sends++;if(!allowDispatch)throw new AssertionError("Unexpected send from settings/lifecycle");lastAddress=address;lastBody=body;return 42;}
}
