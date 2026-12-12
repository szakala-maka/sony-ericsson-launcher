package dev.k770.nativeui.messages;

import java.util.ArrayList;
import java.util.Collections;
import java.text.Collator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Read-only recipient choices. Provider numbers remain independently selectable. */
final class MessageContacts {
    static final int MAX_ROWS=5000;
    static final class Number {
        final long dataId;final String value;
        Number(long id,String value){this.dataId=id;this.value=value;}
    }
    static final class Contact {
        final long id;final String name;final List<Number> numbers;
        Contact(long id,String name,List<Number> numbers){this.id=id;this.name=name;this.numbers=Collections.unmodifiableList(new ArrayList<>(numbers));}
    }
    static final class Builder {
        private final Map<Long,String> names=new LinkedHashMap<>();
        private final Map<Long,List<Number>> numbers=new LinkedHashMap<>();
        private int rows;
        void add(long contact,long data,String name,String value){
            String valid=MessageRules.recipient(value);if(contact<0||data<0||valid==null)return;
            List<Number> list=numbers.get(contact);if(list==null){list=new ArrayList<>();numbers.put(contact,list);names.put(contact,name==null?"":name);}
            for(Number prior:list)if(prior.dataId==data)return;
            if(++rows>MAX_ROWS)throw new IllegalStateException("Too many contact numbers. Refine contacts in Phone first.");
            list.add(new Number(data,valid));
        }
        List<Contact> build(){
            List<Contact> out=new ArrayList<>();
            for(Map.Entry<Long,List<Number>> row:numbers.entrySet()){
                List<Number> values=new ArrayList<>(row.getValue());values.sort((a,b)->Long.compare(a.dataId,b.dataId));
                out.add(new Contact(row.getKey(),names.get(row.getKey()),values));
            }
            Collator order=Collator.getInstance();order.setStrength(Collator.PRIMARY);
            out.sort((a,b)->{int name=order.compare(a.name.isEmpty()?a.numbers.get(0).value:a.name,b.name.isEmpty()?b.numbers.get(0).value:b.name);return name!=0?name:Long.compare(a.id,b.id);});
            return Collections.unmodifiableList(out);
        }
    }
    static List<Contact> filter(List<Contact> contacts,String input){
        String query=input==null?"":input.trim().toLowerCase(Locale.ROOT);List<Contact> out=new ArrayList<>();
        for(Contact contact:contacts){boolean found=query.isEmpty()||contact.name.toLowerCase(Locale.ROOT).contains(query)||t9(contact.name).contains(query);
            if(!found)for(Number number:contact.numbers)if(number.value.contains(query)){found=true;break;}
            if(found)out.add(contact);
        }return out;
    }
    private static String t9(String text){StringBuilder n=new StringBuilder();for(char c:text.toLowerCase(Locale.ROOT).toCharArray()){
        if(c>='a'&&c<='z')n.append(c<='c'?'2':c<='f'?'3':c<='i'?'4':c<='l'?'5':c<='o'?'6':c<='s'?'7':c<='v'?'8':'9');else if(c>='0'&&c<='9')n.append(c);
    }return n.toString();}
    private MessageContacts(){}
}
