package dev.k770.nativeui.phone;

import android.content.ContentProviderOperation;
import android.content.ContentProviderResult;
import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class ContactCardTest {
    private static final String MIME="vnd.android.cursor.item/";
    private static final String PHONE=MIME+"phone_v2", NAME=MIME+"name", NOTE=MIME+"note",
            ORG=MIME+"organization", POST=MIME+"postal-address_v2", EVENT=MIME+"contact_event",
            EMAIL=MIME+"email_v2", WEB=MIME+"website";
    private static final PhoneData.Contact CONTACT=new PhoneData.Contact(8,"Fallback", "key");
    private static final String RAW="contact_id=? AND deleted=0";
    private static final String ID="_id=? AND lookup=?";
    private static final String ROW="_id=? AND raw_contact_id=? AND mimetype=? AND data_version=? AND is_read_only=0";

    private static Map<String,Object> fields(Object... pairs){
        Map<String,Object> row=new HashMap<>();
        for(int i=0;i<pairs.length;i+=2)row.put((String)pairs[i],pairs[i+1]);
        return row;
    }

    private static void equal(Object expected,Object actual){
        if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+", got "+actual);
    }

    interface Action { void run() throws Exception; }
    private static void reject(Action action) throws Exception {
        try{action.run();}
        catch(IllegalArgumentException|IllegalStateException expected){return;}
        throw new AssertionError("Unexpected success");
    }

    private static final class Fake extends ContentResolver {
        final ContactCardStore store=new ContactCardStore(this);
        final List<Map<String,Object>> contacts=new ArrayList<>(),raw=new ArrayList<>(),data=new ArrayList<>();
        List<ContentProviderOperation> ops;
        int cursors,batches;
        boolean unavailable;

        Fake(){
            contacts.add(fields("_id",8,"lookup","key"));
            raw.add(fields("_id",40,"version",25,"raw_contact_is_read_only",0));
        }

        Map<String,Object> add(long id,String mime,Object... values){
            Map<String,Object> row=fields("_id",id,"data_version",id+100,"is_read_only",0,"mimetype",mime);
            row.putAll(fields(values));
            data.add(row);
            return row;
        }

        @Override public Cursor query(Uri uri,String[] columns,String where,String[] args,String sort){
            final List<Map<String,Object>> rows;
            if(uri==Contacts.CONTENT_URI){
                equal(ID,where);
                equal(Arrays.asList("8","key"),Arrays.asList(args));
                rows=contacts;
            }else if(uri==RawContacts.CONTENT_URI){
                equal(RAW,where);
                equal(Arrays.asList("8"),Arrays.asList(args));
                rows=raw;
            }else{
                equal(Data.CONTENT_URI,uri);
                equal("raw_contact_id=? AND mimetype IN (?,?,?,?,?,?,?,?)",where);
                equal("40",args[0]);
                equal(9,args.length);
                assert Arrays.asList(args).containsAll(Arrays.asList(NAME,PHONE,POST,EVENT,EMAIL,WEB,ORG,NOTE));
                equal("is_super_primary DESC, is_primary DESC, _id ASC",sort);
                if(unavailable)return null;
                rows=data;
            }
            cursors++;
            return new Cursor(){
                int i=-1;
                public boolean moveToNext(){return ++i<rows.size();}
                public void close(){cursors--;}
                public int getColumnIndexOrThrow(String name){
                    int index=Arrays.asList(columns).indexOf(name);
                    if(index<0)throw new AssertionError("Missing column "+name);
                    return index;
                }
                private Object get(int index){return rows.get(i).get(columns[index]);}
                public boolean isNull(int index){return get(index)==null;}
                public int getInt(int index){return (int)getLong(index);}
                public long getLong(int index){return isNull(index)?0:Long.parseLong(getString(index));}
                public String getString(int index){return Objects.toString(get(index),null);}
            };
        }

        @Override public ContentProviderResult[] applyBatch(String authority,ArrayList<ContentProviderOperation> batch){
            equal("com.android.contacts",authority);
            equal(0,cursors);
            batches++;
            if(batch.get(0).kind.equals("assert")){
                ContentProviderOperation contact=batch.get(0),account=batch.get(1);
                equal(Contacts.CONTENT_URI,contact.uri);
                equal(ID,contact.selection);
                equal(Arrays.asList("8","key"),Arrays.asList(contact.args));
                equal(1,contact.count);
                equal("assert",account.kind);
                equal(RawContacts.CONTENT_URI,account.uri);
                equal(RAW,account.selection);
                equal(Arrays.asList("8"),Arrays.asList(account.args));
                equal(1,account.count);
                equal(fields("_id",40L,"version",25L,"raw_contact_is_read_only",0),account.values);
                if(contacts.size()!=1||!"key".equals(contacts.get(0).get("lookup"))||raw.size()!=1)
                    throw new IllegalStateException("Aggregate changed");
                for(String key:account.values.keySet())
                    if(!account.values.get(key).toString().equals(String.valueOf(raw.get(0).get(key))))
                        throw new IllegalStateException("Raw changed");
                for(ContentProviderOperation op:batch.subList(2,batch.size())){
                    equal(Data.CONTENT_URI,op.uri);
                    if(op.kind.equals("insert")){
                        equal(40L,op.values.get("raw_contact_id"));
                        assert op.references.isEmpty();
                        continue;
                    }
                    equal(ROW,op.selection);
                    equal(1,op.count);
                    equal("40",op.args[1]);
                    long count=data.stream().filter(r->r.get("_id").toString().equals(op.args[0])
                            &&r.get("mimetype").equals(op.args[2])&&r.get("data_version").toString().equals(op.args[3])
                            &&r.get("is_read_only").equals(0)).count();
                    if(count!=1)throw new IllegalStateException("Row changed");
                }
            }
            ops=batch;
            return null;
        }

        ContactCard load() throws Exception {
            ContactCard result=store.load(CONTACT);
            equal(0,cursors);
            return result;
        }

        void check(int index,String kind,long id,Map<String,Object> values){
            ContentProviderOperation op=ops.get(index);
            equal(kind,op.kind);
            if(id!=0)equal(String.valueOf(id),op.args[0]);
            equal(values,op.values);
        }
    }

    private static void create() throws Exception {
        Fake f=new Fake();
        ContactCard card=new ContactCard();
        assert card.empty()&&!card.changed();
        equal(Arrays.asList("","","","",""),Arrays.asList(card.home));
        card.note=" ";
        assert card.empty()&&card.changed();
        card.note="";
        assert !card.changed();
        reject(()->f.store.save(card));
        card.name=" Ada ";
        card.note=String.join("",java.util.Collections.nCopies(8192,"xyz"));
        card.email="a@example.test";
        card.web="https://example.test";
        card.company="Co";
        card.title="Engineer";
        card.home=new String[]{"Street","City","Region","Code","Country"};
        card.work[4]="UK";
        card.numbers.add(new ContactCard.Tel("123",2));
        card.numbers.add(new ContactCard.Tel("123",2));
        assert !card.empty()&&card.copy().changed();
        for(String invalid:new String[]{"2025-02-29","--04-31","0000-01-01","25-1-2","2020-01-01Z"}){
            card.birthday=invalid;
            reject(()->f.store.save(card));
        }
        equal(0,f.batches);
        card.birthday="--02-29";
        f.store.save(card.copy());
        equal(1,f.batches);
        equal(11,f.ops.size());
        equal(RawContacts.CONTENT_URI,f.ops.get(0).uri);
        f.check(0,"insert",0,fields("account_name",null,"account_type",null));
        for(ContentProviderOperation op:f.ops.subList(1,f.ops.size())){
            equal(Data.CONTENT_URI,op.uri);
            equal(fields("raw_contact_id",0),op.references);
            equal("insert",op.kind);
        }
        f.check(1,"insert",0,fields("mimetype",NAME,"data1"," Ada "));
        f.check(2,"insert",0,fields("mimetype",EMAIL,"data1",card.email,"data2",3));
        f.check(3,"insert",0,fields("mimetype",WEB,"data1",card.web,"data2",7));
        f.check(4,"insert",0,fields("mimetype",ORG,"data1","Co","data4","Engineer","data2",1));
        f.check(5,"insert",0,fields("mimetype",NOTE,"data1",card.note));
        f.check(6,"insert",0,fields("mimetype",EVENT,"data1","--02-29","data2",3));
        f.check(7,"insert",0,fields("mimetype",POST,"data2",1,"data4","Street","data7","City",
                "data8","Region","data9","Code","data10","Country"));
        f.check(8,"insert",0,fields("mimetype",POST,"data2",2,"data10","UK"));
        for(int i=9;i<=10;i++)f.check(i,"insert",0,fields("mimetype",PHONE,"data1","123","data2",2));
    }

    private static void edit() throws Exception {
        Fake f=new Fake();
        f.add(1,PHONE,"data1","456","data2",0,"data3","Personal");
        f.add(2,PHONE,"data1","456","data2",0,"data3","Home");
        f.add(3,EMAIL,"data1","one","data2",1);
        f.add(4,EMAIL,"data1","two","data2",2);
        f.add(5,ORG,"data1","Co","data4","Dr","data5","Research");
        f.add(6,POST,"data2",2,"data5","Box","data7","Paris");
        f.add(7,POST,"data2",1,"data4","Road","data10","UK");
        f.add(8,EVENT,"data2",1,"data1","2002-01-01");
        f.add(9,EVENT,"data2",3,"data1","--12-31");
        f.add(10,NOTE,"data1","Line\n2","is_read_only",1);
        f.add(11,WEB,"data1","https://example.test");
        ContactCard card=f.load();
        assert !card.changed()&&!card.empty();
        equal("",card.name);
        equal("one",card.email);
        equal("--12-31",card.birthday);
        equal("Paris",card.work[1]);
        equal("UK",card.home[4]);
        equal("Line\n2",card.note);
        equal(2,card.numbers.size());
        ContactCard draft=card.copy();
        draft.note="no";
        reject(()->f.store.save(draft));
        draft.note=card.note;
        assert !draft.changed();
        f.store.save(draft);
        equal(0,f.batches);
        draft.name="A";
        draft.email="three";
        draft.web="";
        draft.title="";
        draft.work[1]="Nice";
        draft.birthday="2024-02-29";
        draft.numbers.get(1).value="789";
        assert draft.copy().changed()&&!card.changed();
        equal("456",card.numbers.get(1).value);
        equal("Paris",card.work[1]);
        f.store.save(draft.copy());
        equal(9,f.ops.size());
        f.check(2,"insert",0,fields("mimetype",NAME,"data1","A","raw_contact_id",40L));
        f.check(3,"update",3,fields("data1","three"));
        f.check(4,"delete",11,fields());
        f.check(5,"update",5,fields("data4",null));
        f.check(6,"update",9,fields("data1",draft.birthday));
        f.check(7,"update",6,fields("data7","Nice"));
        f.check(8,"update",2,fields("data1","789"));
        card.numbers.remove(0);
        card.numbers.get(0).type=3;
        card.numbers.add(new ContactCard.Tel("789",1));
        f.store.save(card.copy());
        equal(5,f.ops.size());
        f.check(2,"update",2,fields("data2",3,"data3",null));
        f.check(3,"insert",0,fields("mimetype",PHONE,"raw_contact_id",40L,"data1","789","data2",1));
        f.check(4,"delete",1,fields());
        card.numbers.add(card.numbers.get(0));
        reject(()->f.store.save(card));
        equal(2,f.batches);
    }

    private static void imported() throws Exception {
        Fake f=new Fake();
        f.add(1,EVENT,"data2",3,"data1","unknown");
        f.add(2,EVENT,"data2",3,"data1","--0229");
        f.add(3,EVENT,"data2",3,"data1","20010101");
        f.add(4,POST,"data2",1,"data1","Line one\nLine two");
        f.add(5,POST,"data2",2,"data1","PO Box 20","data5","20");
        f.add(6,NAME,"data1","Ann","data2","Ann","data7","phonetic");
        ContactCard card=f.load();
        equal("--02-29",card.birthday);
        equal("Line one\nLine two",card.home[0]);
        equal("",card.work[0]);
        card.note="New note";
        f.store.save(card);
        equal(3,f.ops.size());
        f.check(2,"insert",0,fields("raw_contact_id",40L,"mimetype",NOTE,"data1","New note"));
        card=f.load();
        card.name="";
        card.home[1]="Bath";
        card.work[1]="York";
        card.birthday="";
        f.store.save(card);
        equal(6,f.ops.size());
        f.check(2,"update",6,fields("data1",null,"data2",null,"data3",null,"data4",null,"data5",null,"data6",null));
        f.check(3,"delete",2,fields());
        f.check(4,"update",4,fields("data4","Line one\nLine two","data7","Bath"));
        f.check(5,"update",5,fields("data7","York"));
        f.data.remove(1);
        equal("2001-01-01",f.load().birthday);
    }

    private static void conflicts() throws Exception {
        Fake f=new Fake();
        reject(()->f.store.load(new PhoneData.Contact(8,"Fallback",null)));
        f.unavailable=true;
        reject(f::load);
        f.unavailable=false;
        f.raw.get(0).put("raw_contact_is_read_only",1);
        reject(f::load);
        f.raw.get(0).put("raw_contact_is_read_only",0);
        f.raw.add(fields("_id",41));
        reject(f::load);
        f.raw.remove(1);
        equal(0,f.cursors);
        Map<String,Object> row=f.add(1,NAME,"data1","Original");
        ContactCard card=f.load();
        card.name="Changed";
        card.note="Also changed";
        row.put("data_version",102);
        reject(()->f.store.save(card));
        row.put("data_version",101);
        row.put("is_read_only",1);
        reject(()->f.store.save(card));
        row.put("is_read_only",0);
        row.put("mimetype",EMAIL);
        reject(()->f.store.save(card));
        row.put("mimetype",NAME);
        f.raw.get(0).put("version",26);
        reject(()->f.store.save(card));
        f.raw.get(0).put("version",25);
        f.raw.get(0).put("raw_contact_is_read_only",1);
        reject(()->f.store.save(card));
        f.raw.get(0).put("raw_contact_is_read_only",0);
        f.raw.add(fields("_id",41));
        reject(()->f.store.save(card));
        f.raw.remove(1);
        f.contacts.get(0).put("lookup","another");
        reject(()->f.store.save(card));
        equal(null,f.ops);
        f.contacts.get(0).put("lookup","key");
        f.store.save(card);
        f.check(2,"update",1,fields("data1","Changed"));
    }

    public static void main(String[] args) throws Exception {
        create();
        edit();
        imported();
        conflicts();
        System.out.println("PASS contact drafts, local creation, partial updates, duplicates and version guards");
    }
}
