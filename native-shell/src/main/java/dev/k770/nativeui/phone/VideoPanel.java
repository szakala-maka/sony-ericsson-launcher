package dev.k770.nativeui.phone;

import android.app.Activity;
import android.content.ComponentName;
import android.graphics.Canvas;
import dev.k770.nativeui.AppSearch;
import dev.k770.nativeui.NativeAndroidBridge;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.messages.MmsRecipientPicker;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static dev.k770.nativeui.SonyApp.*;

/** Organizer > Video call. No path through the voice call or USSD controller. */
final class VideoPanel {
    enum Page { CLOSED, HOME, NUMBER, CONTACTS, REVIEW, INFO, APPS, PICK, DETAIL, REMOVE, NOTICE }
    private static final int LIMIT=6;
    static final class Entry {
        final String id,label;
        final AppSearch search;
        int rank;
        Entry(String id,String label){
            this.id=id;
            this.label=label;
            search=new AppSearch(label,ComponentName.unflattenFromString(id).getPackageName());
        }
    }

    /** Only dial() takes recipient data. Application shortcuts use the normal launcher entry. */
    static class Android {
        private final Activity host;
        Android(Activity host){this.host=host;}
        ComponentName target(){return VideoDialer.target(host);}
        String label(ComponentName target){
            try{
                CharSequence name=host.getPackageManager().getActivityInfo(target,0).loadLabel(host.getPackageManager());
                if(name!=null)return name.toString().replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
            }catch(Exception ignored){}
            return target.getPackageName();
        }
        String status(){return VideoDialer.status(host);}
        boolean dial(ComponentName expected,String number){return VideoDialer.open(host,expected,number);}
        List<Entry> catalog(){
            List<Entry> entries=new ArrayList<>();
            for(NativeAndroidBridge.App app:new NativeAndroidBridge(host).apps())
                entries.add(new Entry(app.componentId,app.label));
            return entries;
        }
        boolean launch(String id){
            for(NativeAndroidBridge.App app:new NativeAndroidBridge(host).apps())
                if(app.componentId.equals(id))return app.launch();
            return false;
        }
        String load(){return host.getSharedPreferences("video_apps",0).getString("components","");}
        void save(String value){host.getSharedPreferences("video_apps",0).edit().putString("components",value).apply();}
    }

    private final SonyUi ui;
    private final Android android;
    private final VideoCallView view;
    private final MmsRecipientPicker contacts;
    private Page page=Page.CLOSED,previous;
    private int row,cursor,app,pick,scroll;
    private boolean presented;
    private String number="",query="",body="",dialer="";
    private ComponentName target;
    private List<Entry> catalog=Collections.emptyList();
    private final List<String> pinned=new ArrayList<>();
    private final List<Entry> matches=new ArrayList<>();

