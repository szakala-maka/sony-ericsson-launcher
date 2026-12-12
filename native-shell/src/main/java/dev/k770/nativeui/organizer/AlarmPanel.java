package dev.k770.nativeui.organizer;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.idle.AlarmPictures;
import dev.k770.nativeui.sounds.SoundPlayback;
import java.io.IOException;
import java.util.TimeZone;
import java.util.function.Consumer;
import static dev.k770.nativeui.SonyApp.*;

/** Alarm settings are staged until Save. Switching a stored slot on or off is immediate. */
final class AlarmPanel {
    enum Page { LIST, FORM, TIME, DAYS, SILENT, SIGNAL, SOUNDS, TONES, VIDEO, PICK, GRID, VIEW,
        MANAGE, DELETE_PICTURE, ACCESS, RESET, IMPORT }
    private static final String[] DAYS={"Monday","Tuesday","Wednesday","Thursday","Friday","Saturday","Sunday"};
    private static final String[] SOUNDS={"Ringtones","VideoDJ","MusicDJ demo.mid","Sony Ericsson.mid","Wonderful alarm.m4a",""};
    private static final String[] TONES={"Climb message.m4a","Drops message.m4a","reminder.3gp","timer.3gp"};
    private static final String[] VIDEO={"Bless you.amr","Goal.amr","Hey beautiful.amr","Jackpot.amr","Stop.amr"};
    private static final int CAMERA=7751,PHOTO=7752,ALLOW_CAMERA=7753;
    private final SonyUi ui;
    private final OrganizerStore store;
    private final OrganizerAlarms scheduler;
    private final Runnable changed;
    private final Consumer<String> editLabel;
    private final AlarmPictures pictures;
    private final AlarmView view;
    private final PlannerFields clock;
    private final SoundPlayback sound;
    private final Bitmap[] thumbs=new Bitmap[4];
    private Page page=Page.LIST;
    private int slot,tab,row,choice,marked,noticeIcon,request,generation;
    private String notice="",pending="",warning="";
    private OrganizerData.Alarm draft=new OrganizerData.Alarm();

