package dev.k770.nativeui.phone;

import android.content.ContentProviderOperation;
import android.content.ContentResolver;
import android.database.Cursor;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.Email;
import android.provider.ContactsContract.CommonDataKinds.Event;
import android.provider.ContactsContract.CommonDataKinds.Note;
import android.provider.ContactsContract.CommonDataKinds.Organization;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.CommonDataKinds.StructuredName;
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal;
import android.provider.ContactsContract.CommonDataKinds.Website;
import android.provider.ContactsContract.Contacts;
import android.provider.ContactsContract.Data;
import android.provider.ContactsContract.RawContacts;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Synchronous operations for PhoneData's worker. Reload after a successful batch. */
final class ContactCardStore {
    static final class Limited extends IllegalStateException {
        Limited(String reason){super(reason);}
    }
    private final ContentResolver resolver;
    ContactCardStore(ContentResolver resolver){this.resolver=resolver;}

    private enum Field {
        NAME(StructuredName.CONTENT_ITEM_TYPE,null,StructuredName.DISPLAY_NAME),
        EMAIL(Email.CONTENT_ITEM_TYPE,Email.TYPE_OTHER,Email.ADDRESS),
        WEB(Website.CONTENT_ITEM_TYPE,Website.TYPE_OTHER,Website.URL),
        COMPANY(Organization.CONTENT_ITEM_TYPE,Organization.TYPE_WORK,Organization.COMPANY,Organization.TITLE),
        NOTE(Note.CONTENT_ITEM_TYPE,null,Note.NOTE),
        BIRTHDAY(Event.CONTENT_ITEM_TYPE,Event.TYPE_BIRTHDAY,Event.START_DATE),
        HOME(StructuredPostal.CONTENT_ITEM_TYPE,StructuredPostal.TYPE_HOME,POSTAL),
        WORK(StructuredPostal.CONTENT_ITEM_TYPE,StructuredPostal.TYPE_WORK,POSTAL);

        final String mime;
        final Integer type;
        final String[] columns;
        Field(String mime,Integer type,String... columns){
            this.mime=mime;
            this.type=type;
            this.columns=columns;
        }
    }

    private static final String[] POSTAL={StructuredPostal.STREET,StructuredPostal.CITY,
            StructuredPostal.REGION,StructuredPostal.POSTCODE,StructuredPostal.COUNTRY};
    private static final String[] COLUMNS={Data._ID,Data.DATA_VERSION,Data.IS_READ_ONLY,Data.MIMETYPE,
            Data.DATA1,Data.DATA2,Data.DATA3,Data.DATA4,Data.DATA5,Data.DATA6,Data.DATA7,Data.DATA8,
            Data.DATA9,Data.DATA10};
    private static final String CONTACT=Contacts._ID+"=? AND "+Contacts.LOOKUP_KEY+"=?";
    private static final String RAW=RawContacts.CONTACT_ID+"=? AND "+RawContacts.DELETED+"=0";
    private static final String ROW=Data._ID+"=? AND "+Data.RAW_CONTACT_ID+"=? AND "
            +Data.MIMETYPE+"=? AND "+Data.DATA_VERSION+"=? AND "+Data.IS_READ_ONLY+"=0";

    private static final class Row {
        final long id,version;
        final boolean readOnly,formattedOnly;
        Row(Cursor c){
            id=c.getLong(0);
            version=c.getLong(1);
            readOnly=c.isNull(2)||c.getInt(2)!=0;
            formattedOnly=StructuredPostal.CONTENT_ITEM_TYPE.equals(c.getString(3))
                    &&!value(c,StructuredPostal.FORMATTED_ADDRESS).isEmpty()
                    &&value(c,StructuredPostal.POBOX).isEmpty()&&value(c,StructuredPostal.NEIGHBORHOOD).isEmpty()
                    &&Arrays.stream(POSTAL).allMatch(column->value(c,column).isEmpty());
            if(id<=0||c.isNull(1))throw new IllegalStateException("Missing data identity");
        }
    }

