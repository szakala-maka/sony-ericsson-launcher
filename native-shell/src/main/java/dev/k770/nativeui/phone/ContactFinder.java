package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import dev.k770.nativeui.AppSearch;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import static dev.k770.nativeui.SonyApp.*;

/** A separate multi-digit search keeps the original one-key jump in Contacts intact. */
final class ContactFinder {
    private static final class Entry {
        final PhoneData.Contact contact;
        final AppSearch name;
        final List<String> numbers=new ArrayList<>();
        Entry(PhoneData.Contact contact){
            this.contact=contact;name=new AppSearch(contact.name,"");
            for(PhoneData.Number n:contact.numbers)numbers.add(n.value.replaceAll("[^0-9]",""));
        }
        int score(String query){
            int best=name.rank(query);
            if(best<0)best=Integer.MAX_VALUE;
            for(String n:numbers){
                int pos=n.indexOf(query);
                if(pos>=0)best=Math.min(best,n.equals(query)?0:pos==0?3:10);
            }
            return best;
        }
    }
    private final SonyUi ui;
    private final PhoneData worker;
    private final Consumer<PhoneData.Contact> choose;
    private final Runnable exit;
    private final List<Entry> index=new ArrayList<>(),matches=new ArrayList<>();
    private final List<String> names=new ArrayList<>();
    private int row,generation;
    private String query="",status="";
    ContactFinder(SonyUi ui,PhoneData worker,Consumer<PhoneData.Contact> choose,Runnable exit){
        this.ui=ui;this.worker=worker;this.choose=choose;this.exit=exit;
    }
    void close(){generation++;query=status="";index.clear();matches.clear();names.clear();row=0;}
    void open(List<PhoneData.Contact> contacts){close();refresh(contacts);}
    void refresh(List<PhoneData.Contact> contacts){
        long keep=row<matches.size()?matches.get(row).contact.id:-1;
        int token=++generation;
        ArrayList<PhoneData.Contact> current=new ArrayList<>(contacts);
        index.clear();matches.clear();names.clear();status="Searching...";
        worker.submit(()->{
            ArrayList<Entry> entries=new ArrayList<>();
            for(PhoneData.Contact contact:current)entries.add(new Entry(contact));
            return entries;
        },(entries,error)->{
            if(token!=generation)return;
            status=error==null?"":error;
            if(entries!=null)index.addAll(entries);
            filter(keep);ui.invalidate();
        });
    }
    private void filter(long keep){
        matches.clear();names.clear();row=0;
        List<List<Entry>> order=new ArrayList<>();
        for(int i=0;i<13;i++)order.add(new ArrayList<>());
        for(Entry item:index){
            int rank=item.score(query);
            if(rank<order.size())order.get(rank).add(item);
        }
        for(List<Entry> part:order)for(Entry item:part){
            if(item.contact.id==keep)row=names.size();
            matches.add(item);
            names.add(item.contact.name.isEmpty()?"No name":item.contact.name);
        }
    }
    void key(int key,int unicode,int repeat){
        if(key==BACK||key==RSK){exit.run();return;}
        if(key==UP||key==DOWN){
            if(!matches.isEmpty())row=Math.floorMod(row+(key==UP?-1:1),matches.size());
        }else if(key==SELECT||key==LSK){
            if(repeat==0&&row<matches.size())choose.accept(matches.get(row).contact);
        }else if(key==CLEAR&&!query.isEmpty()){
            query=query.substring(0,query.offsetByCodePoints(query.length(),-1));filter(-1);
        }else if(repeat==0&&query.length()<32&&Character.isLetterOrDigit(unicode)){
            query+=new String(Character.toChars(unicode));filter(-1);
        }
    }
    void draw(Canvas c)throws IOException{
        String title=query.isEmpty()?"Search":query;
        if(matches.isEmpty())ui.message(c,title,status.isEmpty()?"No matches":status,0,"",ui.text("Back"));
        else ui.list(c,title,names,row,ui.text("Select"),ui.text("Back"));
    }
}