    AlarmPanel(SonyUi ui,OrganizerStore store,OrganizerAlarms scheduler,Runnable changed,Consumer<String> editLabel){
        this.ui=ui;this.store=store;this.scheduler=scheduler;this.changed=changed;this.editLabel=editLabel;
        pictures=new AlarmPictures(ui.activity);
        view=new AlarmView(ui);clock=new PlannerFields(ui);
        sound=new SoundPlayback(ui.activity,result->{
            if(!result.isEmpty())info(result,0);
            ui.invalidate();
        },()->{});
    }
    private String t(String name){
        try{return ui.text(name);}catch(IOException missing){return name;}
    }
    private static String stock(int index){
        // The Pictures grid is alphabetical. The shared idle gallery keeps a different order.
        return AlarmPictures.stock(index<2?index:5-index);
    }
    private static String stem(String file){
        int dot=file.lastIndexOf('.');
        return dot>0?file.substring(0,dot):file;
    }
    private int count(OrganizerData.State state){
        int n=5;
        for(OrganizerData.Alarm a:state.alarms)n=Math.max(n,a.slot+1);
        return n;
    }
    void label(String value){draft.label=value;}
    void pause(){sound.stop();pictures.release();java.util.Arrays.fill(thumbs,null);}
    void leave(){pause();generation++;request=0;discardPending();page=Page.LIST;slot=0;notice=warning="";}
    void destroy(){pause();generation++;}
    private void info(String message,int icon){notice=message;noticeIcon=icon;}
    private String name(){return draft.label.isEmpty()?t("Alarm")+" "+(slot+1):draft.label;}
    private void rows(Canvas c,String title,String[] names,int[] icons,String left,String right)throws IOException{
        String[] labels=new String[names.length];
        for(int i=0;i<names.length;i++)labels[i]=t(names[i]);
        ui.securityRows(c,t(title),labels,icons,choice,t(left),right.isEmpty()?"":t(right));
    }
    private void radio(Canvas c,String title,String[] names,int selected,boolean help)throws IOException{
        int[] icons=new int[names.length];
        for(int i=0;i<icons.length;i++)icons[i]=i==selected?58914:60983;
        rows(c,title,names,icons,"Select",help?"Info":"");
    }
    private void drawForm(Canvas c)throws IOException{
        Bitmap image=tab==1?pictures.image(draft.picture,ui.animationTime()):null;
        view.form(c,draft,tab,row,image);
    }
    void draw(Canvas c,OrganizerData.State state)throws IOException{
        switch(page){
            case LIST: view.list(c,state,slot,count(state));break;
            case FORM: drawForm(c);break;
            case TIME: clock.draw(c,t("Alarm"),t("OK"),60180);break;
            case DAYS:
                int[] icons=new int[7];
                for(int i=0;i<7;i++)icons[i]=(marked&(1<<i))!=0?58916:58912;
                rows(c,"Recurrence rule",DAYS,icons,icons[choice]==58916?"Unmark":"Mark","Done");break;
            case SILENT:
                radio(c,"Silent mode",new String[]{"Alarm sound","No alarm sound"},draft.soundInSilent?0:1,true);break;
            case SIGNAL:radio(c,"Alarm signal",new String[]{"Radio","Sounds"},1,false);break;
            case VIDEO:case TONES:case SOUNDS:
                String[] files=page==Page.VIDEO?VIDEO:page==Page.TONES?TONES:SOUNDS;
                int[] types=new int[files.length];
                String[] names=new String[files.length];
                for(int i=0;i<files.length;i++){
                    String file=files[i];
                    names[i]=file.isEmpty()?t("Default"):stem(file);
                    types[i]=file.isEmpty()?0:page==Page.SOUNDS&&i<2?59954:file.endsWith(".mid")?59932:59930;
                }
                boolean folder=page==Page.SOUNDS&&choice<2;
                ui.securityRows(c,"",names,types,choice,t(folder?"Open":"Select"),
                        folder||files[choice].isEmpty()?"":t(sound.playing()?"Stop":"Play"));
                int header=c.save();c.translate(16,0);
                ui.chrome.drawTabTitle(c,t("Alarm signal"));c.restoreToCount(header);
                c.drawBitmap(ui.artwork.icon(60012),46,35,null);break;
            case PICK:rows(c,name(),new String[]{"Take picture","Camera album","Pictures"},null,"Select","");break;
            case GRID:
                for(int i=0;i<4;i++)thumbs[i]=pictures.image(stock(i),choice==i?ui.animationTime():0);
                ui.pictureGrid(c,stem(stock(choice)),choice,4,0,thumbs,t("View"),false);break;
            case VIEW:
                drawPhoto(c,pictures.image(stock(choice),ui.animationTime()),290);
                ui.softkeys(c,t("Select"),t("Back"));break;
            case MANAGE:rows(c,name(),new String[]{"Replace picture","Delete picture"},null,"Select","");break;
            case DELETE_PICTURE:
                drawForm(c);view.popup(c,t("Delete picture from alarm?"),60939,t("Yes"),t("No"));break;
            case ACCESS:
                rows(c,"More",new String[]{"Info","Exact alarms","Notifications","Full-screen alarms","Reset alarm","New alarm"},null,"Select","Back");break;
            case RESET:
                view.list(c,state,slot,count(state));view.popup(c,"Reset this alarm?",60939,t("Yes"),t("No"));break;
            case IMPORT:ui.message(c,t("Alarm picture"),t("Please wait"),0,"",t("Cancel"));break;
        }
        if(!notice.isEmpty())view.popup(c,notice,noticeIcon,t("OK"),"");
    }
    static void drawPhoto(Canvas c,Bitmap image,int bottom){
        if(image==null)return;
        float scale=Math.min(240f/image.getWidth(),(bottom-28f)/image.getHeight());
        int w=Math.round(scale*image.getWidth()),h=Math.round(scale*image.getHeight());
        int x=(240-w)/2,y=28+(bottom-28-h)/2;
        c.drawBitmap(image,null,new Rect(x,y,x+w,y+h),null);
    }
    private void open(OrganizerData.Alarm alarm,int index){
        discardPending();
        draft=alarm==null?new OrganizerData.Alarm():alarm.copy();
        slot=draft.slot=index;
        if(alarm==null){draft.hour=-1;draft.signal="Wonderful alarm.m4a";}
        tab=row=choice=0;page=Page.FORM;
    }
    private void activate(){
        choice=0;
        if(tab==0){
            if(row==0){clock.time(draft.hour<0?0:draft.hour*60+draft.minute);page=Page.TIME;}
            if(row==1){marked=draft.weekdays;page=Page.DAYS;}
            if(row==2){choice=1;page=Page.SIGNAL;}
        }else{
            if(row==0)editLabel.accept(draft.label);
            if(row==1)page=draft.picture.isEmpty()?Page.PICK:Page.MANAGE;
            if(row==2){choice=draft.soundInSilent?0:1;page=Page.SILENT;}
        }
    }
    private static int move(int index,int key,int length){return (index+(key==UP?length-1:1))%length;}
    void key(int key,int unicode,OrganizerData.State state)throws IOException{
        boolean ok=key==SELECT||key==LSK, arrow=key==UP||key==DOWN, back=key==BACK;
        if(!notice.isEmpty()){
            if(ok||back||key==RSK){
                if(!warning.isEmpty()&&scheduler!=null){
                    OrganizerData.Alarm alarm=state.alarmAt(slot);
                    warning=scheduler.notificationsAvailable(alarm)&&scheduler.exactAvailable()&&scheduler.fullScreenAvailable()
                            ?"":scheduler.status(alarm).replace("More >","* >");
                }
                info(warning,0);warning="";
            }
            return;
        }
        switch(page){
            case LIST:
                slot=Math.min(slot,count(state)-1);
                OrganizerData.Alarm saved=state.alarmAt(slot);
                if(arrow)slot=move(slot,key,count(state));
                else if(back)ui.exit();
                else if(ok)open(saved,slot);
                else if(key==MENU||unicode=='*'){choice=0;page=Page.ACCESS;}
                else if(key==RSK){
                    if(saved==null)info(t("No time set for this alarm. Press Edit to set options."),0);
                    else{draft=saved.copy();commit(!saved.enabled,false);}
                }
                break;
            case FORM:
                if(back){discardPending();page=Page.LIST;slot=Math.min(slot,count(state)-1);}
                else if(key==LEFT||key==RIGHT)tab=1-tab;
                else if(arrow)row=move(row,key,3);
                else if(ok)activate();
                else if(key==RSK){
                    if(draft.hour<0){tab=row=0;info(t("No time set"),0);}
                    else commit(true,false);
                }
                break;
            case TIME:
                if(back||key==RSK)page=Page.FORM;
                else if(ok){
                    int minute=clock.minute();draft.hour=minute/60;draft.minute=minute%60;page=Page.FORM;
                }else clock.key(key,unicode);
                break;
            case DAYS:
                if(back)page=Page.FORM;
                else if(arrow)choice=move(choice,key,7);
                else if(ok)marked^=1<<choice;
                else if(key==RSK){draft.weekdays=marked;page=Page.FORM;}
                break;
            case SILENT:
                if(back)page=Page.FORM;
                else if(arrow)choice=1-choice;
                else if(ok){draft.soundInSilent=choice==0;page=Page.FORM;}
                else if(key==RSK)info(t("Set an alarm to sound or not when the phone is set to silent mode."),60239);
                break;
            case SIGNAL:
                if(back)page=Page.FORM;
                else if(arrow)choice=1-choice;
                else if(ok){
                    if(choice==0)info("FM radio alarms are unavailable on Android.",0);
                    else{page=Page.SOUNDS;choice=0;}
                }
                break;
            case VIDEO:case TONES:case SOUNDS:
                String[] files=page==Page.VIDEO?VIDEO:page==Page.TONES?TONES:SOUNDS;
                if(back||arrow||ok)sound.stop();
                if(back){
                    if(page!=Page.SOUNDS){choice=page==Page.TONES?0:1;page=Page.SOUNDS;}
                    else{page=Page.SIGNAL;choice=1;}
                }else if(arrow)choice=move(choice,key,files.length);
                else if(ok){
                    if(page==Page.SOUNDS&&choice<2){page=choice==0?Page.TONES:Page.VIDEO;choice=0;}
                    else{draft.signal=files[choice];page=Page.FORM;}
                }else if(key==RSK&&!files[choice].isEmpty()&&!(page==Page.SOUNDS&&choice<2)){
                    if(sound.playing())sound.stop();else sound.previewAlarm(AlarmTone.forSignal(files[choice]).resourceUri(ui.activity.getPackageName()));
                }
                break;
            case MANAGE:
                if(back)page=Page.FORM;
                else if(arrow)choice=1-choice;
                else if(ok)page=choice==0?Page.PICK:Page.DELETE_PICTURE;
                break;
            case DELETE_PICTURE:
                if(back||key==RSK)page=Page.MANAGE;
                else if(ok){discardPending();draft.picture="";page=Page.FORM;}
                break;
            case PICK:
                if(back){page=draft.picture.isEmpty()?Page.FORM:Page.MANAGE;choice=0;}
                else if(arrow)choice=move(choice,key,3);
                else if(ok){
                    if(choice==2){choice=0;page=Page.GRID;}
                    else pick(choice==0);
                }
                break;
            case GRID:case VIEW:
                if(ok){discardPending();draft.picture=stock(choice);page=Page.FORM;}
                else if(back||key==RSK){
                    if(page==Page.VIEW)page=Page.GRID;
                    else if(back){page=Page.PICK;choice=2;}
                    else page=Page.VIEW;
                }else if(key==LEFT||key==RIGHT)choice=(choice+(key==LEFT?3:1))%4;
                else if(arrow)choice=choice==0?3:0;
                break;
            case IMPORT:
                if(back||key==RSK){generation++;page=Page.PICK;}
                break;
            case ACCESS:
                if(back||key==RSK)page=Page.LIST;
                else if(arrow)choice=move(choice,key,6);
                else if(ok)access(state);
                break;
            case RESET:
                if(back||key==RSK)page=Page.LIST;
                else if(ok)commit(false,true);
                break;
        }
    }
    private void access(OrganizerData.State state)throws IOException{
        OrganizerData.Alarm selected=state.alarmAt(slot);
        if(choice==4){
            if(selected==null)info(t("No time set"),0);
            else{draft=selected.copy();page=Page.RESET;}
        }else if(choice==5){
            int index=0;
            while(index<50&&state.alarmAt(index)!=null)index++;
            if(index==50)info("Maximum 50 alarms",0);
            else open(null,index);
        }else if(scheduler!=null){
            try{
                if(choice==0)info(scheduler.status(selected).replace("More >","* >"),0);
                if(choice==1)scheduler.openExactConsent(ui.activity);
                if(choice==2)scheduler.openNotificationSettings(ui.activity);
                if(choice==3)scheduler.openFullScreenConsent(ui.activity);
            }catch(ActivityNotFoundException|SecurityException ex){info("Android settings unavailable.",0);}
        }
    }
    private void commit(boolean enabled,boolean reset)throws IOException{
        OrganizerData.Alarm a=draft.copy();
        a.enabled=enabled;a.snooze=0;
        a.next=OrganizerData.nextAlarm(a,System.currentTimeMillis(),TimeZone.getDefault());
        String[] replaced={""};
        OrganizerData.State state=store.change(s->{
            OrganizerData.Alarm old=s.alarmAt(a.slot);
            if(old==null&&a.id!=0||old!=null&&a.id!=old.id)throw new IOException("Alarm changed. Reopen this slot.");
            if(old!=null){replaced[0]=old.picture;s.alarms.remove(old);}
            else a.id=s.allocateId();
            if(!reset)s.alarms.add(a);
            s.rings.removeIf(r->r.id==a.id);
        });
        pending="";
        if(AlarmPictures.custom(replaced[0])&&state.alarms.stream().noneMatch(item->item.picture.equals(replaced[0])))
            AlarmPictures.discard(ui.activity,replaced[0]);
        changed.run();page=Page.LIST;slot=Math.min(a.slot,count(state)-1);
        if(enabled)info(t("Alarm turned on")+"\n"+OrganizerData.clock(60*a.hour+a.minute),62215);
        else if(!reset)info(t("Alarm turned off"),62213);
        if(scheduler==null)return;
        try{
            scheduler.cancel(a.id);
            scheduler.clearRinging(a.id);
            if(enabled){
                scheduler.reschedule(false);
                scheduler.requestNotificationPermission(ui.activity);
                if(!scheduler.notificationsAvailable(a)||!scheduler.exactAvailable()||!scheduler.fullScreenAvailable())
                    warning=scheduler.status(a).replace("More >","* >");
            }
        }catch(IOException|RuntimeException failure){
            warning="";info("Saved. Check alarm access with *.",0);
        }
    }

