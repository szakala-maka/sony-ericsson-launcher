package dev.k770.nativeui.organizer;

import android.content.*;
import android.graphics.*;
import android.os.Bundle;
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
        app.draw(c);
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
            test.notes();test.tasks();test.calendar();return test.checks;
        }finally{
            stage.deleteSharedPreferences(id);
            new android.util.AtomicFile(new File(folder,"sony-organizer-v1.bin")).delete();
            folder.delete();
        }
    }
}
