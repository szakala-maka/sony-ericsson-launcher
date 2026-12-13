package dev.k770.nativeui.mms;

import dev.k770.nativeui.SonyUi.FakeActivity;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** In-memory picture library for Messages controller tests. No Android files or media. */
public final class PictureTemplates {
    public static final List<Item> saved=new ArrayList<>();
    public static int deletes;
    public PictureTemplates(FakeActivity activity){}
    public static final class Item {
        public final String key,title;
        public final long revision;
        public final boolean stock;
        public Item(String key,String title,long revision,boolean stock){
            this.key=key;this.title=title;this.revision=revision;this.stock=stock;
        }
    }
    public static List<Item> stock(){
        List<Item> items=new ArrayList<>();
        items.add(new Item("stock-0","Good morning",0,true));
        items.add(new Item("stock-1","Good night",0,true));
        return items;
    }
    public List<Item> list()throws IOException{
        List<Item> items=new ArrayList<>(saved);items.addAll(stock());return items;
    }
    public void delete(Item item)throws IOException{
        if(item.stock)throw new AssertionError("Attempted stock deletion");
        deletes++;
        if(!saved.removeIf(current->current.key.equals(item.key)&&current.revision==item.revision))
            throw new IOException("Template changed. Reopen Templates.");
    }
}
