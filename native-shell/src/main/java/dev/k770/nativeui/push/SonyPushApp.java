package dev.k770.nativeui.push;

import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class SonyPushApp implements SonyApp {
    private enum Page {ROOT,MODE,SENDERS,LIST,TYPE,EDIT,REMOVE,INBOX,CONSENT,PENDING,READ,DELETE,ERROR}
    private static final String[] MODES={"Always","Always ask","Never"};
    private static final String[] SENDERS={"All senders","Only from..."};
    private static final String[] TYPES={"Service centre","IP address"};
    private final SonyUi ui;
    private final PushStore store;
    private final SonyEditor editor=new SonyEditor();
    private Page page=Page.ROOT;
    private boolean root,ip;
    private int section,row,scroll;
    private long messageId;
    private String selected="";
    private List<String> entries;
    private List<Long> messages;
    public SonyPushApp(SonyUi ui){this(ui,new PushStore(ui.activity));}
    SonyPushApp(SonyUi ui,PushStore store){this.ui=ui;this.store=store;refresh();}
    @Override public String appId(){return "push";}
    @Override public boolean open(String id,Bundle args){
        if(!"Msg_Sett_WapPush".equals(id)&&!"Msg_Sett_WapPush_AllowPush".equals(id)
                &&!"Msg_Sett_WapPush_AcceptFrom".equals(id))return false;
        root="Msg_Sett_WapPush".equals(id);section="Msg_Sett_WapPush_AcceptFrom".equals(id)?1:0;
        row=scroll=0;messageId=0;selected="";refresh();
        if(root)page=Page.ROOT;else enter();
        return true;
    }
    private void refresh(){entries=store.entries();messages=store.messages();}
    private void enter(){
        page=section==0?Page.MODE:Page.SENDERS;
        row=section==0?store.mode():(store.restricted()?1:0);
    }
    private void leave(){if(root)page=Page.ROOT;else ui.exit();}
    private void inbox(){refresh();page=Page.INBOX;row=scroll=0;}
    private void directory(){refresh();page=Page.LIST;row=0;}
    private void radios(Canvas c,String title,String[] names,int current,String right)throws IOException{
        int[] icons=new int[names.length];
        for(int i=0;i<icons.length;i++)icons[i]=i==current?58914:60983;
        ui.choiceRows(c,title,names,icons,row,0,"Select",right,"");
    }
    private String display(String entry){return entry.substring(entry.indexOf(':')+1);}
    private String summary(){return store.enabled()?"Stop receiving":"Enable inbox";}
    @Override public void draw(Canvas c)throws IOException{
        switch(page){
            case ROOT:
                ui.settingsPairs(c,"Push",Arrays.asList("Allow push msg","Accept msg from"),
                        Arrays.asList(MODES[store.mode()],SENDERS[store.restricted()?1:0]),section,"Select","Back");break;
            case MODE:radios(c,"Allow push msg",MODES,store.mode(),"Inbox");break;
            case SENDERS:radios(c,"Accept msg from",SENDERS,store.restricted()?1:0,row==1?"Edit":"");break;
            case TYPE:ui.choiceRows(c,"New address",TYPES,new int[2],row,0,"Select","","");break;
            case LIST:{
                List<String> names=new ArrayList<>();names.add("New address");
                for(String e:entries)names.add(display(e));
                ui.list(c,"Only from...",names,row,row==0?"Add":"Delete","Back");break;
            }
            case EDIT:
                ui.smallEditor(c,ip?"IP address":"Service centre",ip?"Gateway address:":"Number:",
                        editor,"OK",ip?"Dot":"+",ip?60193:60185);break;
            case REMOVE:ui.areaDelete(c,display(selected));break;
            case ERROR:ui.message(c,"New address","Enter a unique "+(ip?"IPv4 address":"service centre number")+
                    ". Up to 32 addresses can be saved.",0,"OK","");break;
            case INBOX:{
                List<String> names=new ArrayList<>();names.add(summary());
                if(messageId!=0)names.add("Pending request");
                for(long slot:messages)names.add(store.message(slot).replace('\n',' '));
                ui.list(c,"Push inbox",names,row,"Select","Back");break;
            }
            case CONSENT:
                ui.message(c,"Push inbox",store.enabled()?"Stop saving new service indications?":
                    "Store service indications locally? Requires Android SMS access and carrier support. Links stay inactive.",0,"Yes","No");break;
            case PENDING:
                ui.message(c,"Push inbox","Keep the pending service indication? No discards it.",0,"Yes","No");break;
            case READ:ui.message(c,"Push message",store.message(messageId),scroll,"Delete","Back");break;
            case DELETE:ui.message(c,"Push inbox","Delete this push message?",0,"Yes","No");break;
        }
    }
    private void showInbox(){inbox();messageId=store.pending();}
    private void edit(){
        ip=row==1;page=Page.EDIT;editor.numeric=true;editor.maximum=ip?15:21;editor.set("");
    }
    private void input(int key,int unicode,int repeat){
        if(key==BACK){page=Page.TYPE;return;}
        if(key==LSK||key==SELECT){
            if(store.add(ip,editor.text))directory();else page=Page.ERROR;
        }else if(ip&&(key==RSK||unicode=='*'||unicode=='.')){
            if(repeat==0)editor.insertText(".");
        }else if(!ip&&(key==RSK||unicode=='+')){
            if(editor.cursor==0&&!editor.text.startsWith("+"))editor.insertText("+");
        }else if(unicode==0||unicode>='0'&&unicode<='9')editor.key(key,unicode,repeat);
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==END){ui.exit();return true;}
        boolean accept=key==SELECT||key==LSK,back=key==BACK||key==RSK;
        if(repeat!=0&&(accept||key==RSK))return true;
        int delta=key==UP?-1:key==DOWN?1:0;
        switch(page){
            case ROOT:
                if(delta!=0)section=1-section;else if(accept)enter();else if(back)ui.exit();break;
            case MODE:
                if(delta!=0)row=(row+3+delta)%3;
                else if(key==RSK||key==MENU)showInbox();
                else if(key==BACK)leave();else if(accept){store.mode(row);leave();}break;
            case SENDERS:
                if(delta!=0)row=1-row;
                else if(key==BACK)leave();
                else if(accept){store.restricted(row==1);if(row==1)directory();else leave();}
                else if(key==RSK&&row==1)directory();break;
            case LIST:
                if(delta!=0)row=(row+entries.size()+1+delta)%(entries.size()+1);
                else if(back)enter();
                else if(accept&&row==0)page=Page.TYPE;
                else if((accept||key==CLEAR)&&row>0){selected=entries.get(row-1);page=Page.REMOVE;}break;
            case TYPE:
                if(delta!=0)row=1-row;else if(back)directory();else if(accept)edit();break;
            case EDIT:input(key,unicode,repeat);break;
            case ERROR:if(back||accept)page=Page.EDIT;break;
            case REMOVE:
                if(key==LSK){store.remove(selected);directory();}else if(back)directory();break;
            case INBOX:{
                int extra=messageId==0?0:1;
                if(delta!=0)row=Math.max(0,Math.min(messages.size()+extra,row+delta));
                else if(back)enter();
                else if(accept){
                    if(row==0)page=Page.CONSENT;
                    else if(extra==1&&row==1)page=Page.PENDING;
                    else{messageId=messages.get(row-1-extra);scroll=0;page=Page.READ;}
                }break;
            }
            case CONSENT:
                if(key==LSK){store.enable(!store.enabled());showInbox();}else if(back)showInbox();break;
            case PENDING:
                if(key==LSK||key==RSK){store.decide(messageId,key==LSK);showInbox();}
                else if(key==BACK)showInbox();break;
            case READ:
                if(back)showInbox();else if(key==LSK||key==CLEAR)page=Page.DELETE;
                else if(delta!=0)scroll=Math.max(0,Math.min(scroll+delta,Math.max(0,ui.wrap(store.message(messageId),20,230).size()-9)));break;
            case DELETE:
                if(key==LSK){store.delete(messageId);showInbox();}else if(back)page=Page.READ;break;
        }
        ui.invalidate();return true;
    }
    @Override public Bundle save(){
        Bundle b=new Bundle();b.putString("page",page.name());b.putBoolean("root",root);
        b.putInt("section",section);b.putInt("row",row);b.putBoolean("ip",ip);b.putBundle("editor",editor.save());
        return b;
    }
    @Override public void restore(Bundle b){
        if(b==null)return;
        refresh();section=b.getInt("section")==1?1:0;root=b.getBoolean("root");ip=b.getBoolean("ip");
        editor.restore(b.getBundle("editor"));
        try{page=Page.valueOf(b.getString("page","ROOT"));}catch(IllegalArgumentException ex){page=Page.ROOT;}
        row=Math.max(0,b.getInt("row"));
        switch(page){
            case PENDING:case DELETE:case READ:case INBOX:case CONSENT:showInbox();break;
            case LIST:case REMOVE:page=Page.LIST;row=Math.min(row,entries.size());break;
            case MODE:row=Math.min(row,2);break;
            default:row=Math.min(row,1);break;
        }
    }
}
