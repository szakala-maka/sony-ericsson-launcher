package dev.k770.nativeui.organizer;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import dev.k770.nativeui.*;
import dev.k770.launcher.CalculatorEngine;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.*;

/** Local organizer tools on the shared original 240x320 Sony Canvas and physical-key editor. */
public final class SonyOrganizerApp implements SonyApp {
    private final SonyUi ui;
    private final OrganizerStore store;
    private final OrganizerAlarms alarms;
    private final SharedPreferences session;
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean foreground;
    private String feature="notes",screen="list",entry="",edit="",parent="list",notice="",noticeReturn="list",noticeTitle="";
    private int selected,returnSelection,target,scroll,formSelection;
    private String date=OrganizerData.day(Calendar.getInstance()),draftText="",draftDay="";
    private int draftMinute=540;
    private boolean draftDone;
    private OrganizerData.Alarm draftAlarm=new OrganizerData.Alarm();
    private OrganizerData.State state=new OrganizerData.State();
    private String loadFailure="",calcError="";
    private List<Integer> shownIds=new ArrayList<>();
    private List<String> optionActions=new ArrayList<>();
    private final Map<String,String> labels=new HashMap<>();
    private long refreshedAt;
    private final Runnable ticker=new Runnable(){@Override public void run(){if(!foreground)return;long now=SystemClock.elapsedRealtime();if(now-refreshedAt>=1000){refresh();refreshedAt=now;}ui.invalidate();main.postDelayed(this,screen.equals("watch")?50:250);}};

    private final dev.k770.nativeui.writing.WritingSession writing;
    @Override public boolean writingKeys(){return screen.equals("edit")&&!isNumericField();}
    private long separatorUntil;
    private void startWriting(){
        separatorUntil=0;
        if(writingKeys()){editor.sentenceCase=editor.hashSeparators=true;writing.reset();}
    }
    public SonyOrganizerApp(SonyUi ui){this.ui=ui;writing=new dev.k770.nativeui.writing.WritingSession(ui,editor);store=new OrganizerStore(ui.activity);alarms=new OrganizerAlarms(ui.activity);
        session=ui.activity.getSharedPreferences("sony-organizer-ui",Context.MODE_PRIVATE);loadSession();refresh();}
    @Override public String appId(){return "organizer";}
    private static String kind(String id){
        if("Menu_ViewNotes".equals(id))return "notes";
        if("Application_Calculator_Id".equals(id))return "calculator";
        if("Menu_StopWatch".equals(id))return "watch";
        if("Menu_Timer".equals(id))return "timer";
        if("MenuItem_SetTemporaryAlarm".equals(id))return "alarms";
        if("Menu_CalendarMain".equals(id))return "calendar";
        if("Menu_ViewAllToDos".equals(id)||"Menu_Tasks".equals(id))return "tasks";
        if("Menu_CodeWallet".equals(id))return "codememo";
        return null;
    }
    @Override public boolean open(String id,Bundle arguments){String next=kind(id);if(next==null)return false;
        boolean newEntry=!entry.equals(id);
        if(newEntry){feature=next;selected=0;target=0;scroll=0;notice="";screen=homeScreen(next);entry=id;}
        feature=next;labels.clear();startWriting();refresh();if(feature.equals("calculator")&&newEntry){editor.set(state.calculation);editor.numeric=false;editor.maximum=2048;}
        if(feature.equals("codememo"))message(title(),"Code memo is not implemented. The original security and master-key workflow has not been reproduced.","deferred");
        persistSession();ui.invalidate();return true;
    }
    private String homeScreen(String kind){if(kind.equals("watch")||kind.equals("timer")||kind.equals("calendar"))return kind;if(kind.equals("calculator"))return "calculator";return "list";}
    private String t(String text){String found=labels.get(text);if(found!=null)return found;try{found=ui.text(text);}catch(IOException absent){found=text;}labels.put(text,found);return found;}
    private String label(String symbol,String fallback){try{return ui.label(symbol);}catch(IOException absent){return t(fallback);}}
    private String title(){switch(feature){case "notes":return label("MENU_NT_NOTES_TXT","Notes");case "tasks":return label("MENU_CALE_TODOS_TXT","Tasks");case "alarms":return label("MENU_TR_ALARMS_TXT","Alarms");case "calendar":return label("MENU_CALE_CALENDAR_TXT","Calendar");case "calculator":return label("MENU_CALCULATOR_TXT","Calculator");case "watch":return label("MENU_STOP_WATCH_TXT","Stopwatch");case "timer":return label("MENU_TR_TIMER_TXT","Timer");default:return label("MENU_CODEWALLET_TXT","Code memo");}}
    private int color()throws IOException{return ui.artwork.color("Text");}
    private void refresh(){try{state=store.read();loadFailure="";}catch(IOException ex){loadFailure="Could not read organizer data. Existing data has been preserved.";}}
    private void change(OrganizerStore.Change change)throws IOException{state=store.change(change);}
    private void message(String title,String value,String back){noticeTitle=title;notice=value;noticeReturn=back;scroll=0;screen="message";}
    private void error(Exception failure){message(t("Error"),failure.getMessage()==null?"Could not save organizer data.":failure.getMessage(),screen);}
    private void list(Canvas c,String title,List<String> rows,String left)throws IOException{selected=Math.max(0,Math.min(selected,rows.size()-1));ui.list(c,title,rows,selected,t(left),t("Back"));}
    private static String preview(String text){int n=text.indexOf('\n');String v=n<0?text:text.substring(0,n);return v.isEmpty()?" ":v;}