    VideoPanel(SonyUi ui,Android android,MmsRecipientPicker.Source source){
        this.ui=ui;
        this.android=android;
        view=new VideoCallView(ui);
        contacts=new MmsRecipientPicker(ui,new MmsRecipientPicker.Host(){
            public void selected(String raw){
                if(page!=Page.CONTACTS)return;
                number=VideoDialer.number(raw);
                cursor=number.length();
                if(number.isEmpty())notice(Page.HOME,"Choose a regular phone number.");
                else show(Page.NUMBER);
            }
            public void cancel(){if(page==Page.CONTACTS)show(Page.HOME);}
        },source);
    }
    private String t(String key){return VideoCallLabels.text(ui,key);}
    private void show(Page next){
        page=next;scroll=0;presented=false;
        if(next!=Page.REVIEW){target=null;dialer="";}
        ui.invalidate();
    }
    private void notice(Page back,String message){previous=back;body=message;show(Page.NOTICE);}
    void open(){close();show(Page.HOME);}
    void fromDial(String input){
        open();
        number=VideoDialer.number(input);cursor=number.length();
        if(number.isEmpty()&&!input.isEmpty())notice(Page.HOME,"Choose a regular phone number.");
        else show(Page.NUMBER);
    }
    void interrupt(){
        presented=false;
        if(page==Page.REVIEW)show(Page.NUMBER);
    }
    void close(){
        contacts.close();page=Page.CLOSED;presented=false;target=null;
        number=query=body=dialer="";row=cursor=pick=app=0;
        catalog=Collections.emptyList();matches.clear();pinned.clear();
    }
    void destroy(){contacts.destroy();}
    void pause(){
        interrupt();
        if(page==Page.CONTACTS)contacts.pause();
        if(page==Page.REMOVE||page==Page.DETAIL||page==Page.PICK)show(Page.APPS);
    }
    void resume(){
        if(page==Page.CONTACTS)contacts.resume();
        if(page==Page.APPS)apps();
    }
    private Entry find(String id){
        for(Entry entry:catalog)if(entry.id.equals(id))return entry;
        return null;
    }
    private String name(String id){
        Entry item=find(id);
        return item!=null?item.label:"Missing: "+ComponentName.unflattenFromString(id).getPackageName();
    }
    private void apps(){
        pinned.clear();
        for(String id:android.load().split("\n")){
            if(pinned.size()==LIMIT)break;
            if(ComponentName.unflattenFromString(id)!=null&&!pinned.contains(id))pinned.add(id);
        }
        try{catalog=android.catalog();}catch(RuntimeException unavailable){catalog=Collections.emptyList();}
        app=Math.min(app,pinned.size());
        show(Page.APPS);
    }
    private void filter(){
        matches.clear();
        for(Entry entry:catalog){
            if(!pinned.contains(entry.id)&&(entry.rank=entry.search.rank(query))>=0)matches.add(entry);
        }
        Collections.sort(matches,(a,b)->Integer.compare(a.rank,b.rank));
        pick=0;presented=false;
    }
    private void review(){
        if(number.isEmpty()||!number.equals(VideoDialer.number(number))){
            notice(Page.NUMBER,"Enter 3 to 20 digits. Use * at the start for +.");return;
        }
        target=android.target();
        if(target==null){notice(Page.NUMBER,"No external system dialer. Choose Video apps to open a calling app.");return;}
        dialer=android.label(target);
        show(Page.REVIEW);
    }
    private void edit(int key,int ch){
        if(key==LEFT)cursor=Math.max(0,cursor-1);
        else if(key==RIGHT)cursor=Math.min(number.length(),cursor+1);
        else if(key==CLEAR&&cursor>0){
            number=number.substring(0,cursor-1)+number.substring(cursor);cursor--;
        }else if((ch=='*'||ch=='+')&&cursor==0&&!number.startsWith("+")){
            number="+"+number;cursor++;
        }else if(ch>='0'&&ch<='9'&&number.length()<(number.startsWith("+")?21:20)&&
                (cursor>0||!number.startsWith("+"))){
            number=number.substring(0,cursor)+(char)ch+number.substring(cursor);cursor++;
        }
    }
    private static int move(int index,int step,int size){return size==0?0:(index+size+step)%size;}