    private void pick(boolean camera){
        if(camera&&ui.activity.checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            ui.activity.requestPermissions(new String[]{android.Manifest.permission.CAMERA},ALLOW_CAMERA);
            return;
        }
        Intent intent=camera?new Intent(MediaStore.ACTION_IMAGE_CAPTURE):
                new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try{
            request=camera?CAMERA:PHOTO;
            ui.activity.startActivityForResult(intent,request);
        }catch(ActivityNotFoundException|SecurityException unavailable){
            request=0;info(camera?"Camera unavailable. Try Camera album.":"Picture picker unavailable.",0);
        }
    }
    void permission(int code){
        if(code!=ALLOW_CAMERA||page!=Page.PICK)return;
        info(ui.activity.checkSelfPermission(android.Manifest.permission.CAMERA)==android.content.pm.PackageManager.PERMISSION_GRANTED
                ?"Select Take picture to open the camera.":"Camera access denied. Try Camera album.",0);
        ui.invalidate();
    }
    private void discardPending(){
        // A crash after store commit but before the UI session flush can leave a stale pending name.
        if(!pending.isEmpty())try{
            if(store.read().alarms.stream().noneMatch(a->a.picture.equals(pending)))AlarmPictures.discard(ui.activity,pending);
        }catch(IOException unavailable){/* Preserve a picture whose ownership cannot be checked. */}
        pending="";
    }
    void result(int code,int result,Intent data,Runnable persist){
        if(request==0||request!=code||page!=Page.PICK)return;
        request=0;
        if(result!=Activity.RESULT_OK||data==null){persist.run();return;}
        Uri uri=data.getData();
        Object cameraData=code==CAMERA?data.getParcelableExtra("data"):null;
        Bitmap thumb=cameraData instanceof Bitmap?(Bitmap)cameraData:null;
        Context app=ui.activity.getApplicationContext();
        int token=++generation;
        page=Page.IMPORT;persist.run();ui.invalidate();
        new Thread(()->{
            String imported;
            try{imported=code==CAMERA?AlarmPictures.importCamera(app,thumb):AlarmPictures.importPhoto(app,uri);}
            catch(IOException|RuntimeException failure){imported="";}
            String name=imported;
            ui.activity.runOnUiThread(()->{
                if(generation!=token||page!=Page.IMPORT){
                    if(!name.isEmpty())AlarmPictures.discard(app,name);
                    return;
                }
                if(name.isEmpty()){page=Page.PICK;info("Could not read picture.",0);}
                else{discardPending();draft.picture=pending=name;page=Page.FORM;}
                persist.run();ui.invalidate();
            });
        },"AlarmPicture").start();
    }
    void save(Bundle b){
        b.putString("alarmPage",page.name());b.putInt("slot",slot);b.putInt("alarmTab",tab);
        b.putInt("alarmRow",row);b.putInt("alarmChoice",choice);b.putInt("marked",marked);
        b.putInt("alarmId",draft.id);b.putString("alarmLabel",draft.label);
        b.putInt("alarmHour",draft.hour);b.putInt("alarmMinute",draft.minute);
        b.putInt("alarmWeekdays",draft.weekdays);b.putString("alarmPicture",draft.picture);
        b.putString("alarmSignal",draft.signal);b.putBoolean("soundInSilent",draft.soundInSilent);
        b.putString("alarmDigits",clock.digits);b.putInt("alarmDigit",clock.digit);
        b.putString("pendingPicture",pending);b.putInt("alarmRequest",request);
    }
    void restore(Bundle b){
        page=Page.valueOf(b.getString("alarmPage","LIST"));
        if(page==Page.IMPORT)page=Page.PICK;
        draft=new OrganizerData.Alarm();
        slot=draft.slot=b.getInt("slot");tab=b.getInt("alarmTab");row=b.getInt("alarmRow");
        choice=b.getInt("alarmChoice");marked=b.getInt("marked");draft.id=b.getInt("alarmId");
        draft.label=b.getString("alarmLabel","");draft.hour=b.getInt("alarmHour",-1);draft.minute=b.getInt("alarmMinute");
        draft.weekdays=b.getInt("alarmWeekdays");draft.picture=b.getString("alarmPicture","");
        draft.signal=b.getString("alarmSignal","");draft.soundInSilent=b.getBoolean("soundInSilent",true);
        clock.digits=b.getString("alarmDigits","");clock.digit=b.getInt("alarmDigit");
        pending=b.getString("pendingPicture","");request=b.getInt("alarmRequest");
    }
}
