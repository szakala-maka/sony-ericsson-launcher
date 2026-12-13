package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.mms.PictureTemplates;
import dev.k770.nativeui.mms.PictureTemplates.Item;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static dev.k770.nativeui.SonyApp.*;

/** Template edits are independent of the SMS journal. Only choosing Text message opens it. */
final class TemplatePanel {
    interface Host { void compose(String text); void done(boolean saved); }
    private enum Screen { LIST, ADD, MORE, PREVIEW, USE, DELETE, EDIT, DESTINATION, TITLE, TITLE_MORE }
    private final SonyUi ui;
    private final MessageRepository repo;
    private final MessageListView list;
    private final MessageReader reader;
    private final Host host;
    private final SonyEditor title=new SonyEditor(),text=new SonyEditor();
    private Screen screen;
    private List<String> bodies,titles;
    private List<Item> pictures;
    private String pendingKey;
    private int generation;
    private boolean deleting;
    private int row,choice,scroll,editing;
    private boolean copying;
    private String copied="";
    private String error="",original="",originalTitle="";
    TemplatePanel(SonyUi ui,MessageRepository repo,MessageListView list,MessageReader reader,Host host){
        this.ui=ui;this.repo=repo;this.list=list;this.reader=reader;this.host=host;
        title.maximum=64;text.maximum=4000;text.sentenceCase=true;text.hashSeparators=true;
    }
    void open(String source,String pictureKey){
        copied="";copying=source!=null;screen=copying?Screen.DESTINATION:Screen.LIST;
        row=choice=scroll=0;editing=-1;error=original=originalTitle="";
        text.set(source);title.set("");reload();
        pictures=PictureTemplates.stock();
        pendingKey=pictureKey;
        if(focusPicture(pictureKey))pendingKey=null;
    }
    private Item picture(){return row>bodies.size()?pictures.get(row-bodies.size()-1):null;}
    private String pictureKey(){
        Item current=picture();
        return current==null?pendingKey:current.key;
    }
    private boolean focusPicture(String key){
        if(key!=null)for(int i=0;i<pictures.size();i++)if(key.equals(pictures.get(i).key)){
            row=bodies.size()+1+i;return true;
        }
        return false;
    }
    void pause(){
        generation++;deleting=false;
        if((screen==Screen.MORE||screen==Screen.DELETE)&&picture()!=null)screen=Screen.LIST;
    }
    void resume(){
        if(copying)return;
        int request=++generation;
        MessageRepository.async(()->new PictureTemplates(ui.activity).list(),(items,problem)->{
            if(request!=generation)return;
            // Read the live selection. A key press may have superseded the return route.
            Item previous=picture();
            String key=pictureKey();
            pendingKey=null;
            pictures=items==null?PictureTemplates.stock():items;
            if(key!=null&&!focusPicture(key)){
                row=0;screen=Screen.LIST;
            }else if(previous!=null&&previous.revision!=picture().revision){
                screen=Screen.LIST;
            }
            if(problem!=null&&screen==Screen.LIST&&error.isEmpty())error=problem;
            ui.invalidate();
        });
    }
    private void deletePicture(Item item){
        if(item.stock)return;
        screen=Screen.LIST;deleting=true;
        int request=++generation;
        MessageRepository.async(()->{new PictureTemplates(ui.activity).delete(item);return null;},(ignored,problem)->{
            if(request!=generation)return;
            deleting=false;
            if(problem==null){
                pictures.remove(item);
                row=Math.min(row,bodies.size()+pictures.size());
            }else{error=problem;resume();}
            ui.invalidate();
        });
    }
    private void openPicture(Item item,boolean preview,boolean edit){
        Bundle args=new Bundle();
        if(item!=null){
            args.putString("pictureTemplate",item.key);args.putLong("revision",item.revision);
            args.putString("title",item.title);
        }
        if(preview)args.putBoolean("previewOnly",true);
        if(edit)args.putBoolean("templateEdit",true);
        screen=Screen.LIST;ui.open("MmsCompose",args);
    }
    private void reload(){
        bodies=repo.templates();titles=repo.templateTitles();
        row=Math.min(row,bodies.size());
    }
    private String t(String key){try{return ui.text(key);}catch(IOException missing){return key;}}
    private void rows(Canvas c)throws IOException{
        ArrayList<String> labels=new ArrayList<>(titles);
        labels.add(0,t("New template"));
        for(Item item:pictures)labels.add(item.title);
        int[] icons=new int[labels.size()];
        icons[0]=list.newTemplateIcon();
        Arrays.fill(icons,1,titles.size()+1,list.templateIcon());
        Arrays.fill(icons,titles.size()+1,icons.length,60780);
        list.draw(c,ui.label("MENU_MSG_TEMPLATES_TXT"),labels,Collections.nCopies(labels.size(),""),
                icons,row,t(row==0?"Add":"Use"),row==0?"":t("More"));
    }
    void draw(Canvas c)throws IOException{
        if(!error.isEmpty()){ui.message(c,t("Templates"),error,0,t("OK"),"");return;}
        switch(screen){
            case DESTINATION:ui.list(c,t("Save message"),Collections.singletonList(t("Templates")),0,t("Select"),"");break;
            case TITLE:case TITLE_MORE:
                ui.templateTitle(c,t("Title:"),title,t("OK"),t("More"));
                if(screen==Screen.TITLE_MORE)ui.messageMore(c,Arrays.asList(t("Clear"),t("Copy all"),t("Paste")),choice,t("Select"),"");
                break;
            case EDIT:ui.messageEditor(c,text,t("Save"),t("Cancel"));break;
            case PREVIEW:scroll=reader.draw(c,t("Template"),bodies.get(row-1),scroll,t("OK"),"");break;
            case ADD:
                rows(c);ui.popup(c,t("Add template"),Arrays.asList(t("Text"),t("Picture msg")),
                        choice,new int[]{60504,60776},t("Select"),"");break;
            case MORE:
                rows(c);ui.dimMessages(c);ui.messageMore(c,moreRows(),choice,t("Select"),"");break;
            case USE:
                rows(c);ui.popup(c,t("Write new"),Arrays.asList(t("Text message"),t("Picture msg"),t("Email")),
                        choice,new int[]{60504,60776,60749},t("Select"),"");break;
            case DELETE:rows(c);ui.messageDelete(c,"",t("Delete template?"),t("Yes"),t("No"));break;
            default:rows(c);
        }
    }
    private boolean stock(){return picture()!=null&&picture().stock;}
    private List<String> moreRows(){
        return stock()?Arrays.asList(t("Preview"),t("Edit template")):
                Arrays.asList(t("Preview"),t("Edit template"),t("Delete"));
    }
    private void edit(int index){
        editing=index;original=index<0?"":bodies.get(index);originalTitle=index<0?"":titles.get(index);
        text.set(original);title.set(originalTitle);screen=Screen.EDIT;
    }
    private void title(){
        if(text.text.trim().isEmpty()){error="Enter template text.";return;}
        if(text.text.length()>4000){error="Template exceeds 4000 characters.";return;}
        if(title.text.isEmpty()){
            String s=text.text.replace('\n',' ').replace('\r',' ').replace('\u2029',' ').trim();
            int end=Math.min(30,s.length());
            if(end>0&&Character.isHighSurrogate(s.charAt(end-1)))end--;
            title.set(s.substring(0,end));
        }
        screen=Screen.TITLE;
    }
    private boolean unchanged(int i,String old,String label){
        List<String> now=repo.templates(),names=repo.templateTitles();
        if(i>=0&&i<now.size()&&old.equals(now.get(i))&&label.equals(names.get(i)))return true;
        error="Templates changed. Please select again.";screen=Screen.LIST;reload();return false;
    }
    private void save(){
        if(editing>=0&&!unchanged(editing,original,originalTitle))return;
        try{repo.putTemplate(editing,title.text,text.text);}
        catch(IllegalArgumentException|IllegalStateException bad){error=MessageRepository.explain(bad);return;}
        if(copying){host.done(true);return;}
        reload();row=editing<0?bodies.size():editing+1;screen=Screen.LIST;
    }
    void key(int key,int unicode,int repeat){
        boolean ok=key==SELECT||key==LSK,back=key==BACK||key==END;
        if(deleting)return;
        if((ok||key==CLEAR&&screen!=Screen.TITLE&&screen!=Screen.EDIT||key==RSK||back)&&repeat!=0)return;
        if(!error.isEmpty()){if(ok||back||key==RSK)error="";return;}
        if(screen==Screen.TITLE_MORE){
            if(back||key==RSK)screen=Screen.TITLE;
            else if(key==UP||key==DOWN)choice=Math.floorMod(choice+(key==UP?-1:1),3);
            else if(ok){
                screen=Screen.TITLE;
                if(choice==0)title.set("");
                else if(choice==1)copied=title.text;
                else if(copied.isEmpty())error="Copy a title first.";
                else if(!title.insertText(copied))error="Title is too long.";
            }
            return;
        }
        if(screen==Screen.TITLE&&(key==RSK||key==MENU)){
            title.commit();choice=0;screen=Screen.TITLE_MORE;return;
        }
        if(screen==Screen.TITLE||screen==Screen.EDIT){
            SonyEditor field=screen==Screen.TITLE?title:text;
            if(ok){field.commit();if(screen==Screen.TITLE)save();else title();}
            else if(back||key==RSK){
                field.commit();screen=screen==Screen.EDIT?Screen.LIST:copying?Screen.DESTINATION:Screen.EDIT;
            }else field.key(key,unicode,repeat);
            return;
        }
        if(back||key==RSK&&screen!=Screen.LIST){
            if(screen==Screen.LIST||screen==Screen.DESTINATION)host.done(false);
            else screen=Screen.LIST;
            return;
        }
        int delta=key==UP?-1:key==DOWN?1:0;
        Item item=picture();
        switch(screen){
            case LIST:
                if(delta!=0||ok)pendingKey=null;
                if(delta!=0)row=Math.floorMod(row+delta,bodies.size()+pictures.size()+1);
                else if(row==0){if(ok){choice=0;screen=Screen.ADD;}}
                else if(key==CLEAR){if(!stock())screen=Screen.DELETE;}
                else if(ok&&item!=null)openPicture(item,false,false);
                else if(key==MENU||key==RSK||ok){choice=0;screen=ok?Screen.USE:Screen.MORE;}
                break;
            case ADD:case MORE:case USE:
                if(delta!=0)choice=Math.floorMod(choice+delta,screen==Screen.ADD?2:screen==Screen.MORE?moreRows().size():3);
                else if(ok&&screen==Screen.ADD){
                    if(choice==0)edit(-1);else openPicture(null,false,true);
                }
                else if(ok&&screen==Screen.MORE){
                    if(item!=null&&choice<2)openPicture(item,choice==0,choice==1);
                    else if(choice==1)edit(row-1);
                    else{scroll=0;screen=choice==0?Screen.PREVIEW:Screen.DELETE;}
                }else if(ok){
                    String value=bodies.get(row-1);screen=Screen.LIST;
                    if(choice==0)host.compose(value);
                    else{Bundle args=new Bundle();args.putString("body",value);ui.open(choice==1?"MmsCompose":"Msg_Email_WriteNew",args);}
                }
                break;
            case PREVIEW:if(ok)screen=Screen.LIST;else scroll=Math.max(0,scroll+delta);break;
            case DESTINATION:if(ok)title();break;
            case DELETE:
                if(ok&&item!=null)deletePicture(item);
                else if(ok&&unchanged(row-1,bodies.get(row-1),titles.get(row-1))){
                    repo.deleteTemplate(row-1);reload();screen=Screen.LIST;
                }
                break;
            default:break;
        }
    }
    Bundle state(){
        Bundle b=new Bundle();b.putString("screen",screen.name());b.putInt("row",row);b.putInt("scroll",scroll);
        b.putString("pictureTemplate",pictureKey());
        b.putInt("editing",editing);b.putBoolean("copying",copying);b.putString("original",original);
        b.putString("originalTitle",originalTitle);b.putBundle("text",text.save());b.putBundle("title",title.save());
        return b;
    }
    void restore(Bundle b){
        String key=b==null?null:b.getString("pictureTemplate");
        open(null,key);if(b==null)return;
        if(key==null)row=Math.max(0,Math.min(b.getInt("row"),bodies.size()));
        String saved=b.getString("screen","");
        if("TITLE_MORE".equals(saved))saved="TITLE";
        // Never reinstate a deletion prompt or a composer chooser over a reordered list.
        if("PREVIEW".equals(saved)&&row>0){screen=Screen.PREVIEW;scroll=b.getInt("scroll");}
        if(!"EDIT".equals(saved)&&!"TITLE".equals(saved)&&!"DESTINATION".equals(saved))return;
        screen=Screen.valueOf(saved);copying=b.getBoolean("copying");editing=b.getInt("editing",-1);
        text.restore(b.getBundle("text"));title.restore(b.getBundle("title"));
        original=b.getString("original","");originalTitle=b.getString("originalTitle","");
    }
}