    void key(int key,int ch,int repeat){
        if(page==Page.CLOSED)return;
        int step=key==DOWN?1:key==UP?-1:0;
        if(page==Page.NUMBER&&repeat==1&&ch=='0'&&cursor==1&&number.startsWith("0")){
            number="+"+number.substring(1);ui.invalidate();return;
        }
        if(repeat>0&&step==0&&key!=LEFT&&key!=RIGHT&&key!=CLEAR)return;
        boolean back=key==BACK||key==RSK,ok=key==LSK||key==SELECT;
        boolean confirmed=presented&&ok&&ui.activity.hasWindowFocus();
        switch(page){
            case HOME:
                if(back){close();ui.exit();return;}
                if(step!=0)row=move(row,step,4);
                else if(ok){
                    if(row==0)show(Page.NUMBER);
                    else if(row==1){show(Page.CONTACTS);contacts.open();}
                    else if(row==2)apps();
                    else {
                        body=t("Enter a number or select a contact to call.")+"\n"+
                                "Hold 0 for +. Open the dialer and confirm video there. "+
                                "The Sony in-call screen handles audio only.\n"+android.status()+
                                "\nVideo apps opens your chosen app without sharing a number.";
                        show(Page.INFO);
                    }
                }else if(ch>='0'&&ch<='9'||ch=='+'||ch=='*'){
                    number="";cursor=row=0;show(Page.NUMBER);edit(key,ch);
                }
                break;
            case NUMBER:
                if(back){number="";cursor=0;show(Page.HOME);}
                else if(ok||key==CALL)review();
                else if(ch=='#'||ch=='*'&&cursor!=0){
                    number="";cursor=0;notice(Page.NUMBER,"Service codes cannot be used for video calls.");
                }else edit(key,ch);
                break;
            case CONTACTS:contacts.key(key,ch,repeat);break;
            case REVIEW:
                if(back)show(Page.NUMBER);
                else if(confirmed){
                    ComponentName expected=target;
                    show(Page.NUMBER);
                    if(!android.dial(expected,number))
                        notice(Page.NUMBER,"Cannot open this number in the selected dialer. For emergencies use Android's emergency dialer.");
                }
                break;
            case APPS:
                if(key==RSK&&app<pinned.size()){show(Page.REMOVE);break;}
                if(back){show(Page.HOME);break;}
                if(step!=0){app=move(app,step,pinned.size()+1);presented=false;}
                else if(app==pinned.size()&&ok){
                    if(app==LIMIT)notice(Page.APPS,"Remove an app before adding another.");
                    else{query="";filter();show(Page.PICK);}
                }else if(confirmed){
                    presented=false;
                    if(!android.launch(pinned.get(app)))notice(Page.APPS,"App unavailable. Remove its shortcut or reinstall the app.");
                }
                break;
            case PICK:
                if(back)show(Page.APPS);
                else if(step!=0){pick=move(pick,step,matches.size());presented=false;}
                else if(ok&&presented&&!matches.isEmpty()){
                    Entry choice=matches.get(pick);
                    body="Add to Video apps?\n"+choice.label+"\n"+choice.id+"\nNo number will be shared.";
                    show(Page.DETAIL);
                }else if(key==CLEAR&&!query.isEmpty()){
                    query=query.substring(0,query.offsetByCodePoints(query.length(),-1));filter();
                }else if(Character.isLetterOrDigit(ch)&&query.length()<32){
                    query+=new String(Character.toChars(ch));filter();
                }
                break;
            case DETAIL:
                if(back)show(Page.PICK);
                else if(confirmed){
                    pinned.add(matches.get(pick).id);
                    android.save(String.join("\n",pinned));app=pinned.size()-1;show(Page.APPS);
                }
                break;
            case REMOVE:
                if(back)show(Page.APPS);
                else if(confirmed){
                    pinned.remove(app);android.save(String.join("\n",pinned));show(Page.APPS);
                }
                break;
            case NOTICE:case INFO:
                if(back||ok)show(page==Page.INFO?Page.HOME:previous);
                break;
            default:break;
        }
        if(step!=0&&(page==Page.INFO||page==Page.DETAIL||page==Page.NOTICE))
            scroll=Math.max(0,Math.min(scroll+step,ui.wrap(body,20,230).size()-9));
        ui.invalidate();
    }

    void draw(Canvas c)throws IOException{
        String title=t("Video call"),back=t("Back");
        switch(page){
            case HOME:
                view.menu(c,title,new String[]{t("Enter phone no."),t("Contacts"),"Video apps",t("Info")},row,t("Select"),back);
                break;
            case NUMBER:view.dial(c,title,number,cursor,t("Continue"),back);break;
            case CONTACTS:contacts.draw(c);break;
            case REVIEW:view.review(c,title,number,dialer,t("Open"),t("Edit"));break;
            case APPS:{
                List<String> rows=new ArrayList<>();
                for(String id:pinned)rows.add(name(id));
                rows.add("Add app");
                boolean shortcut=app<pinned.size();
                ui.list(c,"Video apps",rows,app,t(shortcut?"Open":"Add"),t(shortcut?"Remove":"Back"));
                break;
            }
            case PICK:{
                List<String> rows=new ArrayList<>();
                for(Entry item:matches)rows.add(item.label);
                ui.list(c,query.isEmpty()?"Choose app":query,rows.isEmpty()?Collections.singletonList("No matching apps"):rows,
                        pick,rows.isEmpty()?"":t("Select"),back);
                break;
            }
            case DETAIL:ui.message(c,"Video apps",body,scroll,t("Add"),t("Cancel"));break;
            case REMOVE:ui.message(c,"Video apps","Remove shortcut?\n"+name(pinned.get(app)),0,t("Remove"),t("Cancel"));break;
            case NOTICE:case INFO:ui.message(c,title,body,scroll,t("OK"),back);break;
            default:return;
        }
        presented=true;
    }
}