    // Built privately during load. Copies share the snapshot, never the editable fields.
    static final class Source {
        private final long contactId,rawId,version;
        private final String lookup;
        private final ContactCard initial=new ContactCard(this);
        private final Map<Field,Row> rows=new EnumMap<>(Field.class);
        private final Map<Long,Row> phones=new HashMap<>();

        private Source(PhoneData.Contact contact,long rawId,long version){
            this.contactId=contact.id;
            this.lookup=contact.lookup;
            this.rawId=rawId;
            this.version=version;
        }
        boolean matches(ContactCard card){return initial.sameFields(card);}
    }

    ContactCard load(PhoneData.Contact contact) throws Exception {
        if(contact.id<=0||contact.lookup==null||contact.lookup.isEmpty())
            throw new IllegalStateException("Missing contact identity");
        String id=Long.toString(contact.id);
        try(Cursor c=resolver.query(Contacts.CONTENT_URI,new String[]{Contacts._ID},CONTACT,
                new String[]{id,contact.lookup},null)){
            if(c==null||!c.moveToNext()||c.moveToNext())throw new IllegalStateException("Contact changed");
        }
        Source source;
        try(Cursor c=resolver.query(RawContacts.CONTENT_URI,new String[]{RawContacts._ID,
                RawContacts.VERSION,RawContacts.RAW_CONTACT_IS_READ_ONLY},RAW,new String[]{id},null)){
            if(c==null||!c.moveToNext()||c.getLong(0)<=0||c.isNull(1))
                throw new IllegalStateException("Missing raw contact");
            if(c.isNull(2)||c.getInt(2)!=0)throw new Limited("Read-only raw contact");
            source=new Source(contact,c.getLong(0),c.getLong(1));
            if(c.moveToNext())throw new Limited("Multiple raw contacts");
        }

        String[] args={Long.toString(source.rawId),StructuredName.CONTENT_ITEM_TYPE,
                Email.CONTENT_ITEM_TYPE,Website.CONTENT_ITEM_TYPE,Organization.CONTENT_ITEM_TYPE,
                Note.CONTENT_ITEM_TYPE,Event.CONTENT_ITEM_TYPE,StructuredPostal.CONTENT_ITEM_TYPE,
                Phone.CONTENT_ITEM_TYPE};
        try(Cursor c=resolver.query(Data.CONTENT_URI,COLUMNS,Data.RAW_CONTACT_ID+"=? AND "
                +Data.MIMETYPE+" IN (?,?,?,?,?,?,?,?)",args,
                Data.IS_SUPER_PRIMARY+" DESC, "+Data.IS_PRIMARY+" DESC, "+Data._ID+" ASC")){
            if(c==null)throw new IllegalStateException("Contact data unavailable");
            while(c.moveToNext())read(source,c);
        }
        return source.initial.copy();
    }

    private static String value(Cursor c,String column){
        String s=c.getString(c.getColumnIndexOrThrow(column));
        return s==null?"":s;
    }

