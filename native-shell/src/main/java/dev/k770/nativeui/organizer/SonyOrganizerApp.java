package dev.k770.nativeui.organizer;

import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import dev.k770.nativeui.*;
import dev.k770.launcher.CalculatorEngine;
import java.io.IOException;
import java.util.*;

/** Local organizer tools on the shared original 240x320 Sony Canvas and physical-key editor. */
public final class SonyOrganizerApp implements SonyApp {
    private final SonyUi ui;
    private final OrganizerStore store;
    private Runnable standby;
    public void onShowInStandby(Runnable action){standby=action;}
    private final NotesView notes;
    private final CalendarView calendar;
    private final PlannerFields fields;
    private int deleteRow;
    private String deleteParent="list";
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
    private final AlarmPanel alarmPanel;
    private final CalculatorView calculator;
    private final PocketCalculator pocket=new PocketCalculator();
    private final StopwatchView watch;
    private final TimerView timer;
    private final AlarmView dialogs;
    private int lapIndex,timerCursor;
    private String timerDigits="000000",timerPreset="000000";
    private int currentBoot=-1;
    private OrganizerData.State state=new OrganizerData.State();
    private String loadFailure="",calcError="";
    private List<Integer> shownIds=new ArrayList<>();
    private List<String> optionActions=new ArrayList<>();
    private final Map<String,String> labels=new HashMap<>();
    private long refreshedAt,revision;
    private final Runnable ticker=new Runnable(){@Override public void run(){if(!foreground)return;long now=SystemClock.elapsedRealtime();if(now-refreshedAt>=1000){refresh();refreshedAt=now;}ui.invalidate();main.postDelayed(this,screen.equals("watch")?50:250);}};

