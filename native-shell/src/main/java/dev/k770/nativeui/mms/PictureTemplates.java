package dev.k770.nativeui.mms;

import android.content.Context;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Template keys never name paths. The two built-in cards are immutable. */
public final class PictureTemplates {
    private static final String[] NAMES={"Good morning","Good night"};
    private final Context context;
    private final File folder;
    public PictureTemplates(Context context){
        this.context=context.getApplicationContext();
        folder=new File(context.getFilesDir(),"mms-templates");
    }
    public static final class Item {
        public final String key,title;
        public final long revision;
        public final boolean stock;
        private Item(String key,String title,long revision,boolean stock){
            this.key=key;this.title=title;this.revision=revision;this.stock=stock;
        }
    }
    public static List<Item> stock(){
        List<Item> items=new ArrayList<>();
        for(int i=0;i<NAMES.length;i++)items.add(new Item("stock-"+i,NAMES[i],0,true));
        return items;
    }
    /** Called on a worker. Bound the folder before opening any records and retain only labels. */
    public List<Item> list()throws IOException{
        synchronized(MmsBackendLock.LOCK){
            List<Item> result=new ArrayList<>();
            if(folder.exists()){
                MmsStore store=new MmsStore(folder);
                String[] files=files();
                for(String f:files){
                    MmsMessage m=store.load(f.substring(0,f.length()-4));
                    result.add(new Item(m.id,m.subject,m.created,false));
                }
                result.sort((a,b)->Long.compare(b.revision,a.revision));
            }
            result.addAll(stock());return result;
        }
    }
    private String[] files()throws IOException{
        String[] result=folder.list((dir,name)->name.endsWith(".mms"));
        if(result==null||result.length>30)throw new IOException("Cannot list picture templates");
        return result;
    }
    private static MmsMessage checked(MmsStore store,String key,long revision)throws IOException{
        MmsMessage saved=store.load(key);
        if(saved.created!=revision||!"Draft".equals(saved.status)||saved.pending||saved.incoming)
            throw new IOException("Template changed. Reopen Templates.");
        return saved;
    }
    public void delete(Item item)throws IOException{
        if(item.stock)throw new IOException("Original template is read-only");
        synchronized(MmsBackendLock.LOCK){
            MmsStore store=new MmsStore(folder);
            checked(store,item.key,item.revision);store.delete(item.key);
        }
    }
    /** Copy content only. Never copy a recipient, provider state, transaction or draft ID. */
    private static MmsMessage content(MmsMessage source){
        MmsMessage copy=new MmsMessage();copy.slides.addAll(source.copy().slides);return copy;
    }
    MmsMessage open(String key,long revision)throws IOException{
        for(int i=0;i<NAMES.length;i++)if(("stock-"+i).equals(key)){
            return StockMms.load(context.getAssets(),i);
        }
        synchronized(MmsBackendLock.LOCK){
            return content(checked(new MmsStore(folder),key,revision));
        }
    }
    String save(MmsMessage source,String title,String replace,long revision)throws IOException{
        String name=title.replace('\n',' ').replace('\r',' ').replace('\u2029',' ').trim();
        if(name.isEmpty()||name.length()>64)throw new IOException("Enter a template title");
        if(source.slides.isEmpty()||source.payloadBytes()==0)throw new IOException("Add text, a picture or sound first");
        MmsMessage clean=content(source);clean.subject=name;
        synchronized(MmsBackendLock.LOCK){
            MmsStore store=new MmsStore(folder);
            if(!replace.isEmpty()){
                checked(store,replace,revision);
                clean.id=replace;clean.created=Math.max(clean.created,revision+1);
            }else if(files().length>=30)throw new IOException("30 picture templates maximum");
            store.saveDraft(clean,replace.isEmpty());return clean.id;
        }
    }
}