    private static void read(Source source,Cursor c){
        ContactCard card=source.initial;
        String mime=c.getString(3);
        if(Phone.CONTENT_ITEM_TYPE.equals(mime)){
            Row row=new Row(c);
            if(source.phones.put(row.id,row)!=null)throw new IllegalStateException("Duplicate row ID");
            card.numbers.add(new ContactCard.Tel(value(c,Phone.NUMBER),c.getInt(5),row.id));
            return;
        }
        // Only the preferred row is exposed for each single-value editor. Never merge duplicates.
        for(Field field:Field.values()){
            if(!field.mime.equals(mime)||source.rows.containsKey(field))continue;
            if((field==Field.BIRTHDAY||field==Field.HOME||field==Field.WORK)
                    &&c.getInt(5)!=field.type)continue;
            String first=value(c,field.columns[0]);
            if(field==Field.BIRTHDAY){
                // Compact dates occur in imported cards. Leave unrecognized events unbound
                // so editing another field cannot replace or normalize them.
                if(first.matches("[0-9]{8}"))
                    first=first.substring(0,4)+"-"+first.substring(4,6)+"-"+first.substring(6);
                else if(first.matches("--[0-9]{4}"))
                    first=first.substring(0,4)+"-"+first.substring(4);
                if(!validBirthday(first))continue;
            }
            Row row=new Row(c);
            source.rows.put(field,row);
            switch(field){
                case NAME: card.name=first; break;
                case EMAIL: card.email=first; break;
                case WEB: card.web=first; break;
                case COMPANY: card.company=first; card.title=value(c,Organization.TITLE); break;
                case NOTE: card.note=first; break;
                case BIRTHDAY: card.birthday=first; break;
                case HOME: case WORK:
                    String[] address=field==Field.HOME?card.home:card.work;
                    for(int i=0;i<POSTAL.length;i++)address[i]=value(c,POSTAL[i]);
                    if(row.formattedOnly)address[0]=value(c,StructuredPostal.FORMATTED_ADDRESS);
                    break;
            }
            return;
        }
    }

    private static boolean validBirthday(String date){
        try{
            if(date.startsWith("--"))return MonthDay.parse(date).toString().equals(date);
            return date.length()==10&&LocalDate.parse(date).getYear()>0;
        }catch(DateTimeException invalid){return false;}
    }

    void save(ContactCard card) throws Exception {
        if(card.empty())throw new IllegalArgumentException("Empty contact");
        if(!card.changed())return;
        Source source=card.source();
        ContactCard before=source==null?new ContactCard():source.initial;
        if(!card.birthday.isEmpty()&&!validBirthday(card.birthday))
            throw new IllegalArgumentException("Invalid birthday");

        Batch batch=new Batch(source);
        batch.set(Field.NAME,before.name,card.name);
        batch.set(Field.EMAIL,before.email,card.email);
        batch.set(Field.WEB,before.web,card.web);
        batch.set(Field.COMPANY,new String[]{before.company,before.title},new String[]{card.company,card.title});
        batch.set(Field.NOTE,before.note,card.note);
        batch.set(Field.BIRTHDAY,before.birthday,card.birthday);
        batch.set(Field.HOME,before.home,card.home);
        batch.set(Field.WORK,before.work,card.work);
        batch.numbers(before,card);
        if(batch.ops.size()>batch.guards)resolver.applyBatch(ContactsContract.AUTHORITY,batch.ops);
    }

    private static final class Batch {
        final ArrayList<ContentProviderOperation> ops=new ArrayList<>();
        final Source source;
        final int guards;

        Batch(Source source){
            this.source=source;
            if(source==null){
                ops.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                        .withValue(RawContacts.ACCOUNT_TYPE,null).withValue(RawContacts.ACCOUNT_NAME,null).build());
            }else{
                String id=Long.toString(source.contactId);
                ops.add(ContentProviderOperation.newAssertQuery(Contacts.CONTENT_URI)
                        .withSelection(CONTACT,new String[]{id,source.lookup}).withExpectedCount(1).build());
                // Assert uniqueness and the original raw version once, before any edits bump it.
                ops.add(ContentProviderOperation.newAssertQuery(RawContacts.CONTENT_URI)
                        .withSelection(RAW,new String[]{id}).withExpectedCount(1)
                        .withValue(RawContacts._ID,source.rawId).withValue(RawContacts.VERSION,source.version)
                        .withValue(RawContacts.RAW_CONTACT_IS_READ_ONLY,0).build());
            }
            guards=ops.size();
        }

