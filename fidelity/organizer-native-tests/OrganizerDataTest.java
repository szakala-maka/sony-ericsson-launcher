package dev.k770.nativeui.organizer;

import dev.k770.launcher.CalculatorEngine;
import dev.k770.nativeui.OriginalLanguage;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Host-only fixture: never calls Android AlarmManager or posts real alarms. */
public final class OrganizerDataTest {
    private static int checks;
    private static void check(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private interface Attempt{void run()throws Exception;}
    private static void rejects(Attempt run,String message)throws Exception{boolean threw=false;try{run.run();}catch(IOException|IllegalArgumentException ex){threw=true;}check(threw,message);}
    private static long time(String day,int h,int m,TimeZone zone){Calendar c=OrganizerData.parseDay(day,zone);c.set(Calendar.HOUR_OF_DAY,h);c.set(Calendar.MINUTE,m);return c.getTimeInMillis();}
    private static byte[] encode(OrganizerData.State s)throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();OrganizerData.write(s,out);return out.toByteArray();}
    private static OrganizerData.State decode(byte[] b)throws Exception{return OrganizerData.read(new ByteArrayInputStream(b));}
    public static void main(String[] args)throws Exception{
        TimeZone utc=TimeZone.getTimeZone("UTC");
        OrganizerData.State s=new OrganizerData.State();
        OrganizerData.Note note=new OrganizerData.Note();note.id=s.allocateId();note.text="Fixture only\nAccents șț and emoji \ud83d\udcc5";note.modified=1234567;s.notes.add(note);
        OrganizerData.Task task=new OrganizerData.Task();task.id=s.allocateId();task.text="Fixture task";task.day="2028-02-29";task.done=true;s.tasks.add(task);
        OrganizerData.Appointment event=new OrganizerData.Appointment();event.id=s.allocateId();event.text="Fixture appointment";event.day="2028-02-29";event.minute=1439;s.appointments.add(event);
        OrganizerData.Alarm alarm=new OrganizerData.Alarm();alarm.id=s.allocateId();alarm.label="Fixture alarm";alarm.hour=7;alarm.minute=30;alarm.weekdays=31;alarm.next=time("2026-12-14",7,30,utc);s.alarms.add(alarm);
        s.watchRunning=true;s.watchAccumulated=3210;s.watchElapsedStart=12345;s.watchWallStart=123456789;s.watchBoot=4;s.laps.add(1000L);s.laps.add(2000L);
        OrganizerLogic.startTimer(s,90000,500000,20000,4);s.calculation="sqrt(81)+ans";s.answer=42;
        OrganizerData.State cold=decode(encode(s));
        check(cold.notes.size()==1&&cold.notes.get(0).text.equals(note.text)&&cold.notes.get(0).modified==note.modified,"Unicode multiline note survives process serialization");
        check(cold.tasks.get(0).done&&cold.tasks.get(0).day.equals("2028-02-29"),"completed task and leap-day due date survive cold read");
        check(cold.appointments.get(0).minute==1439&&cold.appointments.get(0).day.equals(event.day),"agenda date and time survive cold read");
        check(cold.alarms.get(0).next==alarm.next&&cold.alarms.get(0).weekdays==31,"alarm recurrence and due token survive cold read");
        check(cold.watchRunning&&cold.laps.size()==2&&cold.timerDeadline==590000&&cold.timerElapsedDeadline==110000&&cold.timerBoot==4,"stopwatch, laps and monotonic timer survive cold read");
        check(cold.calculation.equals("sqrt(81)+ans")&&cold.answer==42,"calculator expression and answer survive cold read");
        cold.notes.get(0).text="Edited fixture";cold.tasks.get(0).done=false;cold.appointments.get(0).day="2029-01-01";
        cold=decode(encode(cold));check(cold.notes.get(0).text.equals("Edited fixture")&&!cold.tasks.get(0).done&&cold.appointments.get(0).day.equals("2029-01-01"),"edits persist independently");
        cold.notes.clear();cold.tasks.clear();cold.appointments.clear();cold.alarms.clear();cold=decode(encode(cold));check(cold.notes.isEmpty()&&cold.tasks.isEmpty()&&cold.appointments.isEmpty()&&cold.alarms.isEmpty(),"confirmed deletions do not resurrect on cold read");
        byte[] full=encode(s);for(int length=0;length<full.length;length++){final byte[] cut=Arrays.copyOf(full,length);rejects(()->decode(cut),"truncated store rejected at "+length);}
        byte[] extra=Arrays.copyOf(full,full.length+1);rejects(()->decode(extra),"trailing corruption rejected");
        byte[] header=full.clone();header[0]=0;rejects(()->decode(header),"bad schema signature rejected");
        byte[] count=full.clone();Arrays.fill(count,12,16,(byte)255);rejects(()->decode(count),"negative record count rejected");
        OrganizerData.State duplicate=new OrganizerData.State();duplicate.nextId=2;OrganizerData.Note n1=new OrganizerData.Note(),n2=new OrganizerData.Note();n1.id=1;n2.id=1;duplicate.notes.add(n1);duplicate.notes.add(n2);rejects(()->decode(encode(duplicate)),"duplicate record IDs rejected before store commits");
        for(String invalid:new String[]{"2026-02-29","2026-13-01","2026-00-01","2026-04-31","1899-12-31","2026-1-01","2026-12-11junk"})rejects(()->OrganizerData.parseDay(invalid,utc),"invalid date "+invalid);
        check(OrganizerData.day(OrganizerData.parseDay("2028-02-29",utc)).equals("2028-02-29"),"valid leap day");
        check(OrganizerData.parseTime("07:05")==425&&OrganizerData.parseTime("2309")==1389&&OrganizerData.parseTime("0:00")==0,"clock field formats");
        for(String invalid:new String[]{"24:00","12:60","123","12:3","-1:00","12:00x"})rejects(()->OrganizerData.parseTime(invalid),"invalid time "+invalid);
        check(OrganizerData.duration("00:00:01")==1000&&OrganizerData.duration("99:59:59")==359999000,"bounded timer duration");
        for(String invalid:new String[]{"00:00:00","00:60:00","00:00:60","100:00:00","1:2:3"})rejects(()->OrganizerData.duration(invalid),"invalid duration "+invalid);
        // All weekday subsets and start weekdays; result is the earliest strictly future selected local day.
        for(int mask=0;mask<128;mask++)for(int day=0;day<7;day++)for(int after=0;after<2;after++){
            OrganizerData.Alarm a=new OrganizerData.Alarm();a.hour=7;a.minute=30;a.weekdays=mask;
            Calendar base=OrganizerData.parseDay("2026-12-07",utc);base.add(Calendar.DAY_OF_MONTH,day);base.set(Calendar.HOUR_OF_DAY,after==0?7:8);base.set(Calendar.MINUTE,after==0?0:0);
            long now=base.getTimeInMillis(),next=OrganizerData.nextAlarm(a,now,utc);check(next>now,"strictly future alarm");
            Calendar expected=(Calendar)base.clone();expected.set(Calendar.HOUR_OF_DAY,7);expected.set(Calendar.MINUTE,30);
            while(expected.getTimeInMillis()<=now||(mask!=0&&(mask&(1<<((expected.get(Calendar.DAY_OF_WEEK)+5)%7)))==0))expected.add(Calendar.DAY_OF_MONTH,1);
            check(next==expected.getTimeInMillis(),"earliest allowed day mask "+mask+" day "+day);
        }
        OrganizerData.Alarm a=new OrganizerData.Alarm();a.hour=7;a.minute=30;
        long due=time("2026-12-11",7,30,utc);check(OrganizerData.nextAlarm(a,due,utc)==time("2026-12-12",7,30,utc),"same-minute save never schedules in the past");
        a.enabled=false;check(OrganizerData.nextAlarm(a,due,utc)==0,"disabled alarm has no due time");a.enabled=true;
        a.snooze=due+540000;check(OrganizerData.nextAlarm(a,due,utc)==a.snooze,"snooze overrides recurrence");a.snooze=0;
        a.hour=24;rejects(()->OrganizerData.nextAlarm(a,due,utc),"invalid hour rejected");a.hour=7;a.weekdays=128;rejects(()->OrganizerData.nextAlarm(a,due,utc),"unknown weekday bits rejected");
        TimeZone bucharest=TimeZone.getTimeZone("Europe/Bucharest");a.hour=3;a.minute=30;a.weekdays=64;
        long gap=OrganizerData.nextAlarm(a,time("2026-03-29",0,0,bucharest),bucharest);Calendar gapDate=Calendar.getInstance(bucharest);gapDate.setTimeInMillis(gap);
        check(gapDate.get(Calendar.HOUR_OF_DAY)==4&&gapDate.get(Calendar.MINUTE)==30,"spring DST nonexistent 03:30 normalizes to 04:30");
        long fold=OrganizerData.nextAlarm(a,time("2026-10-25",0,0,bucharest),bucharest);check(OrganizerData.nextAlarm(a,fold,bucharest)>fold+6*86400000L,"fall DST recurrence fires only once on fold day");
        a.hour=7;a.minute=30;a.weekdays=127;long z1=OrganizerData.nextAlarm(a,due,utc),z2=OrganizerData.nextAlarm(a,due,bucharest);check(z1!=z2,"timezone change recomputes local wall time");
        OrganizerData.State delivery=new OrganizerData.State();OrganizerData.Alarm once=new OrganizerData.Alarm();once.id=delivery.allocateId();once.label="Fixture delivery";once.minute=30;once.next=due;delivery.alarms.add(once);
        check(OrganizerLogic.fire(delivery,once.id,due-1,due,utc)==null&&delivery.rings.isEmpty(),"stale alarm token cannot ring");
        check(OrganizerLogic.fire(delivery,once.id,due,due-5000,utc)==null,"early alarm rejected");
        check(OrganizerLogic.fire(delivery,once.id,due,due-1,utc)==null,"even a one millisecond early repeated occurrence cannot advance to itself");
        check(OrganizerLogic.fire(delivery,once.id,due,due,utc)!=null&&!once.enabled&&once.next==0,"one-shot delivery disables its schedule");
        check(OrganizerLogic.fire(delivery,once.id,due,due,utc)==null&&delivery.rings.size()==1,"duplicate delivery cannot ring twice");
        check(!OrganizerLogic.finish(delivery,once.id,due-1,true,due,300,4)&&delivery.rings.size()==1,"stale snooze cannot affect current alarm");
        check(OrganizerLogic.finish(delivery,once.id,due,true,due,300,4)&&once.enabled&&once.next==due+540000,"nine-minute snooze re-enables one-shot");
        check(OrganizerLogic.fire(delivery,once.id,due+540000,due+540000,utc)!=null,"snoozed alarm rings with its new token");
        check(OrganizerLogic.finish(delivery,once.id,due+540000,false,due+540001,500,4)&&delivery.rings.isEmpty()&&!once.enabled,"dismiss clears only current ringing occurrence");
        once.enabled=true;once.weekdays=31;once.next=due;check(OrganizerLogic.fire(delivery,once.id,due,due,utc)!=null&&once.enabled&&once.next==time("2026-12-14",7,30,utc),"Friday weekday repeat advances to Monday");
        delivery.alarms.clear();check(OrganizerLogic.fire(delivery,once.id,once.next,once.next,utc)==null,"deleted alarm cannot be delivered");
        OrganizerLogic.startTimer(delivery,60000,100000,5000,1);
        check(OrganizerLogic.timerRemaining(delivery,110000,15000,1)==50000,"timer counts elapsed time");
        check(OrganizerLogic.timerRemaining(delivery,900000,15000,1)==50000,"wall-clock jump does not change same-boot timer");
        check(OrganizerLogic.timerRemaining(delivery,110000,10,2)==50000,"timer uses saved wall deadline after reboot");
        OrganizerLogic.pauseTimer(delivery,110000,15000,1);check(delivery.timerDeadline==0&&delivery.timerPaused==50000,"pause persists remaining duration");
        check(OrganizerLogic.fire(delivery,-1,160000,160000,utc)==null,"cancelled timer rejects queued system broadcast");
        OrganizerLogic.startTimer(delivery,delivery.timerPaused,200000,30000,1);long timerAt=delivery.timerDeadline;
        check(OrganizerLogic.fire(delivery,-1,timerAt,timerAt,utc)!=null&&delivery.timerDeadline==0,"timer completion rings once");
        check(OrganizerLogic.finish(delivery,-1,timerAt,true,timerAt,80000,1)&&delivery.timerDeadline==timerAt+540000,"timer notification snooze persists fresh countdown");
        OrganizerData.State watch=new OrganizerData.State();watch.watchRunning=true;watch.watchBoot=7;watch.watchAccumulated=500;watch.watchElapsedStart=10000;watch.watchWallStart=100000;
        check(OrganizerData.watchMillis(watch,12000,500000,7)==2500,"stopwatch ignores wall-clock change in same boot");
        check(OrganizerData.watchMillis(watch,100,103000,8)==3500,"stopwatch reboot fallback is explicit wall-time continuation");
        watch.watchRunning=false;check(OrganizerData.watchMillis(watch,99999,999999,7)==500,"stopped watch freezes");
        for(String expression:new String[]{"1+2*3","(1+2)*3","-2^2","2^3^2","sqrt(81)+ans","sin(30)","1e3/4"}){
            double result=new CalculatorEngine(expression,42).parse();check(Double.isFinite(result),"real calculator expression "+expression);
        }
        check(new CalculatorEngine("sqrt(81)+ans",42).parse()==51&&new CalculatorEngine("1+2*3",0).parse()==7,"shared calculator answer and precedence");
        for(String invalid:new String[]{"1/0","sqrt(-1)","tan(90)","1;System.exit(0)","((1)","2+"})rejects(()->new CalculatorEngine(invalid,0).parse(),"calculator rejects "+invalid);
        if(args.length>0){OriginalLanguage lng=OriginalLanguage.read(Files.newInputStream(Paths.get(args[0])));Map<String,Integer> slots=new HashMap<>();for(int i=0;i<lng.resourceCount();i++){String v=lng.slot(i).text;if(!slots.containsKey(v))slots.put(v,i);}
            for(String text:new String[]{"Notes","Tasks","Calendar","Timer","Stopwatch","Alarms","Calculator","Code memo","Save","Delete","Edit","Snooze","Turn off","New note","New task","New appointment","Time","Date","Start","Stop"}){
                Integer slot=slots.get(text);System.out.println("LABEL "+text+": "+(slot==null?"adaptation (exact English absent)":"original LNG slot "+slot));}
            check(slots.containsKey("Notes")&&slots.containsKey("Calendar")&&slots.containsKey("Calculator"),"primary organizer labels exist in original LNG");
        }
        System.out.println("PASS "+checks+" organizer host data, recurrence, delivery, timer, stopwatch and calculator checks; no device alarms scheduled");
    }
}
