package dev.k770.nativeui.organizer;

import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.KeyEvent;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.UUID;
import static dev.k770.nativeui.SonyApp.*;

/** Runs on the UI thread, against a separate store. No Android alarms, permissions or calls. */
public final class OrganizerDeviceChecks {
    private final NativeLauncherActivity stage;
    private final SonyUi ui;
    private final SharedPreferences session;
    private final OrganizerStore store;
    private final File dir;
    private SonyOrganizerApp app;
    private boolean home;
    private int checks;
    private String destination;
    private Bundle args;

    private OrganizerDeviceChecks(NativeLauncherActivity stage,Context fixture,SharedPreferences session,File dir){
        this.stage=stage;this.session=session;this.dir=dir;
        NativeLauncherView view=stage.originalView;
        ui=new SonyUi(stage,view.artwork,view.chrome,()->{},()->{},(route,b)->{destination=route;args=b;});
        store=new OrganizerStore(fixture);
        create();
    }
    private void create(){
        app=new SonyOrganizerApp(ui,store,session,null);
        app.onShowInStandby(()->home=true);
    }
    private void check(boolean ok,String name){if(!ok)throw new AssertionError(name+" "+app.save().getString("screen"));checks++;}
    private void page(String expected){check(expected.equals(app.save().getString("screen")),expected);}
    private void key(int... codes){for(int code:codes)app.key(code,0,0);}
    private void digits(String text){
        for(char ch:text.toCharArray())app.key(7+ch-'0',ch,0);
    }
    private void frame(String name)throws Exception{
        Bitmap image=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image);
        ui.background(c);ui.chrome.drawStatus(c,false,1700000000000L);
        int save=c.save();c.clipRect(0,28,240,320);
        app.draw(c);c.restoreToCount(save);
        export(name,image);
    }
    private void export(String name,Bitmap image)throws Exception{
        try(FileOutputStream file=new FileOutputStream(new File(dir,"organizer-"+name+".png"))){
            check(image.compress(Bitmap.CompressFormat.PNG,100,file),"PNG");
        }
    }
    private void seed(String text){
        Bundle state=app.save(),editor=state.getBundle("editor");
        editor.putString("text",text);editor.putInt("cursor",text.length());
        app.restore(state);
    }
    private void notes()throws Exception{
        check(app.open("Menu_ViewNotes",new Bundle()),"Notes");
        frame("new");key(SELECT);page("edit");seed(".beWA aA.beWA aA");frame("editor");key(LSK);page("list");
        int first=store.read().notes.get(0).id;
        key(DOWN,RSK);page("options");frame("show");key(SELECT);
        check(home&&store.read().pinnedNoteId==first,"Show in standby");
        create();page("list");
        Bitmap base=stage.originalView.copyNativeFrame();
        Bitmap pinned=base.copy(Bitmap.Config.ARGB_8888,true);app.drawStandby(new Canvas(pinned));export("standby",pinned);
        check(!base.sameAs(pinned),"visible pin on restart");
        key(DOWN);frame("pinned");key(CLEAR,RSK);page("list");
        check(store.read().pinnedNoteId==first,"No preserves pin");
        key(SELECT);page("note");frame("reader");key(RSK,DOWN,SELECT);page("edit");
        seed("Edited");key(LSK);page("list");
        check(store.read().notes.get(0).text.equals("Edited")&&store.read().pinnedNoteId==first,"live edited pin");
        key(RSK);frame("hide");key(SELECT);page("list");
        app.drawStandby(new Canvas(base.copy(Bitmap.Config.ARGB_8888,true)));
        check(store.read().pinnedNoteId==0,"hidden");
        key(RSK,SELECT,DOWN,CLEAR);page("confirm");app.key(SELECT,0,1);page("confirm");
        key(LSK);check(store.read().pinnedNoteId==0&&store.read().notes.isEmpty(),"delete clears pin");
    }
    private void tasks()throws Exception{
        check(app.open("Menu_ViewAllToDos",new Bundle()),"Tasks");
        key(SELECT);page("taskType");frame("types");key(SELECT);seed("Vert");frame("tasktext");key(LSK);page("askReminder");
        key(RSK);page("list");key(DOWN);frame("task");key(RSK);frame("taskmore");key(SELECT);frame("done");
        check(store.read().tasks.get(0).done,"mark done");
        key(RSK,SELECT);check(!store.read().tasks.get(0).done,"undo");
        key(RSK,DOWN,DOWN,DOWN,SELECT);page("taskform");key(SELECT);seed("Ver");key(LSK);page("taskform");
        key(DOWN,DOWN,DOWN,SELECT);page("reminders");key(DOWN,SELECT);page("numeric");
        digits("29022099");key(SELECT);page("message");key(BACK);page("numeric");
        digits("03122099");key(SELECT);page("numeric");digits("2300");frame("time");create();page("numeric");
        key(SELECT);page("taskform");key(RSK);page("list");
        OrganizerData.State state=store.read();
        check(state.tasks.size()==2&&state.tasks.get(0).reminder>0&&state.tasks.get(1).reminder==0,"copy independent");
        check(state.tasks.get(0).text.equals("Ver")&&state.tasks.get(1).text.equals("Vert"),"copy subjects");
        key(DOWN,SELECT);frame("reminder");key(BACK,RSK,SELECT);
        check(store.read().tasks.get(0).reminder==0,"done clears reminder");
        key(UP,SELECT,DOWN,SELECT);page("edit");digits("000");frame("phone");key(LSK,LSK,RSK);page("list");
        check(store.read().tasks.get(0).phone.equals("000")&&destination==null,"local phone task");
        key(DOWN);frame("phoneitem");key(CLEAR,LSK);check(store.read().tasks.size()==2,"delete one task");
        key(SELECT,DOWN,SELECT);digits("000");key(LSK,BACK,UP,SELECT);seed("Text");key(LSK,RSK);
        check(store.read().tasks.get(0).phone.isEmpty(),"cancelled phone number discarded");
    }
    private void calendar()throws Exception{
        check(app.open("Menu_CalendarMain",new Bundle()),"Calendar");
        Bundle b=app.save();b.putString("date","2026-12-02");app.restore(b);
        frame("month");key(RSK);frame("monthmore");key(SELECT);frame("week");
        check(app.save().getBoolean("week"),"week mode");
        key(RSK);page("numeric");digits("31122026");frame("date");key(SELECT);key(RIGHT);
        check("2027-01-01".equals(app.save().getString("date")),"year crossing");frame("janweek");
        key(BACK);check(!app.save().getBoolean("week"),"week back");frame("jan");
        digits("316479");check("2027-01-01".equals(app.save().getString("date")),"paired calendar shortcuts");
        key(SELECT,SELECT);page("eventform");frame("general");key(SELECT);seed("A");key(LSK,DOWN,SELECT);digits("1430");
        key(SELECT,DOWN,SELECT);page("duration");key(DOWN,DOWN,DOWN);frame("duration");key(SELECT);
        key(DOWN,SELECT);page("reminders");frame("alerts");key(BACK);
        key(RIGHT);frame("details");key(SELECT);seed("A");frame("location");
        key(LSK,DOWN,SELECT);seed("E");frame("description");key(LSK,DOWN);frame("eventfields");
        key(SELECT);check(app.save().getInt("duration")==1440,"all day");key(SELECT);
        key(DOWN,SELECT);page("recurrence");frame("repeat");key(DOWN,SELECT);create();frame("daily");
        check(app.save().getBoolean("details"),"tab restored");key(RSK);page("agenda");
        OrganizerData.Appointment event=store.read().appointments.get(0);
        check(event.recurrence==1&&event.occurs("2027-01-02"),"series stored");
        check(event.minute==870&&event.duration==120&&event.location.equals("A")&&event.description.equals("E"),"event details");
        key(DOWN,SELECT);page("record");frame("event");key(RSK);frame("eventmore");key(SELECT);page("numeric");
        digits("02012027");key(SELECT,DOWN,DOWN,SELECT);digits("1500");key(SELECT,RSK);page("agenda");
        check(store.read().appointments.get(0).minute==900,"rescheduled");
        key(DOWN,RSK,DOWN,DOWN,DOWN,SELECT);page("eventform");key(UP,SELECT);digits("03012027");key(SELECT,RSK);
        check(store.read().appointments.size()==2,"calendar copy");key(DOWN,CLEAR);frame("seriesdelete");key(RSK);page("agenda");
        check(store.read().appointments.size()==2,"delete cancelled");
        key(BACK,RSK,SELECT);frame("populated");
        key(RIGHT,SELECT,DOWN,SELECT);page("record");frame("occurrence");
        key(BACK,CLEAR,LSK);page("agenda");
        check(store.read().appointments.size()==1,"series delete leaves independent copy");
        key(SELECT,SELECT);seed("Future");key(LSK,UP,SELECT);digits("01012099");key(SELECT,UP,SELECT);
        page("reminders");key(DOWN,DOWN,DOWN,DOWN,SELECT,RSK);page("agenda");
        OrganizerData.Appointment future=store.read().appointments.get(1);
        check(future.reminder==PlannerFields.instant("2099-01-01",465),"15 minutes before");
        key(DOWN,RSK,DOWN,SELECT,UP,UP,SELECT);page("reminders");
        check(app.save().getInt("selected")==4,"reminder persists");
        key(UP,UP,UP,UP,SELECT,RSK);
        check(store.read().appointments.get(1).reminder==0,"reminder removed");
    }
    private void alarmPage(String expected){
        check(expected.equals(app.save().getString("alarmPage")),"expected "+expected+" got "+app.save().getString("alarmPage"));
    }
    private Bitmap alarmFrame(String tag)throws Exception{
        Bitmap image=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(image);
        ui.background(c);ui.chrome.drawStatus(c,false,1700000000000L);
        app.draw(c);export("alarm-"+tag,image);return image;
    }
    private void alarmMotion(FileMotionClock motion,String tag,long start)throws Exception{
        Bitmap first=null,last=null;
        for(int i=0;i<10;i++){
            motion.begin(start+i*40);
            last=alarmFrame(tag+i);if(i==0)first=last;
        }
        check(!first.sameAs(last),tag+" motion");
    }
    private void calculator()throws Exception{
        app.open("Application_Calculator_Id",new Bundle());page("calculator");
        frame("tools-calc");
        digits("8");key(LEFT,SELECT);digits("3");frame("tools-minus");
        key(RIGHT,RIGHT,RIGHT,RIGHT,SELECT);frame("tools-five");
        check("5".equals(app.save().getString("result")),"8-3");
        key(SELECT);check("5".equals(app.save().getString("result")),"repeat equals");
        key(RSK);page("memory");
        FileMotionClock motion=new FileMotionClock(ui);
        for(int i=0;i<9;i++){motion.begin(1000+i*40);frame("tools-more"+i);}
        motion.reset();
        key(SELECT);frame("tools-save");key(CLEAR);frame("tools-clear");
        create();key(RSK,DOWN,SELECT);frame("tools-recall");
        check("5".equals(app.save().getString("first")),"memory on reopen");
        key(RSK,DOWN,DOWN,SELECT);
        check(app.save().getString("memory").isEmpty(),"memory cleared");
        key(RSK,DOWN,SELECT);frame("tools-negative");
        check("-5".equals(app.save().getString("first")),"sign");
        key(CLEAR);digits("6");key(LEFT,LEFT,LSK);digits("7");key(RIGHT,RIGHT,RIGHT,RIGHT,RIGHT,SELECT);
        check("42".equals(app.save().getString("result")),"6 times 7");frame("tools-product");
        key(CLEAR);digits("28");key(LEFT,LEFT,LEFT,SELECT);digits("2");key(LEFT,SELECT);
        check("14".equals(app.save().getString("result")),"28 divided by 2");frame("tools-quotient");
        key(CLEAR);digits("1");key(RIGHT,SELECT);digits("5");key(LEFT,SELECT);digits("2");key(RIGHT,RIGHT,RIGHT,SELECT);
        check("3.5".equals(app.save().getString("result")),"decimal");frame("tools-decimal");
        key(CLEAR);digits("200");key(SELECT);digits("10");key(RIGHT,RIGHT,SELECT);frame("tools-percent");
        check(app.save().getInt("button")==6,"percentage advances focus to equals");
        key(RIGHT,SELECT);frame("tools-chain");
        check("220".equals(app.save().getString("first"))&&app.save().getInt("operator")==0,"percent addition then divide");
        digits("0");key(LEFT,SELECT);frame("tools-zero");
        check(app.save().getString("error").contains("zero"),"division by zero");
        key(SELECT);digits("1234567890");frame("tools-nine");
        check("123456789".equals(app.save().getString("first")),"nine digits");
        key(CLEAR);digits("0");app.key(0,'*',0);digits("9");app.key(0,'=',0);
        check(app.save().getString("error").contains("large"),"overflow");frame("tools-large");
        key(SELECT,UP);page("scientific");digits("2");key(UP);digits("3");key(SELECT);
        check(store.read().answer==5,"expression editor retained");
        key(RSK);page("calculator");
    }
    private void stopwatch()throws Exception{
        app.open("Menu_StopWatch",new Bundle());frame("tools-watch");
        key(LSK,RSK,RSK,RSK,LSK);
        check(store.read().laps.size()==3&&!store.read().watchRunning,"lap keys");
        store.change(s->{
            s.laps.clear();s.laps.add(1300L);s.laps.add(2600L);s.laps.add(3900L);
            s.watchAccumulated=5200;
        });
        create();app.open("Menu_StopWatch",new Bundle());frame("tools-lap4");
        for(int i=3;i>0;i--){
            key(LEFT);check(app.save().getInt("lapIndex")==i-1,"earlier split");frame("tools-lap"+i);
        }
        key(RIGHT,LSK);check(store.read().watchRunning&&app.save().getInt("lapIndex")==3,"restart live");
        key(BACK);page("watchExit");frame("tools-continue");key(LSK);
        check(store.read().watchRunning,"continue background");
        app.open("Menu_ViewNotes",new Bundle());check(app.watchInBackground(),"status icon");
        create();app.open("Menu_StopWatch",new Bundle());check(store.read().watchRunning,"background cold read");
        key(BACK,RSK);
        check(!store.read().watchRunning&&store.read().laps.isEmpty(),"decline clears");
        key(LSK,RSK,LSK,RSK);check(store.read().laps.isEmpty(),"reset");
    }
    private void timer()throws Exception{
        int left=KeyEvent.KEYCODE_F1,right=KeyEvent.KEYCODE_F2;
        check(AlarmActivity.alertKey(left,left,right,true)==LSK,"timer OK key");
        check(AlarmActivity.alertKey(right,left,right,true)==RSK,"timer restart key");
        check(AlarmActivity.alertKey(KeyEvent.KEYCODE_BACK,left,right,true)==LSK,"timer Back dismisses");
        check(AlarmActivity.alertKey(KeyEvent.KEYCODE_BACK,left,right,false)==RSK,"alarm Back dismisses");
        check(AlarmActivity.alertKey(KeyEvent.KEYCODE_F4,left,KeyEvent.KEYCODE_F4,true)==RSK,"custom restart");
        check(AlarmActivity.alertKey(KeyEvent.KEYCODE_1,left,right,true)==0,"digit never dismisses");
        app.open("Menu_Timer",new Bundle());frame("tools-timer");
        digits("006512");frame("tools-partial");check("005120".equals(app.save().getString("timerDigits")),"minutes tens");
        key(BACK);app.open("Menu_Timer",new Bundle());digits("0000605");
        check("000005".equals(app.save().getString("timerDigits")),"seconds tens");
        key(BACK);app.open("Menu_Timer",new Bundle());digits("000003");frame("tools-three");
        home=false;key(LSK);check(home&&store.read().timerDeadline>0,"start goes home");
        long old=store.read().timerDeadline;
        create();app.open("Menu_Timer",new Bundle());
        check("000003".equals(app.save().getString("timerDigits")),"preset restoration");
        digits("000200");key(LSK);
        check(store.read().timerDeadline>old,"longer timer");
        app.open("Menu_Timer",new Bundle());frame("tools-two");
        Bitmap base=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(base);ui.background(c);
        Bitmap blank=base.copy(Bitmap.Config.ARGB_8888,false);
        app.drawStandby(c);check(!base.sameAs(blank),"live countdown");
        for(int i=3;i>=0;i--){
            ui.background(c);new TimerView(ui).standby(c,1000L*i);export("tools-home"+i,base);
        }
        AlarmActivity.timerAlert(c,ui,"");export("tools-alert",base);
        key(UP,SELECT);check(store.read().timerPaused>0&&store.read().timerDeadline==0,"pause");
        key(UP,SELECT);check(store.read().timerDeadline>0,"resume");
        app.open("Menu_Timer",new Bundle());digits("000400");key(SELECT);app.open("Menu_Timer",new Bundle());
        frame("tools-four");home=false;key(RSK);
        check(home&&store.read().timerDeadline==0,"turn off");
        ui.background(c);app.drawStandby(c);check(base.sameAs(blank),"countdown removed");
        app.open("Menu_Timer",new Bundle());key(LSK);
        long zero=store.read().timerDeadline;
        check(zero>0&&"000000".equals(app.save().getString("timerPreset")),"immediate timer");
        store.change(s->{
            if(OrganizerLogic.fire(s,-1,old,zero,java.util.TimeZone.getDefault())!=null)throw new AssertionError("stale timer");
            if(OrganizerLogic.fire(s,-1,zero,zero,java.util.TimeZone.getDefault())==null)throw new AssertionError("timer expiry");
        });
        ui.background(c);app.drawStandby(c);check(base.sameAs(blank),"receiver clears standby");
        store.change(s->OrganizerLogic.finish(s,-1,zero,false,zero,0,0));
        check(store.read().rings.isEmpty(),"timer dismissed");
        Bundle restart=new Bundle();restart.putString("id","restart");
        app.open("Menu_Timer",restart);digits("000003");key(LSK);store.change(OrganizerLogic::resetTimer);
        create();app.open("Menu_Timer",restart);
        check("000003".equals(app.save().getString("timerDigits"))&&store.read().timerDeadline==0,"restart returns preset without scheduling");
    }
    private void alarms()throws Exception{
        check(app.open("MenuItem_SetTemporaryAlarm",new Bundle()),"alarm route");
        FileMotionClock motion=new FileMotionClock(ui);
        alarmMotion(motion,"list",0);
        motion.reset();check(store.read().alarms.isEmpty(),"no implicit alarm");
        key(CLEAR,RSK);alarmFrame("info");key(BACK,SELECT);alarmPage("FORM");
        alarmMotion(motion,"form",500);
        motion.reset();key(RSK,LSK);check(store.read().alarms.isEmpty(),"unset save rejected");
        key(SELECT);alarmPage("TIME");digits("2460");key(LSK);page("message");key(BACK);
        digits("2351");alarmFrame("time");key(LSK,DOWN,SELECT);alarmPage("DAYS");alarmFrame("week");
        for(int day=0;day<7;day++){key(LSK);if(day<6)key(DOWN);}
        alarmFrame("all");key(RSK);alarmPage("FORM");alarmFrame("marked");
        motion.reset();motion.begin(1000);alarmFrame("start");motion.begin(1400);alarmFrame("before");
        key(RIGHT);alarmMotion(motion,"tab",1410);
        motion.reset();key(UP,SELECT);page("edit");seed("1");alarmFrame("text");key(LSK,DOWN,SELECT);
        alarmPage("PICK");alarmFrame("picture");key(DOWN,DOWN,SELECT);alarmPage("GRID");
        alarmFrame("call");key(RIGHT);alarmFrame("contour");key(RSK);alarmFrame("viewer");
        key(BACK,LSK);alarmFrame("attached");key(DOWN,SELECT);alarmPage("SILENT");
        key(DOWN,RSK);alarmFrame("silentinfo");key(BACK);alarmFrame("silent");key(SELECT);
        create();alarmPage("FORM");alarmFrame("muted");key(RSK);alarmFrame("enabled");
        OrganizerData.Alarm a=store.read().alarmAt(0);
        check(a.hour==23&&a.minute==51&&a.label.equals("1")&&a.weekdays==127&&a.enabled&&a.next>0,"slot one");
        check(a.picture.equals("Contour.jpg")&&!a.soundInSilent&&a.signal.equals("Wonderful alarm.m4a"),"stored options");
        key(LSK);alarmFrame("on");key(RSK);alarmFrame("disabled");key(LSK);alarmFrame("off");
        check(!store.read().alarmAt(0).enabled&&store.read().alarmAt(0).next==0,"turn off");
        key(CLEAR,SELECT,DOWN,SELECT);alarmPage("DAYS");
        check(app.save().getInt("marked")==127,"stored weekdays");
        key(DOWN,LSK,DOWN,DOWN,LSK,DOWN,DOWN,LSK,DOWN,LSK);alarmFrame("subset");
        key(RSK,RIGHT,SELECT);alarmFrame("replace");key(SELECT,DOWN,DOWN,SELECT,RIGHT,RIGHT,RIGHT,SELECT);
        check("Sony Ericsson.gif".equals(app.save().getString("alarmPicture")),"replace association");
        key(SELECT,DOWN,SELECT);alarmFrame("delete");key(RSK,BACK);
        check("Sony Ericsson.gif".equals(app.save().getString("alarmPicture")),"decline picture removal");
        key(SELECT,DOWN,SELECT,LSK,DOWN,SELECT,UP,SELECT,LEFT,SELECT);
        alarmPage("SIGNAL");alarmFrame("source");key(SELECT);alarmFrame("sounds");
        key(SELECT);alarmPage("TONES");alarmFrame("tones");key(BACK,DOWN,SELECT);alarmPage("VIDEO");
        alarmFrame("video");key(BACK,DOWN,DOWN);alarmFrame("sony");key(LSK);alarmFrame("signal");
        key(RSK,LSK,RSK,LSK);
        a=store.read().alarmAt(0);
        check(a.weekdays==21&&a.picture.isEmpty()&&a.soundInSilent&&a.signal.equals("Sony Ericsson.mid"),"association and signal");
        key(RSK,LSK);check(store.read().alarmAt(0).enabled,"re-enable");
        key(RSK,LSK);
        for(int slot=1;slot<5;slot++){
            key(DOWN,SELECT,SELECT);digits("235"+(slot+1));key(LSK,RIGHT,SELECT);
            seed(Integer.toString(slot+1));key(LSK,RSK,LSK,RSK,LSK);
        }
        create();alarmFrame("five");
        for(int slot=0;slot<5;slot++){
            a=store.read().alarmAt(slot);
            check(!a.enabled&&a.minute==51+slot&&a.label.equals(Integer.toString(slot+1)),"independent slot "+slot);
        }
        key(DOWN);check(app.save().getInt("slot")==0,"five slots wrap");
        key(SELECT,SELECT);digits("0001");key(LSK,BACK);
        check(store.read().alarmAt(0).minute==51,"Back cancels draft");
        app.key(0,'*',0);alarmPage("ACCESS");key(UP,SELECT);alarmPage("FORM");
        key(SELECT);digits("0130");key(SELECT,RSK,LSK);
        check(store.read().alarmAt(5).hour==1,"additional slot");
        app.key(0,'*',0);key(UP,UP,SELECT);alarmPage("RESET");key(RSK);
        check(store.read().alarmAt(5)!=null,"reset declined");
        app.key(0,'*',0);key(UP,UP,SELECT,LSK);
        check(store.read().alarmAt(5)==null&&store.read().alarms.size()==5,"reset accepted");
        check(destination==null,"no external intent");
    }

    private void alarmPhotos(Context fixture)throws Exception{
        dev.k770.nativeui.idle.AlarmPictures photos=new dev.k770.nativeui.idle.AlarmPictures(fixture);
        AlarmFace face=new AlarmFace(photos);
        Bitmap input=Bitmap.createBitmap(640,480,Bitmap.Config.ARGB_8888);input.eraseColor(Color.GREEN);
        String photo=dev.k770.nativeui.idle.AlarmPictures.importCamera(fixture,input);
        try{
            check(photos.image(photo,0).getWidth()==240,"bounded thumbnail");
            Bitmap out=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);
            Canvas c=new Canvas(out);
            ui.background(c);face.draw(c,ui,"Alarm","1",photo,true,0,"Snooze","Turn off");
            check(out.getPixel(120,140)!=Color.GREEN,"lock hides private photo");
            face.draw(c,ui,"Alarm","1",photo,false,0,"Snooze","Turn off");
            check(out.getPixel(120,140)==Color.GREEN,"unlocked photo");
            Bitmap first=null;boolean changed=false;
            for(int i=0;i<12;i++){
                ui.background(c);
                check(face.draw(c,ui,"Alarm","1","Sony Ericsson.gif",true,i*150,"Snooze","Turn off"),"animated bell picture");
                export("alarm-ring"+i,out);
                if(i==0)first=out.copy(Bitmap.Config.ARGB_8888,false);
                else changed|=!out.sameAs(first);
            }
            check(changed,"ring frames animate");
        }finally{
            dev.k770.nativeui.idle.AlarmPictures.discard(fixture,photo);photos.release();
        }
        check(photos.image(photo,0)==null,"photo removed");
    }
    /** Decode the actual Android channel URIs off the UI thread, without starting playback. */
    public static int verifySignals(Context app)throws Exception{
        int opened=0;
        for(AlarmTone tone:AlarmTone.values()){
            if(tone.filename.isEmpty())continue;
            android.media.MediaPlayer player=new android.media.MediaPlayer();
            try{
                android.net.Uri uri=android.net.Uri.parse(tone.resourceUri(app.getPackageName()));
                player.setDataSource(app,uri);
                player.prepare();
                if(player.getDuration()<=0)throw new AssertionError("Invalid signal duration "+tone.filename);
                opened++;
            }finally{player.release();}
        }
        if(opened!=12)throw new AssertionError("Signal count "+opened);
        return opened;
    }
    public static int verify(NativeLauncherActivity stage,File dir)throws Exception{
        String id="planner-"+UUID.randomUUID();
        File folder=new File(stage.getCacheDir(),id);
        if(!folder.mkdir())throw new IOException("fixture");
        Context fixture=new ContextWrapper(stage){
            @Override public File getFilesDir(){return folder;}
        };
        SharedPreferences session=stage.getSharedPreferences(id,0);
        try{
            stage.home();
            OrganizerDeviceChecks test=new OrganizerDeviceChecks(stage,fixture,session,dir);
            test.notes();test.tasks();test.calendar();test.alarms();test.alarmPhotos(fixture);test.calculator();test.stopwatch();test.timer();return test.checks;
        }finally{
            stage.deleteSharedPreferences(id);
            new android.util.AtomicFile(new File(folder,"sony-organizer-v1.bin")).delete();
            folder.delete();
        }
    }
}