    private final dev.k770.nativeui.writing.WritingSession writing;
    @Override public boolean writingKeys(){return screen.equals("edit")&&!isNumericField();}
    private long separatorUntil;
    private void startWriting(){
        separatorUntil=0;
        if(writingKeys()){editor.sentenceCase=editor.hashSeparators=true;writing.reset();}
    }
    public SonyOrganizerApp(SonyUi ui){
        this(ui,new OrganizerStore(ui.activity),ui.activity.getSharedPreferences("sony-organizer-ui",Context.MODE_PRIVATE),
                new OrganizerAlarms(ui.activity));
    }
    SonyOrganizerApp(SonyUi ui,OrganizerStore store,SharedPreferences session,OrganizerAlarms alarms){
        this.ui=ui;this.store=store;this.session=session;this.alarms=alarms;
        writing=new dev.k770.nativeui.writing.WritingSession(ui,editor);
        calculator=new CalculatorView(ui);watch=new StopwatchView(ui);
        timer=new TimerView(ui);dialogs=new AlarmView(ui);currentBoot=boot();
        notes=new NotesView(ui);calendar=new CalendarView(ui);fields=new PlannerFields(ui);
        alarmPanel=new AlarmPanel(ui,store,alarms,this::refresh,value->beginEdit("alarmLabel",value,"list"));
        loadSession();refresh();
    }
    public boolean watchInBackground(){return state.watchRunning&&loadFailure.isEmpty()&&!(foreground&&feature.equals("watch"));}
    public void drawStandby(Canvas c)throws IOException{
        if(revision!=OrganizerStore.revision())refresh();
        if(state.timerDeadline>0&&loadFailure.isEmpty()){
            long remaining=OrganizerLogic.timerRemaining(state,System.currentTimeMillis(),SystemClock.elapsedRealtime(),currentBoot);
            timer.standby(c,remaining);
        }
        if(state.pinnedNoteId!=0&&loadFailure.isEmpty()){
            OrganizerData.Note pinned=note(state.pinnedNoteId);
            if(pinned!=null)notes.standby(c,pinned.text);
        }
    }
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
        if(newEntry){if(feature.equals("alarms"))alarmPanel.leave();fields.clear();fields.week=false;feature=next;selected=0;target=0;scroll=0;notice="";screen=homeScreen(next);entry=id;}
        feature=next;labels.clear();startWriting();refresh();if(feature.equals("calculator")&&newEntry){editor.set(state.calculation);editor.numeric=false;editor.maximum=2048;}
        if(feature.equals("timer")){
            screen="timer";timerCursor=0;
            boolean restart=arguments!=null&&"restart".equals(arguments.getString("id"));
            timerDigits=state.timerPaused>0?timerText(state.timerPaused):
                    restart||state.timerDeadline>0?timerPreset:"000000";
            if(state.timerDeadline>0&&timerDigits.equals("000000"))
                timerDigits=timerText(OrganizerLogic.timerRemaining(state,System.currentTimeMillis(),SystemClock.elapsedRealtime(),currentBoot));
        }
        if(feature.equals("watch")){screen="watch";lapIndex=state.laps.size();}
        if(feature.equals("codememo"))message(title(),"Code memo is not implemented. The original security and master-key workflow has not been reproduced.","deferred");
        persistSession();ui.invalidate();return true;
    }
    private String homeScreen(String kind){if(kind.equals("watch")||kind.equals("timer")||kind.equals("calendar"))return kind;if(kind.equals("calculator"))return "calculator";return "list";}
    private String t(String text){String found=labels.get(text);if(found!=null)return found;try{found=ui.text(text);}catch(IOException absent){found=text;}labels.put(text,found);return found;}
    private String label(String symbol,String fallback){try{return ui.label(symbol);}catch(IOException absent){return t(fallback);}}
    private String title(){switch(feature){case "notes":return label("MENU_NT_NOTES_TXT","Notes");case "tasks":return label("MENU_CALE_TODOS_TXT","Tasks");case "alarms":return label("MENU_TR_ALARMS_TXT","Alarms");case "calendar":return label("MENU_CALE_CALENDAR_TXT","Calendar");case "calculator":return label("MENU_CALCULATOR_TXT","Calculator");case "watch":return label("MENU_STOP_WATCH_TXT","Stopwatch");case "timer":return label("MENU_TR_TIMER_TXT","Timer");default:return label("MENU_CODEWALLET_TXT","Code memo");}}
    private int color()throws IOException{return ui.artwork.color("Text");}
    private void refresh(){try{revision=OrganizerStore.revision();state=store.read();loadFailure="";}catch(IOException ex){loadFailure="Could not read organizer data. Existing data has been preserved.";}}
    private void change(OrganizerStore.Change change)throws IOException{state=store.change(change);}
    private void message(String title,String value,String back){noticeTitle=title;notice=value;noticeReturn=back;scroll=0;screen="message";}
    private void error(Exception failure){message(t("Error"),failure.getMessage()==null?"Could not save organizer data.":failure.getMessage(),screen);}
    private void list(Canvas c,String title,List<String> rows,String left)throws IOException{selected=Math.max(0,Math.min(selected,rows.size()-1));ui.list(c,title,rows,selected,t(left),t("Back"));}
    private static String preview(String text){int n=text.indexOf('\n');String v=n<0?text:text.substring(0,n);return v.isEmpty()?" ":v;}

    @Override public void draw(Canvas c)throws IOException{
        if(!loadFailure.isEmpty()){ui.message(c,title(),loadFailure,scroll,t("Retry"),t("Back"));return;}
        if(screen.equals("message")){ui.message(c,noticeTitle,notice,scroll,t("OK"),t("Back"));return;}
        if(feature.equals("alarms")&&screen.equals("list")){alarmPanel.draw(c,state);return;}
        if(screen.equals("confirm")){
            ui.message(c,t("Delete"),(edit.equals("deleteEvent")&&appointment(target)!=null&&appointment(target).recurrence!=0?"Delete entire series?":t("Delete?"))+"\n"+preview(draftText),0,t("Yes"),t("No"));return;
        }
        if(screen.equals("numeric")){fields.draw(c,fieldTitle(),t(edit.equals("reminderDay")?"Continue":"OK"));return;}
        if(screen.equals("taskType")){
            ui.displayChoices(c,t("Add"),new String[]{t("Task"),t("Phone call")},new int[]{58853,58856},selected);return;
        }
        if(screen.equals("askReminder")){ui.message(c,t("Reminder"),t("Set reminder?"),0,t("Yes"),t("No"));return;}
        if(screen.equals("duration")){radio(c,"Duration",DURATION_NAMES,Math.min(6,durationIndex()));return;}
        if(screen.equals("recurrence")){radio(c,"Recurrence",REPEAT_CHOICES,fields.recurrence);return;}
        if(screen.equals("reminders")){radio(c,"Reminder",reminderOptions(),reminderIndex());return;}
        if(screen.equals("record")){drawRecord(c);return;}
        if(screen.equals("edit")){
            if(edit.equals("note"))ui.smallEditor(c,t("Note"),null,editor,t("Save"),t("More"),60206);
            else if(edit.equals("location")||edit.equals("description")){
                boolean location=edit.equals("location");
                ui.smallEditor(c,t("Appointment"),t(location?"Location:":"Description:"),editor,t("OK"),t("More"),location?60210:0);
                if(!location)c.drawBitmap(ui.artwork.icon(60209),10,99,null);
            }
            else if(edit.equals("phone"))ui.smallEditor(c,t("Phone call"),t("Number:"),editor,t("Continue"),"",60185);
            else if(edit.equals("taskText")||edit.equals("eventText")){
                boolean task=edit.equals("taskText");
                ui.smallEditor(c,t(task?"Task":"Appointment"),t("Subject:"),editor,t(task?"Continue":"OK"),t("More"),task?60212:60211);
            }else if(edit.equals("alarmLabel"))ui.smallEditor(c,t("Alarm text"),t("Alarm text:"),editor,t("OK"),t("More"),60180);
            else ui.editor(c,editTitle(),editor,t("Save"),t(writingKeys()?"More":"Cancel"));
            if(writingKeys()){
                boolean small=edit.equals("location")||edit.equals("description")||edit.equals("note")||edit.equals("alarmLabel")||edit.equals("eventText")||edit.equals("taskText");
                writing.draw(c,small);
                if(editor.cursor>0&&writing.standard()&&android.os.SystemClock.uptimeMillis()<separatorUntil)
                    ui.standardSeparators(c,editor.text.charAt(editor.cursor-1),small?128:138,small?76:32);
            }
            return;
        }
        if(screen.equals("options")){
            if(feature.equals("notes")||feature.equals("calendar")||feature.equals("tasks")){
                List<String> options=optionRows();
                if(parent.equals("note"))drawNote(c);
                else if(parent.equals("record"))drawRecord(c);
                else if(parent.equals("calendar"))drawMonth(c);
                else if(feature.equals("notes"))notes.list(c,state,returnSelection,state.pinnedNoteId);
                else drawRecords(c,returnSelection);
                c.drawColor(0x50787878);
                ui.messageMore(c,options,selected,t("Select"),"");
            }else list(c,t("More"),optionRows(),"Select");
            return;
        }
        if(screen.equals("eventform")){drawEventForm(c);return;}
        if(screen.equals("taskform")){
            List<String> rows=formRows();
            selected=Math.max(0,Math.min(rows.size()-1,selected));
            ui.list(c,title(),rows,selected,t(selected==rows.size()-1?"Save":"Edit"),t("Save"));return;
        }
        if(screen.equals("calendar")){drawMonth(c);return;}
        if(screen.equals("agenda")||feature.equals("tasks")){drawRecords(c,selected);return;}
        if(screen.equals("note")){drawNote(c);return;}
        if(feature.equals("notes")){notes.list(c,state,selected,state.pinnedNoteId);return;}
        if(screen.equals("calculator")||screen.equals("memory")){
            calculator.draw(c,title(),pocket.first,pocket.second(),pocket.result,pocket.memory,pocket.selected);
            if(screen.equals("memory")){
                // Step 009 lifts the black rule to RGB565 (90,93,90).
                int saved=c.save();c.clipRect(0,28,240,290);
                c.drawColor(0x66e2e8e2);c.restoreToCount(saved);
                ui.messageMore(c,Arrays.asList(t("Save"),t("Retrieve"),t("Clear memory"),"+/-"),selected,t("Select"),"",0,pocket.memory.isEmpty()?6:0);
            }else if(!pocket.error.isEmpty())dialogs.popup(c,t(pocket.error),0,t("OK"),"");
            return;
        }
        if(screen.equals("scientific")){ui.title(c,title());
            List<String> lines=ui.wrap(editor.text.substring(0,editor.cursor)+"|"+editor.text.substring(editor.cursor),22,226);
            for(int i=Math.max(0,lines.size()-5),row=0;i<lines.size();i++,row++)ui.text(c,lines.get(i),6,88+row*24,22,color());
            ui.text(c,"= "+number(state.answer),6,238,24,color());if(!calcError.isEmpty())for(int i=0;i<Math.min(2,ui.wrap(calcError,16,226).size());i++)ui.text(c,ui.wrap(calcError,16,226).get(i),6,261+i*17,16,color());
            ui.softkeys(c,t("More"),t("Back"));return;}
        if(screen.equals("watch")||screen.equals("watchExit")){
            watch.draw(c,title(),state,watchNow(),Math.min(lapIndex,state.laps.size()));
            if(screen.equals("watchExit"))dialogs.popup(c,ui.artwork.language.slot(2168),0,t("Yes"),t("No"));
            return;
        }
        if(screen.equals("timer")){
            timer.draw(c,title(),timerDigits,timerCursor,state.timerDeadline>0||state.timerPaused>0);
            return;
        }
        list(c,title(),recordRows(),"Select");
    }
    private String number(double value){return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();}
    private List<String> recordRows(){shownIds=new ArrayList<>();List<String> rows=new ArrayList<>();shownIds.add(0);
        if(feature.equals("notes")){rows.add(t("New note"));for(OrganizerData.Note n:state.notes){rows.add(preview(n.text));shownIds.add(n.id);}}
        else if(feature.equals("tasks")){rows.add(t("New task"));for(OrganizerData.Task n:state.tasks){rows.add(preview(n.text));shownIds.add(n.id);}}
        else {rows.add(t("New appointm."));List<OrganizerData.Appointment> events=new ArrayList<>();for(OrganizerData.Appointment a:state.appointments)if(a.occurs(date))events.add(a);
            Collections.sort(events,(a,b)->Integer.compare(a.minute,b.minute));for(OrganizerData.Appointment a:events){rows.add(PlannerFields.range(a.minute,a.duration)+" "+preview(a.text));shownIds.add(a.id);}
            for(OrganizerData.Task task:state.tasks)if(task.day.equals(date)){rows.add((task.done?"[x] ":"[ ] ")+t("Task")+": "+preview(task.text));shownIds.add(-task.id);}}
        return rows;
    }
    private OrganizerData.Note note(int id){for(OrganizerData.Note n:state.notes)if(n.id==id)return n;return null;}
    private OrganizerData.Task task(int id){for(OrganizerData.Task n:state.tasks)if(n.id==id)return n;return null;}
    private OrganizerData.Appointment appointment(int id){for(OrganizerData.Appointment n:state.appointments)if(n.id==id)return n;return null;}
    private List<String> formRows(){
            List<String> rows=new ArrayList<>();
            rows.add(t("Subject")+": "+preview(draftText));
            rows.add(t("Date")+": "+(draftDay.isEmpty()?t("None"):PlannerFields.label(draftDay)));
            rows.add(t("Completed")+": "+t(draftDone?"Yes":"No"));
            if(!fields.phone.isEmpty())rows.add(t("Number")+": "+fields.phone);
            rows.add(t("Reminder")+": "+(fields.reminder==0?t("None"):PlannerFields.reminderText(fields.reminder)));
            rows.add(t("Save"));return rows;
    }
    private String editTitle(){switch(edit){case "note":return t("Note");case "eventTime":return t("Time")+" (HH:MM)";case "taskDay":case "eventDay":case "goDate":return t("Date")+" (YYYY-MM-DD)";case "alarmLabel":return t("Name");case "location":return t("Location");case "description":return t("Description");case "taskText":return t("Task");default:return t("Subject");}}
    private void beginEdit(String field,String text,String back){edit=field;parent=back;formSelection=selected;screen="edit";editor.set(text);editor.numeric=field.equals("phone");editor.sentenceCase=field.equals("note")||field.equals("alarmLabel");editor.hashSeparators=field.equals("note");editor.maximum=field.equals("note")?12000:field.equals("description")?4000:field.equals("location")?500:field.endsWith("Text")?1000:field.equals("alarmLabel")?120:32;editor.resetCase();startWriting();}
    private boolean isNumericField(){return edit.equals("phone")||edit.endsWith("Time")||edit.endsWith("Day")||edit.equals("goDate");}
    private boolean numericInput(int key,int unicode,int repeat){
        if(key==CLEAR||key==LEFT||key==RIGHT)return editor.key(key,0,repeat);
        if(unicode>='0'&&unicode<='9'||unicode==':'||unicode=='-'){
            // These are literal numeric/date fields, not alphabetic multi-tap.
            if(editor.text.length()<editor.maximum){editor.text=editor.text.substring(0,editor.cursor)+(char)unicode+editor.text.substring(editor.cursor);editor.cursor++;}return true;
        }
        if(unicode=='*'){int ch=edit.endsWith("Day")||edit.equals("goDate")?'-':':';return numericInput(key,ch,repeat);}return false;
    }
    private void drawMonth(Canvas c)throws IOException{
        calendar.draw(c,date,state,fields.week,fields.sunday);
    }
    private void drawNote(Canvas c)throws IOException{
        OrganizerData.Note n=note(target);
        if(n!=null)notes.view(c,n.text,scroll);
        else notes.list(c,state,0,state.pinnedNoteId);
    }
    private void drawRecords(Canvas c,int row)throws IOException{
        List<String> rows=recordRows();
        int[] icons=new int[rows.size()];
        if(feature.equals("tasks"))for(int i=1;i<rows.size();i++){
            OrganizerData.Task task=state.tasks.get(i-1);
            icons[i]=task.done?58851:task.phone.isEmpty()?58853:58856;
        }
        row=Math.min(row,rows.size()-1);
        String heading=feature.equals("tasks")?title():PlannerFields.label(date);
        ui.securityRows(c,heading,rows.toArray(new String[0]),icons,row,t(row==0?"Add":"View"),row==0?"":t("More"));
    }
    private boolean taskRecord(){return feature.equals("tasks")||target<0;}
    private String recordText(){
        if(taskRecord()){
            OrganizerData.Task item=task(Math.abs(target));
            if(item==null)return "";
            return item.text+(item.phone.isEmpty()?"":"\n"+item.phone)+(item.day.isEmpty()?"":"\n"+PlannerFields.label(item.day))
                    +(item.reminder==0?"":"\n"+PlannerFields.reminderText(item.reminder))+"\n"+t(item.done?"Done":"Not done");
        }
        OrganizerData.Appointment event=appointment(target);
        if(event==null)return "";
        return PlannerFields.range(event.minute,event.duration)+"\n"+PlannerFields.label(date)+"\n"+event.text
                +(event.recurrence==0?"":"\n"+t(REPEATS[event.recurrence])+" "+t("from")+" "+PlannerFields.label(event.day))
                +(event.location.isEmpty()?"":"\n("+event.location+")")+(event.description.isEmpty()?"":"\n"+event.description)
                +(event.reminder==0?"":"\n"+PlannerFields.reminderText(event.reminder));
    }
    private void drawRecord(Canvas c)throws IOException{
        String value=recordText();
        int end=value.indexOf('\n');
        String subject=taskRecord()?(end<0?value:value.substring(0,end)):appointment(target)==null?"":preview(appointment(target).text);
        ui.message(c,subject,value,scroll,t("OK"),t("More"));
    }

    @Override public boolean key(int key,int unicode,int repeat){
        try{
            if(!loadFailure.isEmpty()){if(key==BACK||key==RSK||key==END)ui.exit();else if(key==LSK||key==SELECT)refresh();ui.invalidate();return true;}
            separatorUntil=0;
            if(key==END){persistSession();ui.exit();return true;}
            if(repeat>0&&(key==LSK||key==SELECT||key==RSK||key==MENU||key==BACK))return true;
            if(screen.equals("message")){if(key==BACK||key==RSK||key==LSK||key==SELECT){if(noticeReturn.equals("deferred"))ui.exit();else {screen=noticeReturn;notice="";}}else if(key==UP)scroll=Math.max(0,scroll-1);else if(key==DOWN)scroll++;}
            else if(screen.equals("confirm")){if(key==LSK||key==SELECT)deleteRecord();else if(key==RSK||key==BACK){screen=deleteParent;selected=deleteRow;}}
            else if(feature.equals("alarms")&&screen.equals("list"))alarmPanel.key(key,unicode,state);
            else if(screen.equals("numeric"))numericKey(key,unicode);
            else if(screen.equals("taskType")){
                if(key==UP||key==DOWN)selected=1-selected;
                else if(key==BACK||key==RSK)returnToRecords();
                else if(key==SELECT||key==LSK){
                    fields.phone="";
                    if(selected==1)beginEdit("phone","","taskType");else beginEdit("taskText","","taskType");
                }
            }else if(screen.equals("askReminder")){
                if(key==BACK)beginEdit("taskText",draftText,"taskType");
                else if(key==LSK||key==SELECT)startReminder("askReminder");
                else if(key==RSK){fields.reminder=0;saveForm("taskform");}
            }else if(screen.equals("duration")||screen.equals("reminders")||screen.equals("recurrence"))choiceKey(key);
            else if(screen.equals("edit")){
                if(writingKeys()&&writing.key(key,unicode,repeat)){/* handled */}
                else if(writingKeys()&&(key==RSK||key==MENU))writing.options();
                else if(key==LSK||key==SELECT)saveEdit();else if(key==BACK||key==RSK){screen=parent;selected=formSelection;}
                else if(edit.equals("phone")){
                    if(key==CLEAR||key==LEFT||key==RIGHT)editor.key(key,0,repeat);
                    else if((unicode>='0'&&unicode<='9'||unicode=='+'||unicode=='*'&&editor.cursor==0)&&editor.text.length()<32){
                        editor.replaceRange(editor.cursor,editor.cursor,unicode=='*'?"+":Character.toString((char)unicode));
                    }
                }else if(isNumericField())numericInput(key,unicode,repeat);else {
                    String before=editor.text;editor.key(key,unicode,repeat);
                    if(unicode==35&&!editor.text.equals(before)){
                        separatorUntil=android.os.SystemClock.uptimeMillis()+900;writing.afterSeparator();
                    }
                }
            }
            else if(screen.equals("calculator")||screen.equals("memory"))pocketKey(key,unicode);
            else if(screen.equals("scientific"))calculatorKey(key,unicode,repeat);
            else if(screen.equals("watchExit")){
                if(key==LSK||key==SELECT||key==RSK){
                    if(key==RSK)resetWatch();
                    screen="watch";ui.exit();
                }else if(key==BACK)screen="watch";
            }
            else if(screen.equals("watch"))watchKey(key);
            else if(screen.equals("timer"))timerKey(key,unicode);
            else if(screen.equals("calendar"))calendarKey(key,unicode);
            else if(screen.equals("note")||screen.equals("record")){
                if(key==RSK||key==MENU)showOptions();
                else if(key==BACK||key==LSK||key==SELECT)returnToRecords();
                else if(key==CLEAR)confirmDelete();
                else if(key==UP)scroll=Math.max(0,scroll-1);
                else if(key==DOWN){
                    OrganizerData.Note n=note(target);
                    int max=screen.equals("note")&&n!=null?notes.maxScroll(n.text):Math.max(0,ui.wrap(recordText(),20,230).size()-9);
                    scroll=Math.min(max,scroll+1);
                }
            }else if(screen.equals("options")){
                int size=optionRows().size();
                if(size==0){screen=parent;selected=returnSelection;}
                else if(key==UP||key==DOWN)selected=(selected+(key==UP?size-1:1))%size;
                else if(key==LSK||key==SELECT)selectOption();
                else if(key==RSK||key==BACK){screen=parent;selected=returnSelection;}
            }
            else if(screen.equals("eventform")){
                int size=fields.details?4:5;
                if(key==LEFT||key==RIGHT){fields.details=!fields.details;selected=0;}
                else if(key==UP||key==DOWN)selected=(selected+(key==UP?size-1:1))%size;
                else if(key==LSK||key==SELECT)activateEvent();
                else if(key==RSK)saveForm("eventform");
                else if(key==BACK)returnToRecords();
            }
            else if(screen.endsWith("form")){
                if(key==UP)selected=Math.max(0,selected-1);
                else if(key==DOWN)selected=Math.min(formRows().size()-1,selected+1);
                else if(key==SELECT||key==LSK)activateForm();
                else if(key==RSK)saveForm(screen);
                else if(key==BACK)returnToRecords();
            }else{
                int count=recordRows().size();
                if(key==UP||key==DOWN)selected=(selected+(key==UP?count-1:1))%count;
                else if(key==LSK||key==SELECT)openRecord();
                else if(screen.equals("agenda")&&(key==LEFT||key==RIGHT)){calendarKey(key,0);selected=0;}
                else if((key==MENU||key==RSK||key==CLEAR)&&selected>0&&selected<shownIds.size()){
                    fields.origin=screen;fields.originRow=selected;target=shownIds.get(selected);
                    if(key==CLEAR)confirmDelete();else showOptions();
                }else if(key==BACK){if(screen.equals("agenda")){screen="calendar";selected=0;}else ui.exit();}
            }
            persistSession();ui.invalidate();return true;
        }catch(IOException|IllegalArgumentException|IllegalStateException ex){error(ex);persistSession();ui.invalidate();return true;}
    }
    private void openRecord(){recordRows();selected=Math.max(0,Math.min(selected,shownIds.size()-1));target=shownIds.get(selected);returnSelection=selected;
        fields.origin=screen;fields.originRow=selected;scroll=0;
        if(feature.equals("notes")){if(target==0)beginEdit("note","","list");else screen="note";}
        else if(target!=0)screen="record";
        else newRecord(feature.equals("tasks"));
    }
    private void returnToRecords(){
        screen=fields.origin;selected=fields.originRow;scroll=0;
    }
    private void newRecord(boolean task){
        fields.clear();target=0;selected=0;draftText="";draftMinute=480;draftDone=false;
        draftDay=feature.equals("calendar")?date:"";
        screen=task?"taskType":"eventform";
    }
    private void editRecord(boolean copy)throws IOException{
        fields.clear();
        if(taskRecord()){
            OrganizerData.Task item=task(Math.abs(target));
            if(item==null)throw new IOException("Task no longer available");
            draftDone=!copy&&item.done;draftText=item.text;draftDay=item.day;fields.phone=item.phone;
            fields.reminder=copy?0:item.reminder;target=copy?0:item.id;screen="taskform";
        }else{
            OrganizerData.Appointment event=appointment(target);
            if(event==null)throw new IOException("Appointment no longer available");
            draftText=event.text;draftDay=event.day;draftMinute=event.minute;fields.duration=event.duration;
            fields.recurrence=event.recurrence;fields.location=event.location;fields.description=event.description;fields.reminder=copy?0:event.reminder;
            target=copy?0:event.id;screen="eventform";
        }
        selected=0;
    }
    private void activateForm()throws IOException{
        String s=screen;
        if(selected==0){beginEdit(s.equals("taskform")?"taskText":"eventText",draftText,s);return;}
        if(selected==formRows().size()-1){saveForm(s);return;}
        if(selected==1){
            field("day",draftDay.isEmpty()?OrganizerData.day(Calendar.getInstance()):draftDay,s);return;
        }
        if(selected==2){draftDone=!draftDone;if(draftDone)fields.reminder=0;return;}
        if(selected==3&&!fields.phone.isEmpty()){beginEdit("phone",fields.phone,s);return;}
        parent=s;formSelection=selected;screen="reminders";selected=reminderIndex();
    }
    private static final List<Integer> DURATIONS=Arrays.asList(30,60,90,120,180,240);
    private static final String[] DURATION_NAMES={"0.5 hour","1 hour","1.5 hours","2 hours","3 hours","4 hours","Other"};
    private static final String[] REPEATS={"No recurrences","Daily","Weekly","Monthly","Yearly"};
    private static final String[] REPEAT_CHOICES={"No recurrence","Set daily","Set weekly","Set monthly","Set yearly"};
    private static final int[] OFFSETS={0,5,10,15,30,60};
    private int durationIndex(){
        int index=DURATIONS.indexOf(fields.duration);return index<0?6:index;
    }
    private boolean allDay(){return draftMinute==0&&fields.duration==1440;}
    private void drawEventForm(Canvas c)throws IOException{
        boolean details=fields.details;
        String[] names=details?new String[]{t("Location"),t("Description"),t("All day"),t("Recurrence")}:
                new String[]{t("Subject"),t("Start time"),t("Duration"),t("Reminder"),t("Start date")};
        selected=Math.min(selected,names.length-1);
        String[] values=details?new String[]{fields.location,fields.description,t(allDay()?"On":"Off"),t(REPEATS[fields.recurrence])}:
                new String[]{draftText,OrganizerData.clock(draftMinute),durationIndex()<6?t(DURATION_NAMES[durationIndex()]):OrganizerData.clock(fields.duration),
                        fields.reminder==0?t("None"):PlannerFields.reminderText(fields.reminder),PlannerFields.label(draftDay)};
        String action=(details?selected<2:selected==0)&&values[selected].isEmpty()?"Add":
                (details?selected>=2:selected==2||selected==3)?"Select":"Edit";
        for(int i=0;i<values.length;i++)values[i]=preview(values[i]);
        ui.appointmentRows(c,t(details?"Details":"General"),details?1:0,names,values,selected,t(action),t("Save"));
    }
    private void activateEvent(){
        String s="eventform";
        formSelection=selected;parent=s;
        if(fields.details){
            switch(selected){
                case 0:beginEdit("location",fields.location,s);break;
                case 1:beginEdit("description",fields.description,s);break;
                case 2:
                    if(allDay()){draftMinute=fields.timedStart;fields.duration=fields.timedLength;}
                    else{fields.timedStart=draftMinute;fields.timedLength=fields.duration;draftMinute=0;fields.duration=1440;}
                    break;
                case 3:screen="recurrence";selected=fields.recurrence;break;
            }
        }else switch(selected){
            case 0:beginEdit("eventText",draftText,s);break;
            case 1:timeField("start",draftMinute,s);break;
            case 2:screen="duration";selected=durationIndex();break;
            case 3:screen="reminders";selected=reminderIndex();break;
            case 4:field("day",draftDay,s);break;
        }
    }
    private void radio(Canvas c,String title,String[] names,int checked)throws IOException{
        String[] labels=new String[names.length];int[] icons=new int[names.length];
        for(int i=0;i<names.length;i++){labels[i]=t(names[i]);icons[i]=i==checked?58914:60983;}
        ui.securityRows(c,t(title),labels,icons,selected,t("Select"),"");
    }
    private String[] reminderOptions(){
        return parent.equals("taskform")?new String[]{"None","Set time"}:
            new String[]{"None","At start","5 min. before","10 min. before","15 min. before","30 min. before","1 hour before","Other reminder"};
    }
    private int reminderIndex(){
        if(fields.reminder==0)return 0;
        if(parent.equals("taskform"))return 1;
        long diff=PlannerFields.instant(draftDay,draftMinute)-fields.reminder;
        for(int i=0;i<OFFSETS.length;i++)if(diff==OFFSETS[i]*60000L)return i+1;
        return 7;
    }
    private void choiceKey(int key)throws IOException{
        boolean duration=screen.equals("duration"),recurrence=screen.equals("recurrence");
        int count=duration?DURATION_NAMES.length:recurrence?REPEATS.length:reminderOptions().length;
        if(key==UP||key==DOWN){selected=(selected+(key==UP?count-1:1))%count;return;}
        if(key==SELECT||key==LSK){
            if(recurrence)fields.recurrence=selected;
            else if(duration){
                if(selected==6){selected=formSelection;timeField("length",fields.duration,parent);return;}
                fields.duration=DURATIONS.get(selected);
            }
            else if(selected==count-1){startReminder(parent);return;}
            else if(selected==0)fields.reminder=0;
            else{
                long when=PlannerFields.instant(draftDay,draftMinute)-OFFSETS[selected-1]*60000L;
                future(when);fields.reminder=when;
            }
        }else if(key!=BACK&&key!=RSK)return;
        screen=parent;selected=formSelection;
    }
    private void field(String kind,String day,String back){
        fields.date(day);beginNumber(kind,back);
    }
    private void timeField(String kind,int minute,String back){
        fields.time(minute);beginNumber(kind,back);
    }
    private void beginNumber(String kind,String back){
        edit=kind;parent=back;screen="numeric";
    }
    private String fieldTitle(){
        if(edit.equals("length"))return t("Duration");
        if(edit.startsWith("reminder"))return t("Reminder");
        return t(edit.equals("start")?"Start time":edit.equals("changeDate")?"Change date":"Date");
    }
    private void startReminder(String back){
        String day=draftDay.isEmpty()?OrganizerData.day(Calendar.getInstance()):draftDay;
        if(fields.reminder>0){
            Calendar c=Calendar.getInstance();c.setTimeInMillis(fields.reminder);day=OrganizerData.day(c);
        }
        field("reminderDay",day,back);
    }
    private static void future(long when){
        if(when<=System.currentTimeMillis())throw new IllegalArgumentException("Choose a future reminder.");
    }
    private void numericKey(int key,int unicode)throws IOException{
        if(key==BACK||key==RSK){
            if(edit.equals("reminderTime")){field("reminderDay",fields.reminderDay,parent);return;}
        }else if(key==SELECT||key==LSK){
            switch(edit){
                case "changeDate":date=fields.day();break;
                case "day":if(parent.equals("eventform"))PlannerFields.instant(fields.day(),draftMinute);draftDay=fields.day();break;
                case "start":PlannerFields.instant(draftDay,fields.minute());draftMinute=fields.minute();break;
                case "length":
                    int length=fields.digits.equals("2400")?1440:fields.minute();
                    if(length==0)throw new IllegalArgumentException("Enter a duration above zero");
                    fields.duration=length;break;
                case "reminderDay":
                    fields.reminderDay=fields.day();
                    Calendar c=Calendar.getInstance();
                    if(fields.reminder>0)c.setTimeInMillis(fields.reminder);
                    int minute=fields.reminder==0&&parent.equals("eventform")?Math.max(0,draftMinute-15):
                            c.get(Calendar.HOUR_OF_DAY)*60+c.get(Calendar.MINUTE);
                    timeField("reminderTime",minute,parent);return;
                case "reminderTime":
                    long when=PlannerFields.instant(fields.reminderDay,fields.minute());
                    future(when);fields.reminder=when;
                    if(!parent.equals("eventform")){draftDay=fields.reminderDay;draftDone=false;}
                    if(parent.equals("askReminder")){saveForm("taskform");return;}
                    break;
            }
        }else{fields.key(key,unicode);return;}
        screen=parent;
        if(edit.startsWith("reminder"))selected=formSelection;
    }
    private void saveForm(String form)throws IOException{
        String value=draftText.trim();if(value.isEmpty())throw new IllegalArgumentException(t("Enter text"));
        boolean task=form.equals("taskform");
        if(!task||!draftDay.isEmpty())OrganizerData.parseDay(draftDay,TimeZone.getDefault());
        if(!task)PlannerFields.instant(draftDay,draftMinute);
        if(task&&draftDone)fields.reminder=0;
        if(fields.reminder>0)future(fields.reminder);
        int[] saved={0};
        change(s->{
            if(task){
                OrganizerData.Task a=null;
                for(OrganizerData.Task item:s.tasks)if(item.id==target)a=item;
                if(a==null){
                    if(target!=0)throw new IOException("Task no longer available");
                    a=new OrganizerData.Task();a.id=s.allocateId();s.tasks.add(0,a);
                }
                a.text=value;a.day=draftDay;a.done=draftDone;a.phone=fields.phone;a.reminder=fields.reminder;saved[0]=a.id;
            }else{
                OrganizerData.Appointment a=null;
                for(OrganizerData.Appointment item:s.appointments)if(item.id==target)a=item;
                if(a==null){
                    if(target!=0)throw new IOException("Appointment no longer available");
                    a=new OrganizerData.Appointment();a.id=s.allocateId();s.appointments.add(a);
                }
                a.text=value;a.day=draftDay;a.minute=draftMinute;a.duration=fields.duration;
                a.recurrence=fields.recurrence;a.location=fields.location;a.description=fields.description;a.reminder=fields.reminder;saved[0]=a.id;
            }
            s.rings.removeIf(r->r.id==saved[0]);
        });
        if(!task)date=draftDay;
        screen=feature.equals("calendar")?"agenda":"list";selected=0;
        updateSchedule(saved[0],fields.reminder>0);
    }
    private void updateSchedule(int id,boolean schedule){
        if(alarms==null)return;
        try{
            alarms.cancel(id);alarms.clearRinging(id);
            if(schedule){
                alarms.reschedule(false);alarms.requestNotificationPermission(ui.activity);
                if(!alarms.notificationsAvailable()||!alarms.exactAvailable())message(title(),alarms.status(),screen);
            }
        }catch(IOException|RuntimeException e){message(title(),"Saved. Check reminder access in Settings.",screen);}
    }
    private void saveEdit()throws IOException{
        editor.commit();String value=editor.text.trim();
        switch(edit){
            case "note":
                if(value.isEmpty())throw new IllegalArgumentException(t("Enter text"));
                change(s->{
                    OrganizerData.Note n=null;
                    for(OrganizerData.Note item:s.notes)if(item.id==target)n=item;
                    if(n==null){
                        if(target!=0)throw new IOException("Note no longer available");
                        n=new OrganizerData.Note();n.id=s.allocateId();s.notes.add(0,n);
                    }
                    n.text=editor.text;n.modified=System.currentTimeMillis();
                });screen="list";selected=target==0?0:fields.originRow;return;
            case "location":fields.location=value;break;
            case "description":fields.description=editor.text;break;
            case "phone":
                if(!value.matches("\\+?[0-9]{1,31}"))throw new IllegalArgumentException("Enter a phone number");
                fields.phone=value;
                if(parent.equals("taskType")){beginEdit("taskText",t("Call")+" "+value,"taskType");return;}
                break;
            case "alarmLabel":alarmPanel.label(value);break;
            case "taskText":case "eventText":
                if(value.isEmpty())throw new IllegalArgumentException(t("Enter text"));
                draftText=editor.text;
                if(parent.equals("taskType")){screen="askReminder";return;}
                break;
            case "taskDay":if(!value.isEmpty())OrganizerData.parseDay(value,TimeZone.getDefault());draftDay=value;break;
            case "eventDay":OrganizerData.parseDay(value,TimeZone.getDefault());draftDay=value;break;
            case "eventTime":draftMinute=OrganizerData.parseTime(value);break;
            case "goDate":OrganizerData.parseDay(value,TimeZone.getDefault());date=value;screen="calendar";return;

            default:throw new IllegalArgumentException("Unknown editor field");
        }
        screen=parent;selected=formSelection;
    }
    private void confirmDelete(){deleteParent=screen;deleteRow=selected;
        if(screen.equals("taskform")){edit="deleteTask";}
        else if(feature.equals("calendar")&&target<0){edit="deleteTask";OrganizerData.Task t=task(-target);draftText=t==null?"":t.text;}
        else if(feature.equals("notes")){edit="deleteNote";OrganizerData.Note n=note(target);draftText=n==null?"":preview(n.text);}
        else if(feature.equals("tasks")){edit="deleteTask";OrganizerData.Task t=task(target);draftText=t==null?"":t.text;}
        else {edit="deleteEvent";OrganizerData.Appointment a=appointment(target);draftText=a==null?"":a.text;}screen="confirm";
    }
    private void deleteRecord()throws IOException{
        int id=Math.abs(target);
        change(s->{
            if(edit.equals("deleteNote")){
                s.notes.removeIf(n->n.id==id);
                if(s.pinnedNoteId==id)s.pinnedNoteId=0;
            }else if(edit.equals("deleteTask"))s.tasks.removeIf(n->n.id==id);
            else s.appointments.removeIf(n->n.id==id);
            s.rings.removeIf(r->r.id==id);
        });
        screen=feature.equals("calendar")?"agenda":"list";selected=0;target=0;
        if(!edit.equals("deleteNote"))updateSchedule(id,false);
    }
    private void calendarKey(int key,int unicode){
        if(key==LSK||key==SELECT){screen="agenda";selected=0;return;}
        if(key==RSK||key==MENU){
            if(fields.week)field("changeDate",date,"calendar");else showOptions();
            return;
        }
        if(key==BACK){if(fields.week)fields.week=false;else ui.exit();return;}
        java.time.LocalDate d=java.time.LocalDate.parse(date);
        if(key==LEFT||key==RIGHT)d=d.plusDays(key==LEFT?-1:1);
        else if(key==UP||key==DOWN)d=d.plusWeeks(key==UP?-1:1);
        else switch(unicode){
            case '1':case '3':d=d.plusWeeks(unicode=='1'?-1:1);break;
            case '4':case '6':d=d.plusMonths(unicode=='4'?-1:1);break;
            case '7':case '9':d=d.plusYears(unicode=='7'?-1:1);break;
            case '5':d=java.time.LocalDate.now();break;
        }
        if(d.getYear()>=1900&&d.getYear()<=9999)date=d.toString();
    }
    private long watchNow(){return OrganizerData.watchMillis(state,SystemClock.elapsedRealtime(),System.currentTimeMillis(),currentBoot);}
    private int boot(){return Settings.Global.getInt(ui.activity.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
    private void watchKey(int key)throws IOException{
        if(key==LSK||key==SELECT){
            long elapsed=SystemClock.elapsedRealtime(),wall=System.currentTimeMillis();
            change(s->{
                if(s.watchRunning){
                    s.watchAccumulated=OrganizerData.watchMillis(s,elapsed,wall,currentBoot);
                    s.watchRunning=false;
                }else{
                    s.watchRunning=true;s.watchElapsedStart=elapsed;s.watchWallStart=wall;s.watchBoot=currentBoot;
                }
            });
            lapIndex=state.laps.size();
        }else if(key==RSK){
            if(state.watchRunning)addLap();
            else if(state.watchAccumulated>0||!state.laps.isEmpty())resetWatch();
        }else if(key==BACK){
            if(state.watchRunning)screen="watchExit";else ui.exit();
        }else if(!state.watchRunning){
            if(key==LEFT||key==UP)lapIndex=Math.max(0,lapIndex-1);
            if(key==RIGHT||key==DOWN)lapIndex=Math.min(state.laps.size(),lapIndex+1);
            if(key==CLEAR)resetWatch();
        }
    }
    private void addLap()throws IOException{
        long lap=watchNow();
        change(s->{
            if(s.laps.size()>=1000)throw new IllegalArgumentException("Maximum 1000 laps");
            s.laps.add(lap);
        });
        lapIndex=state.laps.size();
    }
    private void resetWatch()throws IOException{
        change(s->{s.watchRunning=false;s.watchAccumulated=0;s.watchElapsedStart=0;s.watchWallStart=0;s.laps.clear();});
        lapIndex=0;
    }
    private static String timerText(long ms){
        return OrganizerData.elapsed(Math.min(359999000L,ms+999),false).replace(":","");
    }
    private void timerKey(int key,int unicode)throws IOException{
        if(key==BACK){ui.exit();return;}
        if(key==RSK&&(state.timerDeadline>0||state.timerPaused>0)){
            stopTimer();if(standby!=null)standby.run();return;
        }
        if(key==MENU||key==UP||key==DOWN||key==RSK){showOptions();return;}
        if(key==LEFT||key==RIGHT){timerCursor=(timerCursor+(key==LEFT?5:1))%6;return;}
        if(key==CLEAR){timerCursor=(timerCursor+5)%6;unicode='0';}
        if(unicode>='0'&&unicode<='9'){
            if((timerCursor==2||timerCursor==4)&&unicode>'5')return;
            timerDigits=timerDigits.substring(0,timerCursor)+(char)unicode+timerDigits.substring(timerCursor+1);
            if(key!=CLEAR)timerCursor=(timerCursor+1)%6;
            return;
        }
        if(key==LSK||key==SELECT){
            String value=timerDigits.substring(0,2)+":"+timerDigits.substring(2,4)+":"+timerDigits.substring(4);
            // The original accepts zero. Use the smallest positive scheduler interval.
            startTimer(timerDigits.equals("000000")?1:OrganizerData.duration(value));
        }
    }
    private void stopTimer()throws IOException{
        change(OrganizerLogic::resetTimer);timerDigits="000000";timerCursor=0;
        if(alarms!=null){alarms.cancel(OrganizerData.TIMER_ID);alarms.clearRinging(OrganizerData.TIMER_ID);}
    }
    private void startTimer(long duration)throws IOException{
        change(s->OrganizerLogic.startTimer(s,duration,System.currentTimeMillis(),SystemClock.elapsedRealtime(),currentBoot));
        timerPreset=timerDigits;timerCursor=0;
        if(alarms!=null){
            alarms.clearRinging(OrganizerData.TIMER_ID);alarms.reschedule(false);
            if(!alarms.timerNotificationsAvailable()||!alarms.exactAvailable()){
                alarms.requestNotificationPermission(ui.activity);
                message(title(),alarms.timerStatus(),"timer");return;
            }
        }
        if(standby!=null)standby.run();
    }
    private void pocketKey(int key,int unicode){
        if(!pocket.error.isEmpty()){pocket.reset();pocket.selected=6;return;}
        if(screen.equals("memory")){
            if(key==UP||key==DOWN){
                do{selected=(selected+(key==UP?3:1))%4;}
                while(pocket.memory.isEmpty()&&(selected==1||selected==2));
            }
            if(key==LSK||key==SELECT){pocket.memory(selected);screen="calculator";}
            if(key==BACK||key==RSK)screen="calculator";
        }else if(key==LEFT||key==RIGHT)pocket.selected=(pocket.selected+(key==LEFT?6:1))%7;
        else if(key==SELECT||key==LSK)pocket.select(pocket.selected);
        else if(key==CLEAR)pocket.clear();
        else if(key==BACK)ui.exit();
        else if(key==RSK){screen="memory";selected=0;}
        else if(key==UP||key==DOWN||key==MENU){screen="scientific";calcError="";}
        else if(unicode>0){
            int index="/*-+.%=".indexOf(unicode);
            if(index>=0)pocket.select(index);else pocket.digit((char)unicode);
        }
    }
    private void calculatorKey(int key,int unicode,int repeat)throws IOException{
        if(key==LSK||key==MENU){showOptions();return;}if(key==BACK||key==RSK){screen="calculator";return;}
        if(key==SELECT||unicode=='='){try{double result=new CalculatorEngine(editor.text,state.answer).parse();change(s->{s.answer=result;s.calculation=editor.text;});calcError="";}catch(IllegalArgumentException ex){calcError=ex.getMessage();}return;}
        if(key==UP){insertCalculator("+");return;}if(key==DOWN){insertCalculator("-");return;}if(key==LEFT){insertCalculator("*");return;}if(key==RIGHT){insertCalculator("/");return;}
        if(key==CLEAR){editor.key(key,0,repeat);change(s->s.calculation=editor.text);calcError="";}else if(unicode>=32&&"0123456789.+-*/%^()anspieqrtblogcdu ".indexOf(Character.toLowerCase((char)unicode))>=0)insertCalculator(String.valueOf((char)unicode));
    }
    private void insertCalculator(String value)throws IOException{if(editor.text.length()+value.length()>2048)return;editor.text=editor.text.substring(0,editor.cursor)+value+editor.text.substring(editor.cursor);editor.cursor+=value.length();calcError="";change(s->s.calculation=editor.text);}
    private void showOptions(){parent=screen;returnSelection=selected;selected=0;screen="options";optionRows();}
    private void option(List<String> labels,String action,String text){optionActions.add(action);labels.add(t(text));}
    private List<String> optionRows(){List<String> labels=new ArrayList<>();optionActions=new ArrayList<>();
        if(feature.equals("notes")){
            if(note(target)!=null){
                option(labels,"pin",state.pinnedNoteId==target?"Hide in standby":"Show in standby");
                option(labels,"editNote","Edit");option(labels,"send","Send");option(labels,"delete","Delete");
            }else option(labels,"newNote","New note");
        }else if(feature.equals("tasks")||feature.equals("calendar")&&!parent.equals("calendar")){
            if(taskRecord()){
                OrganizerData.Task item=task(Math.abs(target));
                if(item!=null){
                    option(labels,"done",item.done?"Mark as not done":"Mark as done");
                    option(labels,"edit","Edit");option(labels,"send","Send");option(labels,"copy","Copy");
                    option(labels,"delete","Delete");option(labels,"reminders","Reminders");
                    if(!item.phone.isEmpty())option(labels,"dial","Call");
                }
            }else if(appointment(target)!=null){
                option(labels,"reschedule","Reschedule");option(labels,"edit","Edit");option(labels,"send","Send");
                option(labels,"copy","Copy");option(labels,"delete","Delete");
            }
        }
        else if(feature.equals("timer")){if(state.timerDeadline>0)option(labels,"pauseTimer","Pause");
            if(state.timerPaused>0)option(labels,"resumeTimer","Resume");
            option(labels,"resetTimer","Reset");option(labels,"status","Info");}
        else if(feature.equals("calendar")){
            option(labels,"week","View week");option(labels,"addEvent","New appointm.");option(labels,"goDate","Change date");
            option(labels,"startDay",fields.sunday?"Start on Monday":"Start on Sunday");
            option(labels,"today","Today");option(labels,"calendarHelp","Help");option(labels,"addTask","New task");
        }
        else if(feature.equals("calculator")){option(labels,"calculate","Calculate");option(labels,"clearCalc","Clear");option(labels,"ans","ans");for(String x:new String[]{".","(",")","%","^","sqrt(","sin(","cos(","tan(","log(","ln(","pi"})option(labels,"insert:"+x,x);option(labels,"calcHelp","Help");}
        if(feature.equals("timer")){option(labels,"exact","Exact alarms");option(labels,"notifications","Notifications");option(labels,"fullscreen","Full-screen alarms");}
        if(labels.isEmpty())option(labels,"close","Back");return labels;
    }
    private void selectOption()throws IOException{optionRows();String action=optionActions.get(Math.min(selected,optionActions.size()-1));screen=parent;selected=returnSelection;
        switch(action){
            case "pin":
                boolean hide=state.pinnedNoteId==target;
                change(s->s.pinnedNoteId=hide?0:target);
                returnToRecords();
                if(!hide&&standby!=null){selected=0;standby.run();}
                return;
            case "newNote":selected=0;openRecord();return;
            case "editNote":
                OrganizerData.Note note=note(target);
                if(note!=null)beginEdit("note",note.text,screen);
                return;
            case "send":
                OrganizerData.Note savedNote=note(target);
                String text=feature.equals("notes")?(savedNote==null?"":savedNote.text):recordText();
                if(text.isEmpty())throw new IOException("Record no longer available");
                if(text.length()>4000)throw new IOException("Too long for a text message");
                Bundle args=new Bundle();args.putString(dev.k770.nativeui.messages.MessagesContract.BODY,text);
                returnToRecords();ui.open("Msg_WriteNew",args);return;
            case "done":
                int id=Math.abs(target);
                change(s->{
                    for(OrganizerData.Task item:s.tasks)if(item.id==id){
                        item.done=!item.done;
                        if(item.done)item.reminder=0;
                    }
                    s.rings.removeIf(r->r.id==id);
                });
                returnToRecords();updateSchedule(id,false);return;
            case "dial":
                OrganizerData.Task item=task(Math.abs(target));
                if(item!=null&&!item.phone.isEmpty()){
                    try{ui.activity.startActivity(new Intent(Intent.ACTION_DIAL,android.net.Uri.fromParts("tel",item.phone,null)));}
                    catch(ActivityNotFoundException|SecurityException ex){throw new IOException("No dialer available");}
                }
                return;
            case "edit":case "copy":editRecord(action.equals("copy"));return;
            case "reminders":editRecord(false);selected=formRows().size()-2;activateForm();return;
            case "reschedule":editRecord(false);selected=4;activateEvent();return;
            case "week":fields.week=true;return;
            case "startDay":fields.sunday=!fields.sunday;return;
            case "calendarHelp":
                message(title(),"1 / 3  Previous / next week\n4 / 6  Previous / next month\n7 / 9  Previous / next year\n5  Today","calendar");return;
            case "delete":confirmDelete();return;
            case "pauseTimer":
                change(s->OrganizerLogic.pauseTimer(s,System.currentTimeMillis(),SystemClock.elapsedRealtime(),currentBoot));
                if(alarms!=null)alarms.cancel(OrganizerData.TIMER_ID);
                timerDigits=timerText(state.timerPaused);timerCursor=0;return;
            case "resumeTimer":startTimer(state.timerPaused);return;
            case "resetTimer":stopTimer();return;
            case "today":date=OrganizerData.day(Calendar.getInstance());screen="calendar";return;
            case "goDate":field("changeDate",date,"calendar");return;
            case "addEvent":screen="agenda";selected=0;openRecord();return;
            case "addTask":fields.origin="calendar";fields.originRow=0;newRecord(true);return;
            case "calculate":calculatorKey(SELECT,0,0);return;
            case "clearCalc":editor.set("");calcError="";change(s->s.calculation="");return;
            case "ans":insertCalculator("ans");return;
            case "calcHelp":message(title(),"Digits enter numbers. D-pad: up +, down -, left x, right /. Centre =. More has decimal, brackets and functions. Clear deletes one character. Angles are degrees.","scientific");return;
            case "exact":alarms.openExactConsent(ui.activity);message(title(),alarms.timerStatus(),screen);return;
            case "notifications":alarms.requestNotificationPermission(ui.activity);alarms.openNotificationSettings(ui.activity);return;
            case "fullscreen":alarms.openFullScreenConsent(ui.activity);message(title(),alarms.timerStatus(),screen);return;
            case "status":message(title(),alarms.timerStatus(),screen);return;
            default:if(action.startsWith("insert:"))insertCalculator(action.substring(7));
        }
    }
    @Override public void resume(){foreground=true;refresh();try{alarms.reschedule(false);}catch(IOException|RuntimeException ex){loadFailure="Could not restore alarm schedules. Existing data has been preserved.";}main.removeCallbacks(ticker);main.post(ticker);ui.invalidate();}
    @Override public void activityResult(int request,int result,Intent data){
        if(feature.equals("alarms"))alarmPanel.result(request,result,data,this::persistSession);
    }
    @Override public void pause(){alarmPanel.pause();foreground=false;main.removeCallbacks(ticker);persistSession();}
    @Override public void destroy(){pause();alarmPanel.destroy();}
    @Override public void permissionResult(int request,String[] permissions,int[] grants){if(feature.equals("alarms"))alarmPanel.permission(request);if(request==OrganizerAlarms.NOTIFICATION_PERMISSION){if(screen.equals("message"))notice=feature.equals("timer")?alarms.timerStatus():alarms.status();try{alarms.restoreNotifications();}catch(IOException ex){error(ex);}ui.invalidate();}}

    @Override public Bundle save(){Bundle b=new Bundle();b.putString("feature",feature);b.putString("entry",entry);b.putString("screen",screen);b.putString("edit",edit);b.putString("parent",parent);b.putString("notice",notice);b.putString("noticeReturn",noticeReturn);b.putString("noticeTitle",noticeTitle);b.putString("date",date);b.putString("draftText",draftText);b.putString("draftDay",draftDay);b.putString("calcError",calcError);b.putInt("selected",selected);b.putInt("returnSelection",returnSelection);b.putInt("target",target);b.putInt("scroll",scroll);b.putInt("formSelection",formSelection);b.putInt("draftMinute",draftMinute);b.putBoolean("draftDone",draftDone);alarmPanel.save(b);fields.save(b);
        b.putString("first",pocket.first);b.putString("operand",pocket.operand);b.putString("result",pocket.result);
        b.putString("memory",pocket.memory);b.putString("error",pocket.error);b.putInt("operator",pocket.operator);
        b.putInt("button",pocket.selected);b.putInt("lapIndex",lapIndex);
        b.putString("timerPreset",timerPreset);b.putString("timerDigits",timerDigits);b.putInt("timerCursor",timerCursor);
        b.putString("deleteParent",deleteParent);b.putInt("deleteRow",deleteRow);b.putBundle("editor",editor.save());return b;}
    @Override public void restore(Bundle b){if(b==null)return;feature=b.getString("feature","notes");entry=b.getString("entry","");screen=b.getString("screen","list");edit=b.getString("edit","");parent=b.getString("parent","list");notice=b.getString("notice","");noticeReturn=b.getString("noticeReturn","list");noticeTitle=b.getString("noticeTitle","");date=b.getString("date",OrganizerData.day(Calendar.getInstance()));draftText=b.getString("draftText","");draftDay=b.getString("draftDay","");calcError=b.getString("calcError","");selected=Math.max(0,b.getInt("selected"));returnSelection=Math.max(0,b.getInt("returnSelection"));target=b.getInt("target");scroll=Math.max(0,b.getInt("scroll"));formSelection=b.getInt("formSelection");draftMinute=b.getInt("draftMinute",540);draftDone=b.getBoolean("draftDone");alarmPanel.restore(b);
        if(feature.equals("alarms")&&!b.containsKey("alarmPage"))screen="list";
        pocket.first=b.getString("first","0");pocket.operand=b.getString("operand","");pocket.result=b.getString("result","");
        pocket.memory=b.getString("memory","");pocket.error=b.getString("error","");pocket.operator=b.getInt("operator",-1);
        pocket.selected=b.getInt("button",3);lapIndex=b.getInt("lapIndex",0);
        timerDigits=b.getString("timerDigits","000000");timerPreset=b.getString("timerPreset","000000");timerCursor=b.getInt("timerCursor",0);
        if(!b.containsKey("button")&&feature.equals("calculator")&&screen.equals("options"))parent="scientific";
        fields.restore(b);deleteParent=b.getString("deleteParent",parent);deleteRow=b.getInt("deleteRow",returnSelection);
        editor.restore(b.getBundle("editor"));editor.numeric=edit.equals("phone");startWriting();refresh();}
    private void persistSession(){Bundle b=save();SharedPreferences.Editor p=session.edit().clear();for(String key:b.keySet()){Object value=b.get(key);if(value instanceof String)p.putString(key,(String)value);else if(value instanceof Integer)p.putInt(key,(Integer)value);else if(value instanceof Boolean)p.putBoolean(key,(Boolean)value);}p.putString("editorText",editor.text).putInt("editorCursor",editor.cursor).putInt("editorMaximum",editor.maximum).apply();}
    private void loadSession(){Bundle b=new Bundle();for(Map.Entry<String,?> entry:session.getAll().entrySet()){Object value=entry.getValue();if(value instanceof String)b.putString(entry.getKey(),(String)value);else if(value instanceof Integer)b.putInt(entry.getKey(),(Integer)value);else if(value instanceof Boolean)b.putBoolean(entry.getKey(),(Boolean)value);}Bundle e=new Bundle();e.putString("text",session.getString("editorText",""));e.putInt("cursor",session.getInt("editorCursor",0));e.putInt("maximum",session.getInt("editorMaximum",4000));b.putBundle("editor",e);restore(b);}
}
