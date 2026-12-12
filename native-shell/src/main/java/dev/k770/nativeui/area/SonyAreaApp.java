package dev.k770.nativeui.area;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

public final class SonyAreaApp implements SonyApp {
    private static final String[] ROUTES={"Msg_Sett_CB_Subscriptions","Msg_Sett_CB_Reception",
            "Msg_Sett_CB_Language","Msg_Sett_CB_CellInfo"};
    private static final List<String> ROOT=Arrays.asList("Subscriptions","Reception","Language","Cell information");
    private static final List<String> LANG=Arrays.asList("Any language","English","T\u00fcrk\u00e7e",
            "\u0420\u0443\u0441\u0441\u043a\u0438\u0439","\u0627\u0644\u0639\u0631\u0628\u064a\u0629",
            "\u0423\u043a\u0440\u0430\u0457\u043d\u0441\u044c\u043a\u0430");
    private enum Page {ROOT,LIST,NUMBER,DESCRIPTION,MORE,INFO,DELETE,SWITCH,LANGUAGE,INDEX,NOTICE}
    private final SonyUi ui;
    private final AreaStore store;
    private final SonyEditor editor=new SonyEditor();
    private Page page=Page.ROOT,previous=Page.ROOT;
    private int section,row,choice;
    private boolean root,editing;
    private String number="",notice="";
    private List<String> ids;
    public SonyAreaApp(SonyUi ui){this(ui,ui.activity.getSharedPreferences("area-directory",0));}
    SonyAreaApp(SonyUi ui,SharedPreferences prefs){this.ui=ui;store=new AreaStore(prefs);}
    public String appId(){return "area";}
    public boolean open(String id,Bundle args){
        int index=Arrays.asList(ROUTES).indexOf(id);
        if(index<0&&!"Msg_Sett_CB".equals(id))return false;
        root=index<0;section=Math.max(0,index);number="";ids=store.numbers();row=choice=0;
        if(root)page=Page.ROOT;else enter();
        return true;
    }
    private void enter(){
        if(section==0){page=Page.LIST;row=0;}
        else if(section==2){page=Page.LANGUAGE;choice=0;}
        else{page=Page.SWITCH;choice=store.enabled(section==3)?0:1;}
    }
    private void back(){if(root)page=Page.ROOT;else ui.exit();}
    private void list(){
        ids=store.numbers();row=Math.max(0,ids.indexOf(number)+1);page=Page.LIST;
    }
    private void message(String text){previous=page;notice=text;page=Page.NOTICE;}
    private void editNumber(boolean index){
        editor.numeric=true;editor.sentenceCase=false;editor.maximum=3;editor.set("");
        page=index?Page.INDEX:Page.NUMBER;
    }
    private void describe(boolean existing){
        editing=existing;editor.numeric=false;editor.sentenceCase=true;editor.maximum=64;
        editor.set(existing?store.name(number):"");page=Page.DESCRIPTION;
    }
    private void drawList(Canvas c)throws IOException{
        int first=Math.max(0,row-6);
        String[] names=new String[Math.min(7,ids.size()+1-first)];
        int[] icons=new int[names.length];
        for(int i=0;i<names.length;i++){
            int pos=i+first;
            if(pos==0)names[i]="New subscription";
            else{
                String id=ids.get(pos-1);names[i]=store.name(id);
                icons[i]=store.marked(id)?58916:58912;
            }
        }
        ui.areaRows(c,"Subscriptions",names,icons,row-first,0,
                row==0?"Add":store.marked(number)?"Unmark":"Mark",row==0?"Index":"More");
    }
    @Override public void draw(Canvas c)throws IOException{
        switch(page){
            case ROOT:ui.list(c,"Area info",ROOT,section,"Edit","Back");break;
            case LIST:drawList(c);break;
            case NUMBER:case INDEX:
                ui.smallEditor(c,page==Page.NUMBER?"New subscription":"Index","Number:",editor,
                        page==Page.NUMBER?"Save":"Find","",60197);break;
            case DESCRIPTION:ui.emailFieldEditor(c,"Description:",editor,"Save","",false);break;
            case MORE:drawList(c);ui.areaMore(c,choice);break;
            case DELETE:drawList(c);ui.areaDelete(c,store.name(number));break;
            case INFO:ui.areaInfo(c,number,store.name(number),store.marked(number));break;
            case SWITCH:
                boolean on=store.enabled(section==3);
                ui.areaRows(c,ROOT.get(section),new String[]{"On","Off"},
                        new int[]{on?58914:60983,on?60983:58914},choice,0,"Select","");break;
            case LANGUAGE:
                int bits=store.languages();int[] icons=new int[LANG.size()];
                for(int i=0;i<icons.length;i++)icons[i]=(bits&(1<<i))!=0?58916:58912;
                ui.areaRows(c,"Language",LANG.toArray(new String[0]),icons,choice,bits&1,
                        icons[choice]==58916?"Unmark":"Mark","");break;
            case NOTICE:ui.message(c,"Area info",notice,0,"OK","");break;
        }
    }
    private void submitNumber(){
        String value=editor.text;
        if(!AreaStore.valid(value)){message("Enter three digits.");return;}
        if(page==Page.INDEX){
            if(!store.exists(value)){message("Number not found.");return;}
            number=value;list();return;
        }
        if(store.exists(value)){message("Already subscribed.");return;}
        number=value;describe(false);
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==END){ui.exit();return true;}
        boolean accept=key==SELECT||key==LSK;
        if(repeat!=0&&(accept||key==RSK||key==CLEAR&&page==Page.LIST))return true;
        int delta=key==UP?-1:key==DOWN?1:0;
        switch(page){
            case ROOT:
                if(delta!=0)section=(section+delta+4)%4;
                else if(accept)enter();else if(key==BACK||key==RSK)ui.exit();break;
            case LIST:
                if(delta!=0){
                    row=(row+ids.size()+1+delta)%(ids.size()+1);
                    number=row==0?"":ids.get(row-1);
                }else if(key==BACK)back();
                else if(key==CLEAR&&row>0)page=Page.DELETE;
                else if(key==RSK||key==MENU){
                    if(row==0)editNumber(true);else{choice=0;page=Page.MORE;}
                }else if(accept){
                    if(row==0)editNumber(false);else store.mark(number,!store.marked(number));
                }
                break;
            case NUMBER:case DESCRIPTION:case INDEX:
                if(key==BACK){if(page!=Page.DESCRIPTION||!editing)number="";list();}
                else if(accept){
                    editor.commit();
                    if(page!=Page.DESCRIPTION)submitNumber();
                    else if(store.put(number,editor.text,editing))list();
                    else message("Enter a description for a valid subscription.");
                }else if(page==Page.DESCRIPTION||unicode>='0'&&unicode<='9'||unicode==0)
                    editor.key(key,unicode,repeat);
                break;
            case MORE:
                if(delta!=0)choice=(choice+3+delta)%3;
                else if(key==BACK||key==RSK)list();
                else if(accept){if(choice==1)describe(true);else page=choice==0?Page.INFO:Page.DELETE;}
                break;
            case DELETE:
                if(key==LSK){store.delete(number);number="";list();}
                else if(key==BACK||key==RSK)list();break;
            case INFO:if(accept||key==BACK||key==RSK)list();break;
            case SWITCH:
                if(delta!=0)choice=1-choice;
                else if(accept){store.enable(section==3,choice==0);back();}
                else if(key==BACK||key==RSK)back();break;
            case LANGUAGE:
                if(delta!=0&&store.languages()!=1)choice=(choice+LANG.size()+delta)%LANG.size();
                else if(accept)store.toggle(choice);
                else if(key==BACK||key==RSK)back();break;
            case NOTICE:if(accept||key==BACK||key==RSK)page=previous;break;
        }
        ui.invalidate();return true;
    }
    public Bundle save(){
        Bundle b=new Bundle();b.putString("page",page.name());b.putString("previous",previous.name());
        b.putString("notice",notice);b.putBoolean("root",root);b.putInt("section",section);
        b.putInt("choice",choice);b.putString("number",number);b.putBoolean("editing",editing);
        b.putBundle("editor",editor.save());return b;
    }
    public void restore(Bundle b){
        if(b==null)return;
        root=b.getBoolean("root");section=Math.min(3,Math.max(0,b.getInt("section")));
        number=b.getString("number","");editing=b.getBoolean("editing");list();
        try{
            previous=Page.valueOf(b.getString("previous","LIST"));
            page=Page.valueOf(b.getString("page","LIST"));
        }catch(IllegalArgumentException invalid){page=Page.LIST;}
        notice=b.getString("notice","");editor.restore(b.getBundle("editor"));
        Page effective=page==Page.NOTICE?previous:page;
        if(effective==Page.DELETE||((effective==Page.MORE||effective==Page.INFO||
                effective==Page.DESCRIPTION&&editing)&&!store.exists(number)))page=Page.LIST;
        int max=effective==Page.LANGUAGE&&store.languages()!=1?5:effective==Page.MORE?2:effective==Page.SWITCH?1:0;
        choice=Math.min(max,Math.max(0,b.getInt("choice")));
    }
}