    @Override public void draw(Canvas c)throws IOException{
        if(!loadFailure.isEmpty()){ui.message(c,title(),loadFailure,scroll,t("Retry"),t("Back"));return;}
        if(screen.equals("message")){ui.message(c,noticeTitle,notice,scroll,t("OK"),t("Back"));return;}
        if(screen.equals("confirm")){ui.message(c,t("Delete"),t("Delete?")+"\n"+draftText,0,t("Yes"),t("No"));return;}
        if(screen.equals("edit")){
            if(edit.equals("note"))ui.smallEditor(c,t("Note"),null,editor,t("Save"),t("More"),60206);
            else if(edit.equals("alarmLabel"))ui.smallEditor(c,t("Alarm text"),t("Alarm text:"),editor,t("Save"),t("More"),60180);
            else ui.editor(c,editTitle(),editor,t("Save"),t(writingKeys()?"More":"Cancel"));
            if(writingKeys()){
                boolean small=edit.equals("note")||edit.equals("alarmLabel");
                writing.draw(c,small);
                if(editor.cursor>0&&writing.standard()&&android.os.SystemClock.uptimeMillis()<separatorUntil)
                    ui.standardSeparators(c,editor.text.charAt(editor.cursor-1),small?128:138,small?76:32);
            }
            return;
        }
        if(screen.equals("options")){list(c,t("More"),optionRows(),"Select");return;}
        if(screen.equals("alarmform")||screen.equals("taskform")||screen.equals("eventform")){list(c,title(),formRows(),"Edit");return;}
        if(screen.equals("weekdays")){List<String> days=new ArrayList<>();for(int i=0;i<7;i++)days.add(((draftAlarm.weekdays&(1<<i))!=0?"[x] ":"[ ] ")+weekday(i));list(c,t("Recurrent"),days,"Done");return;}
        if(screen.equals("calendar")){drawMonth(c);return;}
        if(screen.equals("agenda")){list(c,date,recordRows(),"Select");return;}
        if(screen.equals("note")){OrganizerData.Note n=note(target);if(n==null){screen="list";selected=0;draw(c);return;}ui.message(c,title(),n.text,scroll,t("More"),t("Back"));return;}
        if(screen.equals("calculator")){ui.title(c,title());
            List<String> lines=ui.wrap(editor.text.substring(0,editor.cursor)+"|"+editor.text.substring(editor.cursor),22,226);
            for(int i=Math.max(0,lines.size()-5),row=0;i<lines.size();i++,row++)ui.text(c,lines.get(i),6,88+row*24,22,color());
            ui.text(c,"= "+number(state.answer),6,238,24,color());if(!calcError.isEmpty())for(int i=0;i<Math.min(2,ui.wrap(calcError,16,226).size());i++)ui.text(c,ui.wrap(calcError,16,226).get(i),6,261+i*17,16,color());
            ui.softkeys(c,t("More"),t("Back"));return;}
        if(screen.equals("watch")){ui.title(c,title());ui.centered(c,OrganizerData.elapsed(watchNow(),true),112,28,color());
            int first=Math.max(0,state.laps.size()-6-scroll);for(int i=first,row=0;i<state.laps.size()&&row<6;i++,row++)ui.text(c,(i+1)+"  "+OrganizerData.elapsed(state.laps.get(i),true),8,151+row*22,20,color());
            ui.softkeys(c,t(state.watchRunning?"Stop":"Start"),t("More"));return;}
        if(screen.equals("timer")){ui.title(c,title());long remaining=OrganizerLogic.timerRemaining(state,System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot());
            ui.centered(c,OrganizerData.elapsed(remaining+(remaining>0?999:0),false),138,32,color());ui.centered(c,t(state.timerDeadline>0?"Running":state.timerPaused>0?"Paused":"Set time"),184,20,color());
            ui.softkeys(c,t(state.timerDeadline>0?"Stop":state.timerPaused>0?"Start":"Set"),t("More"));return;}
        list(c,title(),recordRows(),"Select");
    }
    private String number(double value){return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();}
    private String weekday(int monday){Calendar c=Calendar.getInstance();c.set(2024,Calendar.JANUARY,1+monday);return new SimpleDateFormat("EEEE",Locale.getDefault()).format(c.getTime());}
    private List<String> recordRows(){shownIds=new ArrayList<>();List<String> rows=new ArrayList<>();shownIds.add(0);
        if(feature.equals("notes")){rows.add(t("New note"));for(OrganizerData.Note n:state.notes){rows.add(preview(n.text));shownIds.add(n.id);}}
        else if(feature.equals("tasks")){rows.add(t("New task"));for(OrganizerData.Task n:state.tasks){rows.add((n.done?"[x] ":"[ ] ")+preview(n.text)+(n.day.isEmpty()?"":" "+n.day));shownIds.add(n.id);}}
        else if(feature.equals("alarms")){rows.add(t("New alarm"));for(OrganizerData.Alarm a:state.alarms){rows.add(OrganizerData.clock(a.hour*60+a.minute)+" "+t(a.enabled?"On":"Off")+(a.label.isEmpty()?"":" "+a.label));shownIds.add(a.id);}rows.add(t("More"));shownIds.add(Integer.MIN_VALUE);}
        else {rows.add(t("New appointment"));List<OrganizerData.Appointment> events=new ArrayList<>();for(OrganizerData.Appointment a:state.appointments)if(a.day.equals(date))events.add(a);
            Collections.sort(events,(a,b)->Integer.compare(a.minute,b.minute));for(OrganizerData.Appointment a:events){rows.add(OrganizerData.clock(a.minute)+" "+preview(a.text));shownIds.add(a.id);}
            for(OrganizerData.Task task:state.tasks)if(task.day.equals(date)){rows.add((task.done?"[x] ":"[ ] ")+t("Task")+": "+preview(task.text));shownIds.add(-task.id);}}
        return rows;
    }
    private OrganizerData.Note note(int id){for(OrganizerData.Note n:state.notes)if(n.id==id)return n;return null;}
    private OrganizerData.Task task(int id){for(OrganizerData.Task n:state.tasks)if(n.id==id)return n;return null;}
    private OrganizerData.Appointment appointment(int id){for(OrganizerData.Appointment n:state.appointments)if(n.id==id)return n;return null;}
    private String repeatLabel(){if(draftAlarm.weekdays==0)return t("Once");if(draftAlarm.weekdays==127)return t("Every day");StringBuilder b=new StringBuilder();for(int i=0;i<7;i++)if((draftAlarm.weekdays&(1<<i))!=0)b.append(weekday(i).substring(0,2)).append(' ');return b.toString().trim();}
    private List<String> formRows(){List<String> rows=new ArrayList<>();
        if(screen.equals("alarmform")){rows.add(t("Name")+": "+draftAlarm.label);rows.add(t("Time")+": "+OrganizerData.clock(draftAlarm.hour*60+draftAlarm.minute));rows.add(t("Recurrent")+": "+repeatLabel());rows.add(t("Alarm")+": "+t(draftAlarm.enabled?"On":"Off"));}
        else if(screen.equals("taskform")){rows.add(t("Task")+": "+preview(draftText));rows.add(t("Date")+": "+(draftDay.isEmpty()?t("None"):draftDay));rows.add(t("Completed")+": "+t(draftDone?"Yes":"No"));}
        else {rows.add(t("Subject")+": "+preview(draftText));rows.add(t("Date")+": "+draftDay);rows.add(t("Time")+": "+OrganizerData.clock(draftMinute));}
        rows.add(t("Save"));if(target!=0)rows.add(t("Delete"));return rows;
    }
    private String editTitle(){switch(edit){case "note":return t("Note");case "alarmTime":case "eventTime":return t("Time")+" (HH:MM)";case "taskDay":case "eventDay":case "goDate":return t("Date")+" (YYYY-MM-DD)";case "timer":return t("Timer")+" (HH:MM:SS)";case "alarmLabel":return t("Name");case "taskText":return t("Task");default:return t("Subject");}}
    private void beginEdit(String field,String text,String back){edit=field;parent=back;formSelection=selected;screen="edit";editor.set(text);editor.numeric=false;editor.sentenceCase=field.equals("note")||field.equals("alarmLabel");editor.hashSeparators=field.equals("note");editor.maximum=field.equals("note")?12000:field.endsWith("Text")?1000:field.equals("alarmLabel")?120:32;editor.resetCase();startWriting();}
    private boolean isNumericField(){return edit.endsWith("Time")||edit.endsWith("Day")||edit.equals("timer")||edit.equals("goDate");}
    private boolean numericInput(int key,int unicode,int repeat){
        if(key==CLEAR||key==LEFT||key==RIGHT)return editor.key(key,0,repeat);
        if(unicode>='0'&&unicode<='9'||unicode==':'||unicode=='-'){
            // These are literal numeric/date fields, not alphabetic multi-tap.
            if(editor.text.length()<editor.maximum){editor.text=editor.text.substring(0,editor.cursor)+(char)unicode+editor.text.substring(editor.cursor);editor.cursor++;}return true;
        }
        if(unicode=='*'){int ch=edit.endsWith("Day")||edit.equals("goDate")?'-':':';return numericInput(key,ch,repeat);}return false;
    }
    private void drawMonth(Canvas c)throws IOException{
        Calendar selectedDay=OrganizerData.parseDay(date,TimeZone.getDefault()),month=(Calendar)selectedDay.clone();month.set(Calendar.DAY_OF_MONTH,1);
        ui.title(c,new SimpleDateFormat("MMMM yyyy",Locale.getDefault()).format(month.getTime()));
        int textColor=color(),highlight=ui.artwork.color("Highlight_text");Paint pixels=new Paint();pixels.setFilterBitmap(false);
        for(int i=0;i<7;i++)ui.text(c,weekday(i).substring(0,2),4+i*34,86,16,textColor);
        int offset=(month.get(Calendar.DAY_OF_WEEK)+5)%7,days=month.getActualMaximum(Calendar.DAY_OF_MONTH);
        for(int d=1;d<=days;d++){int cell=offset+d-1,x=(cell%7)*34,y=96+(cell/7)*25;boolean active=d==selectedDay.get(Calendar.DAY_OF_MONTH);
            if(active)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(x,y,Math.min(240,x+34),y+25),pixels);
            ui.text(c,String.valueOf(d),x+4,y+21,22,active?highlight:textColor);
            month.set(Calendar.DAY_OF_MONTH,d);String key=OrganizerData.day(month);boolean event=false;for(OrganizerData.Appointment a:state.appointments)if(a.day.equals(key)){event=true;break;}if(!event)for(OrganizerData.Task task:state.tasks)if(task.day.equals(key)&&!task.done){event=true;break;}
            if(event){Paint dot=new Paint();dot.setColor(active?highlight:textColor);c.drawRect(x+4,y+23,x+27,y+24,dot);}
        }
        ui.text(c,date,5,273,18,textColor);ui.softkeys(c,t("View"),t("More"));
    }

    @Override public boolean key(int key,int unicode,int repeat){
        try{
            if(!loadFailure.isEmpty()){if(key==BACK||key==RSK||key==END)ui.exit();else if(key==LSK||key==SELECT)refresh();ui.invalidate();return true;}
            separatorUntil=0;
            if(key==END){persistSession();ui.exit();return true;}
            if(screen.equals("message")){if(key==BACK||key==RSK||key==LSK||key==SELECT){if(noticeReturn.equals("deferred"))ui.exit();else {screen=noticeReturn;notice="";}}else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;}
            else if(screen.equals("confirm")){if(key==LSK||key==SELECT)deleteRecord();else if(key==RSK||key==BACK){screen=parent;selected=returnSelection;}}
            else if(screen.equals("edit")){
                if(writingKeys()&&writing.key(key,unicode,repeat)){/* handled */}
                else if(writingKeys()&&(key==RSK||key==MENU))writing.options();
                else if(key==LSK||key==SELECT)saveEdit();else if(key==BACK||key==RSK){screen=parent;selected=formSelection;}
                else if(isNumericField())numericInput(key,unicode,repeat);else {
                    String before=editor.text;editor.key(key,unicode,repeat);
                    if(unicode==35&&!editor.text.equals(before)){
                        separatorUntil=android.os.SystemClock.uptimeMillis()+900;writing.afterSeparator();
                    }
                }
            }
            else if(screen.equals("calculator"))calculatorKey(key,unicode,repeat);
            else if(screen.equals("watch"))watchKey(key);
            else if(screen.equals("timer"))timerKey(key);
            else if(screen.equals("calendar"))calendarKey(key,unicode);
            else if(screen.equals("note")){if(key==LSK||key==SELECT)showOptions();else if(key==BACK||key==RSK){screen="list";selected=returnSelection;}else if(key==CLEAR)confirmDelete();else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;}
            else if(screen.equals("options")){List<String> rows=optionRows();if(key==UP)selected=Math.max(0,selected-1);else if(key==DOWN)selected=Math.min(rows.size()-1,selected+1);else if(key==LSK||key==SELECT)selectOption();else if(key==RSK||key==BACK){screen=parent;selected=returnSelection;}}
            else if(screen.equals("weekdays")){if(key==UP)selected=Math.max(0,selected-1);else if(key==DOWN)selected=Math.min(6,selected+1);else if(key==SELECT)draftAlarm.weekdays^=1<<selected;else if(key==LSK||key==BACK||key==RSK){screen="alarmform";selected=2;}}
            else if(screen.endsWith("form")){if(key==UP)selected=Math.max(0,selected-1);else if(key==DOWN)selected=Math.min(formRows().size()-1,selected+1);else if(key==SELECT||key==LSK)activateForm();else if(key==RSK||key==BACK){screen=feature.equals("calendar")?"agenda":"list";selected=returnSelection;}}
            else {List<String> rows=recordRows();if(key==UP)selected=Math.max(0,selected-1);else if(key==DOWN)selected=Math.min(rows.size()-1,selected+1);else if(key==LSK||key==SELECT)openRecord();else if(key==MENU)showOptions();else if(key==CLEAR&&selected>0&&selected<shownIds.size()&&shownIds.get(selected)!=Integer.MIN_VALUE){target=shownIds.get(selected);confirmDelete();}else if(key==BACK||key==RSK){if(screen.equals("agenda")){screen="calendar";selected=0;}else ui.exit();}}
            persistSession();ui.invalidate();return true;
        }catch(IOException|IllegalArgumentException|IllegalStateException ex){error(ex);persistSession();ui.invalidate();return true;}
    }
    private void openRecord(){recordRows();selected=Math.max(0,Math.min(selected,shownIds.size()-1));target=shownIds.get(selected);returnSelection=selected;
        if(target==Integer.MIN_VALUE){showOptions();return;}
        if(feature.equals("notes")){if(target==0)beginEdit("note","","list");else {screen="note";scroll=0;}}
        else if(feature.equals("alarms")){OrganizerData.Alarm alarm=state.alarm(target);draftAlarm=alarm==null?new OrganizerData.Alarm():alarm.copy();screen="alarmform";selected=0;}
        else if(feature.equals("tasks")||target<0){if(target<0)target=-target;OrganizerData.Task task=task(target);draftText=task==null?"":task.text;draftDay=task==null?"":task.day;draftDone=task!=null&&task.done;screen="taskform";selected=0;}
        else {OrganizerData.Appointment a=appointment(target);draftText=a==null?"":a.text;draftDay=a==null?date:a.day;draftMinute=a==null?540:a.minute;screen="eventform";selected=0;}
    }
    private void activateForm()throws IOException{
        String s=screen;
        if(s.equals("alarmform")){switch(selected){case 0:beginEdit("alarmLabel",draftAlarm.label,s);return;case 1:beginEdit("alarmTime",OrganizerData.clock(draftAlarm.hour*60+draftAlarm.minute),s);return;case 2:screen="weekdays";selected=0;return;case 3:draftAlarm.enabled=!draftAlarm.enabled;return;case 4:saveForm(s);return;default:confirmDelete();return;}}
        if(selected==0){beginEdit(s.equals("taskform")?"taskText":"eventText",draftText,s);return;}
        if(selected==1){beginEdit(s.equals("taskform")?"taskDay":"eventDay",draftDay,s);return;}
        if(selected==2){if(s.equals("taskform"))draftDone=!draftDone;else beginEdit("eventTime",OrganizerData.clock(draftMinute),s);return;}
        if(selected==3)saveForm(s);else confirmDelete();
    }
    private void saveForm(String form)throws IOException{
        if(form.equals("alarmform")){
            if(state.alarms.size()>=50&&target==0)throw new IllegalArgumentException("Maximum 50 alarms");
            change(s->{OrganizerData.Alarm old=s.alarm(target);OrganizerData.Alarm a=draftAlarm.copy();a.id=old==null?s.allocateId():old.id;a.snooze=0;a.next=OrganizerData.nextAlarm(a,System.currentTimeMillis(),TimeZone.getDefault());if(old!=null)s.alarms.remove(old);s.alarms.add(a);});
            if(target!=0)alarms.clearRinging(target);alarms.reschedule(false);if(draftAlarm.enabled)alarms.requestNotificationPermission(ui.activity);
            selected=0;message(title(),t("Saved")+"\n"+alarms.status(),"list");return;
        }
        String value=draftText.trim();if(value.isEmpty())throw new IllegalArgumentException(t("Enter text"));
        if(form.equals("taskform")){if(!draftDay.isEmpty())OrganizerData.parseDay(draftDay,TimeZone.getDefault());change(s->{OrganizerData.Task a=null;for(OrganizerData.Task item:s.tasks)if(item.id==target)a=item;if(a==null){a=new OrganizerData.Task();a.id=s.allocateId();s.tasks.add(a);}a.text=value;a.day=draftDay;a.done=draftDone;});}
        else {OrganizerData.parseDay(draftDay,TimeZone.getDefault());change(s->{OrganizerData.Appointment a=null;for(OrganizerData.Appointment item:s.appointments)if(item.id==target)a=item;if(a==null){a=new OrganizerData.Appointment();a.id=s.allocateId();s.appointments.add(a);}a.text=value;a.day=draftDay;a.minute=draftMinute;});date=draftDay;}
        screen=feature.equals("calendar")?"agenda":"list";selected=returnSelection;refresh();
    }
    private void saveEdit()throws IOException{
        editor.commit();String value=editor.text.trim();
        switch(edit){
            case "note":if(value.isEmpty())throw new IllegalArgumentException(t("Enter text"));change(s->{OrganizerData.Note n=null;for(OrganizerData.Note item:s.notes)if(item.id==target)n=item;if(n==null){n=new OrganizerData.Note();n.id=s.allocateId();s.notes.add(n);}n.text=editor.text;n.modified=System.currentTimeMillis();});screen="list";selected=returnSelection;return;
            case "alarmLabel":draftAlarm.label=value;break;
            case "alarmTime":int minute=OrganizerData.parseTime(value);draftAlarm.hour=minute/60;draftAlarm.minute=minute%60;break;
            case "taskText":case "eventText":draftText=editor.text;break;
            case "taskDay":if(!value.isEmpty())OrganizerData.parseDay(value,TimeZone.getDefault());draftDay=value;break;
            case "eventDay":OrganizerData.parseDay(value,TimeZone.getDefault());draftDay=value;break;
            case "eventTime":draftMinute=OrganizerData.parseTime(value);break;
            case "goDate":OrganizerData.parseDay(value,TimeZone.getDefault());date=value;screen="calendar";return;
            case "timer":long duration=OrganizerData.duration(value);change(s->OrganizerLogic.startTimer(s,duration,System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot()));alarms.clearRinging(OrganizerData.TIMER_ID);alarms.reschedule(false);alarms.requestNotificationPermission(ui.activity);message(title(),alarms.status(),"timer");return;
            default:throw new IllegalArgumentException("Unknown editor field");
        }
        screen=parent;selected=formSelection;
    }
    private void confirmDelete(){parent=screen;returnSelection=selected;
        if(screen.equals("taskform")){edit="deleteTask";}
        else if(feature.equals("calendar")&&target<0){target=-target;edit="deleteTask";OrganizerData.Task t=task(target);draftText=t==null?"":t.text;}
        else if(feature.equals("notes")){edit="deleteNote";OrganizerData.Note n=note(target);draftText=n==null?"":preview(n.text);}
        else if(feature.equals("tasks")){edit="deleteTask";OrganizerData.Task t=task(target);draftText=t==null?"":t.text;}
        else if(feature.equals("alarms")){edit="deleteAlarm";OrganizerData.Alarm a=state.alarm(target);draftText=a==null?"":OrganizerData.clock(a.hour*60+a.minute)+" "+a.label;}
        else {edit="deleteEvent";OrganizerData.Appointment a=appointment(target);draftText=a==null?"":a.text;}screen="confirm";
    }
    private void deleteRecord()throws IOException{
        change(s->{if(edit.equals("deleteNote"))s.notes.removeIf(n->n.id==target);else if(edit.equals("deleteTask"))s.tasks.removeIf(n->n.id==target);else if(edit.equals("deleteAlarm"))s.alarms.removeIf(n->n.id==target);else s.appointments.removeIf(n->n.id==target);});
        if(edit.equals("deleteAlarm")){alarms.cancel(target);alarms.clearRinging(target);}screen=feature.equals("calendar")?"agenda":"list";selected=0;target=0;
    }
    private void calendarKey(int key,int unicode)throws IOException{
        if(key==LSK||key==SELECT){screen="agenda";selected=0;return;}if(key==RSK||key==MENU){showOptions();return;}if(key==BACK){ui.exit();return;}
        Calendar c=OrganizerData.parseDay(date,TimeZone.getDefault());if(key==LEFT)c.add(Calendar.DAY_OF_MONTH,-1);else if(key==RIGHT)c.add(Calendar.DAY_OF_MONTH,1);else if(key==UP)c.add(Calendar.DAY_OF_MONTH,-7);else if(key==DOWN)c.add(Calendar.DAY_OF_MONTH,7);else if(unicode=='1')c.add(Calendar.MONTH,-1);else if(unicode=='3')c.add(Calendar.MONTH,1);else if(unicode=='5')c=Calendar.getInstance();date=OrganizerData.day(c);
    }
    private long watchNow(){return OrganizerData.watchMillis(state,SystemClock.elapsedRealtime(),System.currentTimeMillis(),boot());}
    private int boot(){return Settings.Global.getInt(ui.activity.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
    private void watchKey(int key)throws IOException{
        if(key==LSK||key==SELECT){long elapsed=SystemClock.elapsedRealtime(),wall=System.currentTimeMillis();int boot=boot();change(s->{if(s.watchRunning){s.watchAccumulated=OrganizerData.watchMillis(s,elapsed,wall,boot);s.watchRunning=false;}else{s.watchRunning=true;s.watchElapsedStart=elapsed;s.watchWallStart=wall;s.watchBoot=boot;}});}
        else if(key==RSK||key==MENU)showOptions();else if(key==BACK)ui.exit();else if(key==UP)scroll=Math.min(Math.max(0,state.laps.size()-6),scroll+1);else if(key==DOWN)scroll=Math.max(0,scroll-1);else if(key==CLEAR)resetWatch();
    }
    private void resetWatch()throws IOException{change(s->{s.watchRunning=false;s.watchAccumulated=0;s.watchElapsedStart=0;s.watchWallStart=0;s.laps.clear();});scroll=0;}
    private void timerKey(int key)throws IOException{
        if(key==LSK||key==SELECT){if(state.timerDeadline>0){change(s->OrganizerLogic.pauseTimer(s,System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot()));alarms.cancel(OrganizerData.TIMER_ID);}
            else if(state.timerPaused>0){change(s->OrganizerLogic.startTimer(s,s.timerPaused,System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot()));alarms.reschedule(false);}
            else beginEdit("timer","00:01:00","timer");}
        else if(key==RSK||key==MENU)showOptions();else if(key==BACK)ui.exit();
    }
    private void calculatorKey(int key,int unicode,int repeat)throws IOException{
        if(key==LSK||key==MENU){showOptions();return;}if(key==BACK||key==RSK){ui.exit();return;}
        if(key==SELECT||unicode=='='){try{double result=new CalculatorEngine(editor.text,state.answer).parse();change(s->{s.answer=result;s.calculation=editor.text;});calcError="";}catch(IllegalArgumentException ex){calcError=ex.getMessage();}return;}
        if(key==UP){insertCalculator("+");return;}if(key==DOWN){insertCalculator("-");return;}if(key==LEFT){insertCalculator("*");return;}if(key==RIGHT){insertCalculator("/");return;}
        if(key==CLEAR){editor.key(key,0,repeat);calcError="";}else if(unicode>=32&&"0123456789.+-*/%^()anspieqrtblogcdu ".indexOf(Character.toLowerCase((char)unicode))>=0)insertCalculator(String.valueOf((char)unicode));
        change(s->s.calculation=editor.text);
    }
    private void insertCalculator(String value)throws IOException{if(editor.text.length()+value.length()>2048)return;editor.text=editor.text.substring(0,editor.cursor)+value+editor.text.substring(editor.cursor);editor.cursor+=value.length();calcError="";change(s->s.calculation=editor.text);}
    private void showOptions(){parent=screen;returnSelection=selected;selected=0;screen="options";optionRows();}
    private void option(List<String> labels,String action,String text){optionActions.add(action);labels.add(t(text));}
    private List<String> optionRows(){List<String> labels=new ArrayList<>();optionActions=new ArrayList<>();
        if(feature.equals("notes")){option(labels,"editNote","Edit");option(labels,"delete","Delete");}
        else if(feature.equals("watch")){option(labels,"lap","New lap");option(labels,"resetWatch","Reset");}
        else if(feature.equals("timer")){option(labels,"setTimer","Set time");option(labels,"resetTimer","Reset");option(labels,"status","Info");}
        else if(feature.equals("calendar")){option(labels,"today","Today");option(labels,"goDate","Go to date");option(labels,"addEvent","New appointment");option(labels,"addTask","New task");}
        else if(feature.equals("calculator")){option(labels,"calculate","Calculate");option(labels,"clearCalc","Clear");option(labels,"ans","ans");for(String x:new String[]{".","(",")","%","^","sqrt(","sin(","cos(","tan(","log(","ln(","pi"})option(labels,"insert:"+x,x);option(labels,"calcHelp","Help");}
        if(feature.equals("alarms")||feature.equals("timer")){option(labels,"exact","Exact alarms");option(labels,"notifications","Notifications");option(labels,"fullscreen","Full-screen alarms");if(feature.equals("alarms"))option(labels,"status","Info");}
        if(labels.isEmpty())option(labels,"status","Info");return labels;
    }
    private void selectOption()throws IOException{optionRows();String action=optionActions.get(Math.min(selected,optionActions.size()-1));screen=parent;selected=returnSelection;
        switch(action){case "editNote":OrganizerData.Note note=note(target);if(note!=null)beginEdit("note",note.text,"note");return;
            case "delete":confirmDelete();return;
            case "lap":long lap=watchNow();change(s->{if(s.laps.size()>=1000)throw new IllegalArgumentException("Maximum 1000 laps");s.laps.add(lap);});scroll=0;return;
            case "resetWatch":resetWatch();return;
            case "setTimer":beginEdit("timer","00:01:00","timer");return;
            case "resetTimer":change(OrganizerLogic::resetTimer);alarms.cancel(OrganizerData.TIMER_ID);alarms.clearRinging(OrganizerData.TIMER_ID);return;
            case "today":date=OrganizerData.day(Calendar.getInstance());screen="calendar";return;
            case "goDate":beginEdit("goDate",date,"calendar");return;
            case "addEvent":screen="agenda";selected=0;openRecord();return;
            case "addTask":target=0;draftText="";draftDay=date;draftDone=false;screen="taskform";selected=0;return;
            case "calculate":calculatorKey(SELECT,0,0);return;
            case "clearCalc":editor.set("");calcError="";change(s->s.calculation="");return;
            case "ans":insertCalculator("ans");return;
            case "calcHelp":message(title(),"Digits enter numbers. D-pad: up +, down −, left ×, right ÷. Centre =. More has decimal, brackets and functions. Clear deletes one character. Angles are degrees.","calculator");return;
            case "exact":alarms.openExactConsent(ui.activity);message(title(),alarms.status(),screen);return;
            case "notifications":alarms.requestNotificationPermission(ui.activity);alarms.openNotificationSettings(ui.activity);return;
            case "fullscreen":alarms.openFullScreenConsent(ui.activity);message(title(),alarms.status(),screen);return;
            case "status":message(title(),alarms.status(),screen);return;
            default:if(action.startsWith("insert:"))insertCalculator(action.substring(7));
        }
    }
    @Override public void resume(){foreground=true;refresh();try{alarms.reschedule(false);}catch(IOException|RuntimeException ex){loadFailure="Could not restore alarm schedules. Existing data has been preserved.";}main.removeCallbacks(ticker);main.post(ticker);ui.invalidate();}
    @Override public void pause(){foreground=false;main.removeCallbacks(ticker);persistSession();}
    @Override public void destroy(){pause();}
    @Override public void permissionResult(int request,String[] permissions,int[] grants){if(request==OrganizerAlarms.NOTIFICATION_PERMISSION){if(screen.equals("message"))notice=alarms.status();try{alarms.restoreNotifications();}catch(IOException ex){error(ex);}ui.invalidate();}}

    @Override public Bundle save(){Bundle b=new Bundle();b.putString("feature",feature);b.putString("entry",entry);b.putString("screen",screen);b.putString("edit",edit);b.putString("parent",parent);b.putString("notice",notice);b.putString("noticeReturn",noticeReturn);b.putString("noticeTitle",noticeTitle);b.putString("date",date);b.putString("draftText",draftText);b.putString("draftDay",draftDay);b.putString("calcError",calcError);b.putInt("selected",selected);b.putInt("returnSelection",returnSelection);b.putInt("target",target);b.putInt("scroll",scroll);b.putInt("formSelection",formSelection);b.putInt("draftMinute",draftMinute);b.putBoolean("draftDone",draftDone);b.putString("alarmLabel",draftAlarm.label);b.putInt("alarmHour",draftAlarm.hour);b.putInt("alarmMinute",draftAlarm.minute);b.putInt("alarmWeekdays",draftAlarm.weekdays);b.putBoolean("alarmEnabled",draftAlarm.enabled);b.putBundle("editor",editor.save());return b;}
    @Override public void restore(Bundle b){if(b==null)return;feature=b.getString("feature","notes");entry=b.getString("entry","");screen=b.getString("screen","list");edit=b.getString("edit","");parent=b.getString("parent","list");notice=b.getString("notice","");noticeReturn=b.getString("noticeReturn","list");noticeTitle=b.getString("noticeTitle","");date=b.getString("date",OrganizerData.day(Calendar.getInstance()));draftText=b.getString("draftText","");draftDay=b.getString("draftDay","");calcError=b.getString("calcError","");selected=Math.max(0,b.getInt("selected"));returnSelection=Math.max(0,b.getInt("returnSelection"));target=b.getInt("target");scroll=Math.max(0,b.getInt("scroll"));formSelection=b.getInt("formSelection");draftMinute=b.getInt("draftMinute",540);draftDone=b.getBoolean("draftDone");draftAlarm=new OrganizerData.Alarm();draftAlarm.label=b.getString("alarmLabel","");draftAlarm.hour=b.getInt("alarmHour",7);draftAlarm.minute=b.getInt("alarmMinute");draftAlarm.weekdays=b.getInt("alarmWeekdays");draftAlarm.enabled=b.getBoolean("alarmEnabled",true);editor.restore(b.getBundle("editor"));startWriting();refresh();}
    private void persistSession(){Bundle b=save();SharedPreferences.Editor p=session.edit().clear();for(String key:b.keySet()){Object value=b.get(key);if(value instanceof String)p.putString(key,(String)value);else if(value instanceof Integer)p.putInt(key,(Integer)value);else if(value instanceof Boolean)p.putBoolean(key,(Boolean)value);}p.putString("editorText",editor.text).putInt("editorCursor",editor.cursor).putInt("editorMaximum",editor.maximum).apply();}
    private void loadSession(){Bundle b=new Bundle();for(Map.Entry<String,?> entry:session.getAll().entrySet()){Object value=entry.getValue();if(value instanceof String)b.putString(entry.getKey(),(String)value);else if(value instanceof Integer)b.putInt(entry.getKey(),(Integer)value);else if(value instanceof Boolean)b.putBoolean(entry.getKey(),(Boolean)value);}Bundle e=new Bundle();e.putString("text",session.getString("editorText",""));e.putInt("cursor",session.getInt("editorCursor",0));e.putInt("maximum",session.getInt("editorMaximum",4000));b.putBundle("editor",e);restore(b);}
}
