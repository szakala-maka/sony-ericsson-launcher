package dev.k770.nativeui.phone;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Mutable editor draft. Only the store attaches a provider snapshot. */
final class ContactCard {
    private static final ContactCard BLANK=new ContactCard();

    String name="", email="", web="", company="", title="", note="", birthday="";
    // Street, city, region, postal code, country.
    String[] home={"","","","",""}, work={"","","","",""};
    final List<Tel> numbers=new ArrayList<>();

    static final class Tel {
        String value;
        int type;
        private final long rowId;

        Tel(String value,int type){this(value,type,0);}
        Tel(String value,int type,long rowId){
            this.value=value;
            this.type=type;
            this.rowId=rowId;
        }
        long rowId(){return rowId;}
    }

    private final ContactCardStore.Source source;
    ContactCard(){this(null);}
    ContactCard(ContactCardStore.Source source){this.source=source;}
    ContactCardStore.Source source(){return source;}

    ContactCard copy(){
        ContactCard copy=new ContactCard(source);
        copy.name=name;
        copy.email=email;
        copy.web=web;
        copy.company=company;
        copy.title=title;
        copy.note=note;
        copy.birthday=birthday;
        copy.home=home.clone();
        copy.work=work.clone();
        for(Tel tel:numbers)copy.numbers.add(new Tel(tel.value,tel.type,tel.rowId));
        return copy;
    }

    boolean empty(){
        for(String s:new String[]{name,email,web,company,title,note,birthday})
            if(!s.trim().isEmpty())return false;
        for(String s:home)if(!s.trim().isEmpty())return false;
        for(String s:work)if(!s.trim().isEmpty())return false;
        for(Tel tel:numbers)if(!tel.value.trim().isEmpty())return false;
        return true;
    }

    boolean changed(){
        return source==null?!sameFields(BLANK):!source.matches(this);
    }

    boolean sameFields(ContactCard other){
        if(!name.equals(other.name)||!email.equals(other.email)||!web.equals(other.web)
                ||!company.equals(other.company)||!title.equals(other.title)
                ||!note.equals(other.note)||!birthday.equals(other.birthday)
                ||!Arrays.equals(home,other.home)||!Arrays.equals(work,other.work)
                ||numbers.size()!=other.numbers.size())return false;
        for(int i=0;i<numbers.size();i++){
            Tel a=numbers.get(i), b=other.numbers.get(i);
            if(a.rowId!=b.rowId||a.type!=b.type||!a.value.equals(b.value))return false;
        }
        return true;
    }
}
