package dev.k770.nativeui.signature;

import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;

public final class SonySignatureApp implements SonyApp {
    enum Page {LIST, EDIT, MORE, PREVIEW, DELETE, EDIT_MORE, DRAFT_PREVIEW}
    private final SonyUi ui;
    private final SignatureStore store;
    private final SonyEditor editor=new SonyEditor();
    private Page page=Page.LIST;
    private int row,choice,scroll;
    private String revision="";

    public SonySignatureApp(SonyUi ui){
        this.ui=ui;
        store=new SignatureStore(ui.activity);
        editor.sentenceCase=editor.hashSeparators=true;
    }

    public String appId(){return "signature";}
    public boolean open(String id,Bundle args){
        if(!"Msg_Sett_Unified_Signature".equals(id))return false;
        list();
        return true;
    }

    private void list(){
        revision=store.revision();
        page=Page.LIST;
        row=choice=scroll=0;
        editor.set("");
    }

    private boolean draft(){
        return page==Page.EDIT || page==Page.EDIT_MORE || page==Page.DRAFT_PREVIEW;
    }

    public boolean drawsOverStatus(){return page==Page.PREVIEW || page==Page.DRAFT_PREVIEW;}

    public void draw(Canvas c)throws IOException{
        SignatureDisplay.draw(ui,c,page,row,choice,scroll,store.text(),store.enabled(),editor);
    }

    public boolean key(int key,int unicode,int repeat){
        if(!revision.equals(store.revision())){list();ui.invalidate();return true;}
        boolean accept=key==LSK || key==SELECT;
        boolean more=key==RSK || key==MENU;
        int direction=key==DOWN?1:key==UP?-1:0;
        if(repeat>0 && (accept || more || key==BACK))return true;
        boolean exists=!store.text().isEmpty();
        switch(page){
            case LIST:
                if(key==BACK)ui.exit();
                else if(direction!=0){
                    int count=exists?3:2;
                    row=(row+direction+count)%count;
                }else if(row==2 && more){choice=0;page=Page.MORE;}
                else if(row==2 && key==CLEAR)page=Page.DELETE;
                else if(accept && row==0 && !exists){editor.set("");page=Page.EDIT;}
                else if(accept && row!=0){
                    store.write(store.text(),row==2);
                    revision=store.revision();
                }
                break;
            case EDIT:
                if(key==BACK)list();
                else if(more){editor.commit();choice=0;page=Page.EDIT_MORE;}
                else if(accept){
                    if(editor.text.codePoints().anyMatch(cp->!Character.isWhitespace(cp))){
                        store.write(editor.text,!exists || store.enabled());
                        list();
                    }
                }else editor.key(key,unicode,repeat);
                break;
            case EDIT_MORE:
                if(key==BACK || more)page=Page.EDIT;
                else if(direction!=0)choice=1-choice;
                else if(accept){
                    if(choice==0){scroll=0;page=Page.DRAFT_PREVIEW;}
                    else list();
                }
                break;
            case MORE:
                if(key==BACK || more)page=Page.LIST;
                else if(direction!=0)choice=(choice+direction+3)%3;
                else if(accept){
                    if(choice==0){editor.set(store.text());page=Page.EDIT;}
                    else if(choice==1)page=Page.DELETE;
                    else{scroll=0;page=Page.PREVIEW;}
                }
                break;
            case PREVIEW:
            case DRAFT_PREVIEW:
                if(accept || key==BACK || key==RSK){
                    if(page==Page.DRAFT_PREVIEW)page=Page.EDIT;
                    else list();
                }else if(direction!=0){
                    int last=Math.max(0,SignatureDisplay.lines(ui,draft()?editor.text:store.text()).size()-10);
                    scroll=Math.max(0,Math.min(last,scroll+direction));
                }
                break;
            case DELETE:
                if(key==BACK || key==RSK)page=Page.LIST;
                else if(accept){store.write("",false);list();}
                break;
        }
        ui.invalidate();
        return true;
    }

    public void pause(){editor.commit();}
    public void resume(){if(!revision.equals(store.revision()))list();}
    public Bundle save(){
        Bundle b=new Bundle();
        b.putString("revision",revision);
        b.putString("page",page.name());
        b.putInt("row",row);
        b.putInt("choice",choice);
        b.putInt("scroll",scroll);
        if(draft())b.putBundle("editor",editor.save());
        return b;
    }

    public void restore(Bundle b){
        list();
        if(b==null || !revision.equals(b.getString("revision")))return;
        try{page=Page.valueOf(b.getString("page","LIST"));}
        catch(IllegalArgumentException invalid){return;}
        row=Math.max(0,Math.min(store.text().isEmpty()?1:2,b.getInt("row")));
        if(!draft() && page!=Page.LIST && row!=2){list();return;}
        choice=Math.max(0,Math.min(page==Page.EDIT_MORE?1:2,b.getInt("choice")));
        scroll=Math.max(0,Math.min(4000,b.getInt("scroll")));
        if(draft()){
            if(b.getBundle("editor")==null){list();return;}
            editor.restore(b.getBundle("editor"));
            editor.numeric=false;
            editor.sentenceCase=editor.hashSeparators=true;
            editor.maximum=4000;
            if(editor.text.length()>editor.maximum)list();
        }
    }
}