        private ContentProviderOperation.Builder insert(String mime,Integer type){
            ContentProviderOperation.Builder op=ContentProviderOperation.newInsert(Data.CONTENT_URI)
                    .withValue(Data.MIMETYPE,mime);
            if(source==null)op.withValueBackReference(Data.RAW_CONTACT_ID,0);
            else op.withValue(Data.RAW_CONTACT_ID,source.rawId);
            if(type!=null)op.withValue(Data.DATA2,type);
            return op;
        }

        private ContentProviderOperation.Builder edit(Row row,String mime,boolean delete){
            if(row.readOnly)throw new IllegalStateException("Read-only data row");
            ContentProviderOperation.Builder op=delete?ContentProviderOperation.newDelete(Data.CONTENT_URI)
                    :ContentProviderOperation.newUpdate(Data.CONTENT_URI);
            return op.withSelection(ROW,new String[]{Long.toString(row.id),Long.toString(source.rawId),
                    mime,Long.toString(row.version)}).withExpectedCount(1);
        }

        void set(Field field,String old,String value){
            set(field,new String[]{old},new String[]{value});
        }

        void set(Field field,String[] old,String[] values){
            if(values.length!=field.columns.length)throw new IllegalArgumentException("Wrong field count");
            Row row=source==null?null:source.rows.get(field);
            ContentProviderOperation.Builder op=null;
            for(int i=0;i<values.length;i++){
                if(values[i].equals(old[i]))continue;
                // Structured fields may include extra unexposed components (department, PO box,
                // phonetic name). Only touch the edited columns and let Android format the row.
                if(values.length==1&&values[i].isEmpty()&&field!=Field.NAME){
                    ops.add(edit(row,field.mime,true).build());
                    return;
                }
                if(op==null)op=row==null?insert(field.mime,field.type):edit(row,field.mime,false);
                op.withValue(field.columns[i],values[i].isEmpty()?null:values[i]);
            }
            if(op==null)return;
            // Android rebuilds the formatted address from structured parts on edit.
            if(row!=null&&row.formattedOnly&&values[0].equals(old[0]))
                op.withValue(StructuredPostal.STREET,values[0]);
            if(field==Field.NAME&&values[0].isEmpty())
                op.withValue(StructuredName.GIVEN_NAME,null).withValue(StructuredName.MIDDLE_NAME,null)
                        .withValue(StructuredName.FAMILY_NAME,null).withValue(StructuredName.PREFIX,null)
                        .withValue(StructuredName.SUFFIX,null);
            ops.add(op.build());
        }

        void numbers(ContactCard before,ContactCard card){
            Map<Long,ContactCard.Tel> remaining=new HashMap<>();
            for(ContactCard.Tel tel:before.numbers)remaining.put(tel.rowId(),tel);
            for(ContactCard.Tel tel:card.numbers){
                if(tel.rowId()==0){
                    if(!tel.value.isEmpty())ops.add(insert(Phone.CONTENT_ITEM_TYPE,tel.type)
                            .withValue(Phone.NUMBER,tel.value).build());
                    continue;
                }
                ContactCard.Tel old=remaining.remove(tel.rowId());
                if(old==null)throw new IllegalArgumentException("Unknown or repeated phone row");
                if(old.value.equals(tel.value)&&old.type==tel.type)continue;
                Row row=source.phones.get(tel.rowId());
                if(tel.value.isEmpty()&&!old.value.isEmpty()){
                    ops.add(edit(row,Phone.CONTENT_ITEM_TYPE,true).build());
                    continue;
                }
                ContentProviderOperation.Builder op=edit(row,Phone.CONTENT_ITEM_TYPE,false);
                if(!old.value.equals(tel.value))op.withValue(Phone.NUMBER,tel.value);
                if(old.type!=tel.type){
                    op.withValue(Phone.TYPE,tel.type);
                    if(old.type==Phone.TYPE_CUSTOM)op.withValue(Phone.LABEL,null);
                }
                ops.add(op.build());
            }
            for(long id:remaining.keySet())ops.add(edit(source.phones.get(id),Phone.CONTENT_ITEM_TYPE,true).build());
        }
    }
}
