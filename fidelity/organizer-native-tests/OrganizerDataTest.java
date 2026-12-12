package dev.k770.nativeui.organizer;

import dev.k770.launcher.CalculatorEngine;
import dev.k770.nativeui.OriginalLanguage;
import java.io.*;
import java.nio.ByteBuffer;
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
    // Independent v1 layout, including an active timer and a ringing alarm.
    private static void ascii(DataOutputStream d,String text)throws IOException{d.writeInt(text.length());d.writeBytes(text);}
    private static byte[] legacy()throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream d=new DataOutputStream(bytes);
        d.writeInt(0x534f4e59);d.writeInt(1);d.writeInt(5);
        d.writeInt(1);d.writeInt(1);ascii(d,"note");d.writeLong(123);
        d.writeInt(1);d.writeInt(2);ascii(d,"task");ascii(d,"");d.writeBoolean(false);
        d.writeInt(1);d.writeInt(3);ascii(d,"event");ascii(d,"2028-02-29");d.writeInt(420);
        d.writeInt(1);d.writeInt(4);ascii(d,"alarm");d.writeInt(7);d.writeInt(15);d.writeInt(31);
        d.writeBoolean(true);d.writeLong(456);d.writeLong(0);
        d.writeBoolean(false);d.writeLong(567);d.writeLong(0);d.writeLong(0);d.writeInt(1);
        d.writeInt(1);d.writeLong(321);
        d.writeLong(890);d.writeLong(0);d.writeLong(670);d.writeInt(1);
        d.writeInt(1);d.writeInt(4);d.writeLong(234);ascii(d,"alarm");
        ascii(d,"1+1");d.writeDouble(2);
        return bytes.toByteArray();
    }
    // Frozen output of the v0.18.0 OrganizerData.write (v2), independent of today's encoder.
    private static byte[] versionTwo(){
        return Base64.getDecoder().decode(
            "U09OWQAAAAIAAAAXAAAAAQAAAAIAAAAGcGlubmVkAAAAAAAAAFAAAAACAAAAAQAAAAcAAAAEY2FsbAAAAAoyMDI3"+
            "LTAxLTAzAAAAAAcrNDAgMTIzAAABoxhcUAEAAAABAAAACAAAAAdtZWV0aW5nAAAACjIwMjctMDEtMDUAAAH5AAAA"+
            "LQAAAANsYWIAAAAFbm90ZXMAAAGjGFxQAgIAAAACAAAAFgAAAAVmaXJzdAAAABcAAAAzAAAAFQEAAAGjGFxQAwAA"+
            "AaMYXFADAAAAAwAAAAZzZWNvbmQAAAAGAAAADAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"+
            "AAAAAAAAAAD/////AAAAAAAAAaMYXFAEAAAAAAAAAAAAAAAAAAAu4AAAAAMAAAABAAAAAwAAAaMYXE//AAAABnNl"+
            "Y29uZAAAAAAAAAAAAAAAAA==");
    }
    private static void checkVersionTwo(OrganizerData.State s){
        check(s.nextId==23&&s.alarms.size()==2&&s.alarmAt(0)==s.alarm(22)&&s.alarmAt(1)==s.alarm(3),
            "legacy list order assigns slots independently of ID order");
        OrganizerData.Alarm a=s.alarmAt(0),b=s.alarmAt(1);
        check(a.label.equals("first")&&a.enabled&&a.weekdays==21&&a.hour==23&&a.minute==51
            &&a.next==1800000000003L&&a.snooze==a.next,"v2 alarm with snooze preserved");
        check(!b.enabled&&b.label.equals("second")&&b.hour==6&&b.minute==12&&b.weekdays==0&&b.next==0&&b.snooze==0,
            "v2 disabled alarm preserved");
        for(OrganizerData.Alarm alarm:s.alarms)check(alarm.picture.isEmpty()&&alarm.signal.isEmpty()&&alarm.soundInSilent,
            "v2 alarm defaults");
        check(s.rings.size()==1&&s.rings.get(0).id==3&&s.rings.get(0).at==1799999999999L
            &&s.timerDeadline==1800000000004L&&s.timerElapsedDeadline==12000&&s.timerBoot==3,"v2 ring and timer retained");
        check(s.pinnedNoteId==2&&s.notes.get(0).text.equals("pinned")&&s.tasks.get(0).phone.equals("+40 123"),
            "v2 pin and task phone");
        OrganizerData.Appointment event=s.appointments.get(0);
        check(event.recurrence==OrganizerData.Appointment.WEEKLY&&event.occurs("2027-01-12")&&!event.occurs("2027-01-13")
            &&event.minute==505&&event.duration==45&&event.description.equals("notes")&&event.location.equals("lab"),
            "v2 weekly appointment and details");
        Map<Integer,Long> scheduled=new HashMap<>();
        OrganizerLogic.scheduleReminders(s,scheduled::put);
        check(scheduled.size()==2&&scheduled.get(7)==1800000000001L&&scheduled.get(8)==1800000000002L,"v2 reminder IDs and tokens");
    }
    private static OrganizerData.Alarm addAlarm(OrganizerData.State s,int slot){
        OrganizerData.Alarm a=new OrganizerData.Alarm();a.id=s.allocateId();a.slot=slot;s.alarms.add(a);return a;
    }
    private static void alarmStorage()throws Exception{
        OrganizerData.State old=decode(versionTwo());
        checkVersionTwo(old);
        byte[] migrated=encode(old);
        check(ByteBuffer.wrap(migrated).getInt(4)==3,"v2 upgrades to v3");
        checkVersionTwo(decode(migrated));
        for(byte[] data:new byte[][]{versionTwo(),migrated}){
            check(data[157]==2,"fixture weekly recurrence byte");
            data[157]=5;rejects(()->decode(data),"invalid recurrence on disk");
        }
        OrganizerData.State s=new OrganizerData.State();
        OrganizerData.Alarm a=addAlarm(s,49),b=addAlarm(s,0);
        a.picture="Contour.jpg";a.signal="Sony Ericsson.mid";a.soundInSilent=false;a.enabled=false;
        OrganizerData.Alarm copy=a.copy();
        check(copy!=a&&copy.id==a.id&&copy.slot==49&&!copy.enabled&&copy.picture.equals(a.picture)
            &&copy.signal.equals(a.signal)&&!copy.soundInSilent,"alarm edit copy retains v3 fields");
        byte[] saved=encode(s);
        OrganizerData.State cold=decode(saved);
        check(cold.alarms.size()==2&&cold.alarmAt(1)==null&&cold.alarmAt(-1)==null&&cold.alarmAt(50)==null,
            "unused slots are absent");
        OrganizerData.Alarm last=cold.alarmAt(49);
        check(last.id==a.id&&!last.enabled&&!last.soundInSilent&&last.picture.equals(a.picture)&&last.signal.equals(a.signal)
            &&cold.alarmAt(0).id==b.id&&cold.alarmAt(0).soundInSilent,"sparse slots and independent settings restored");
        check(Arrays.equals(saved,encode(cold)),"v3 round trip is byte stable");
        // Empty labels, two alarms, no other records. Check offsets before corrupting individual fields.
        check(saved[69]==49&&saved[74]=='C'&&saved[89]=='S'&&saved[106]==0&&saved[144]==0,"v3 field offsets");
        for(int[] field:new int[][]{{31,51},{52,2},{69,50},{69,255},{70,255},{74,'/'},{89,92},{89,255},{106,2},{144,49}}){
            byte[] corrupt=saved.clone();corrupt[field[0]]=(byte)field[1];
            rejects(()->decode(corrupt),"bad v3 alarm byte "+Arrays.toString(field));
        }
        for(int slot:new int[]{-2,50,0,Integer.MAX_VALUE}){
            a.slot=slot;rejects(()->encode(s),"invalid or duplicate slot "+slot);
        }
        a.slot=49;
        for(String bad:new String[]{null,"..","../x.jpg","a\\b.jpg","x:y.jpg","a..b.png",".jpg","a\0.gif","a.mid","a\n.jpg","noext"}){
            a.picture=bad;rejects(()->encode(s),"unsafe picture "+bad);
        }
        a.picture="Picture_Sony Ericsson_6023.1.png";
        for(String bad:new String[]{null,"../x.mid","/x.mid","a\\b.m4a","file:x.mp3","x%2fy.mid","x.jpg","a.mid "}) {
            a.signal=bad;rejects(()->encode(s),"unsafe signal "+bad);
        }
        for(String name:new String[]{"Wonderful alarm.m4a","STARTUP_SOUND_SEMC.mp3","reminder.3gp","pttspeaknow.amr"}){
            a.signal=name;OrganizerData.Alarm restored=decode(encode(s)).alarmAt(49);
            check(restored.signal.equals(name)&&restored.picture.equals(a.picture),"stock assets "+name);
        }
        a.picture="";a.signal="";
        check(decode(encode(s)).alarmAt(49).picture.isEmpty()&&decode(encode(s)).alarmAt(49).signal.isEmpty(),
            "clearing picture and restoring default sound persist");
        OrganizerData.State full=new OrganizerData.State();
        OrganizerData.Alarm first=addAlarm(full,-1);
        addAlarm(full,0);addAlarm(full,2);
        for(int i=3;i<50;i++)addAlarm(full,-1);
        check(full.alarmAt(-1)==null,"pending alarm is not a slot");
        OrganizerData.State allocated=decode(encode(full));
        check(first.slot==1&&allocated.alarmAt(1).id==first.id,"explicit slots reserved before allocating pending alarms");
        for(int slot=0;slot<50;slot++)check(allocated.alarmAt(slot).id==full.alarmAt(slot).id,"stable slot "+slot);
        addAlarm(full,-1);rejects(()->encode(full),"more than 50 alarms");
    }
    private static void reminders(TimeZone utc)throws Exception{
        OrganizerData.State s=decode(legacy());
        OrganizerData.Task task=s.tasks.get(0);
        OrganizerData.Appointment event=s.appointments.get(0);
        check(s.pinnedNoteId==0&&task.phone.isEmpty()&&task.reminder==0,"v1 note and task defaults");
        check(event.duration==30&&event.reminder==0&&event.location.isEmpty()&&event.description.isEmpty(),"v1 event defaults");
        long due=1800000000123L;
        s.pinnedNoteId=1;task.phone="+40 123";task.reminder=due;
        event.duration=1440;event.location="private";event.description="private\ntext";event.reminder=due;
        byte[] upgraded=encode(s);
        check(ByteBuffer.wrap(upgraded).getInt(4)==3,"v1 upgrades to v3");
        s=decode(upgraded);
        check(s.alarmAt(0)==s.alarm(4)&&s.alarmAt(1)==null&&s.alarm(4).picture.isEmpty()
            &&s.alarm(4).signal.isEmpty()&&s.alarm(4).soundInSilent,"v1 slot and asset defaults");
        check(s.nextId==5&&s.alarm(4).next==456&&s.rings.get(0).at==234&&s.watchAccumulated==567&&s.laps.get(0)==321
            &&s.timerDeadline==890&&s.timerElapsedDeadline==670&&s.answer==2,"legacy alarm, timer, laps and calculator preserved");
        check(s.pinnedNoteId==1&&s.notes.get(0).text.equals("note")&&s.tasks.get(0).phone.equals(task.phone),"pin and phone restored");
        check(s.appointments.get(0).duration==1440&&s.appointments.get(0).location.equals(event.location)
            &&s.appointments.get(0).description.equals(event.description),"appointment details restored");
        // These offsets precede the alarm list and are shared by v2 and v3.
        check(ByteBuffer.wrap(upgraded).getInt(36)==1&&ByteBuffer.wrap(upgraded).getLong(72)==due,"fixture pin and task reminder offsets");
        check(ByteBuffer.wrap(upgraded).getInt(115)==1440&&ByteBuffer.wrap(upgraded).getLong(146)==due,"fixture event duration and reminder offsets");
        for(int[] field:new int[][]{{4,4},{36,-1},{36,2},{36,99},{72,-1},{115,0},{115,1441},{146,-1}}){
            byte[] corrupt=upgraded.clone();ByteBuffer.wrap(corrupt).putInt(field[0],field[1]);
            rejects(()->decode(corrupt),"malformed organizer field "+Arrays.toString(field));
        }
        OrganizerData.State series=decode(upgraded);
        OrganizerData.Appointment repeated=series.appointments.get(0);
        repeated.day="2024-02-29";repeated.recurrence=4;
        check(decode(encode(series)).appointments.get(0).occurs("2028-02-29"),"yearly leap day");
        check(!repeated.occurs("2025-02-28")&&!repeated.occurs("2020-02-29"),"no clamping or earlier occurrence");
        repeated.day="2026-01-31";repeated.recurrence=3;
        check(!repeated.occurs("2026-02-28")&&repeated.occurs("2026-03-31"),"month end");
        repeated.day="2026-12-31";repeated.recurrence=2;
        check(repeated.occurs("2027-01-07")&&!repeated.occurs("2027-01-08"),"weekly year boundary");
        repeated.recurrence=1;
        check(repeated.occurs("2027-01-01")&&!repeated.occurs("2026-12-30"),"daily");
        repeated.recurrence=5;rejects(()->encode(series),"invalid recurrence");
        OrganizerData.State invalid=decode(upgraded);
        invalid.pinnedNoteId=3;rejects(()->encode(invalid),"cannot pin appointment");
        invalid.pinnedNoteId=0;invalid.tasks.get(0).reminder=-1;rejects(()->encode(invalid),"negative task reminder");
        invalid.tasks.get(0).reminder=0;invalid.appointments.get(0).reminder=-1;rejects(()->encode(invalid),"negative event reminder");
        invalid.appointments.get(0).reminder=0;invalid.appointments.get(0).duration=0;rejects(()->encode(invalid),"zero duration");
        invalid.appointments.get(0).duration=1441;rejects(()->encode(invalid),"excessive duration");
        invalid.appointments.get(0).duration=1;check(decode(encode(invalid)).appointments.get(0).duration==1,"one minute event");
        Map<Integer,Long> scheduled=new HashMap<>();
        OrganizerLogic.scheduleReminders(s,scheduled::put);
        check(scheduled.size()==2&&scheduled.get(2)==due&&scheduled.get(3)==due,"simultaneous reminders restored under distinct record IDs");
        check(OrganizerLogic.fire(s,2,due,due-1,utc)==null,"early reminder rejected");
        OrganizerData.Ring taskRing=OrganizerLogic.fire(s,2,due,due+100,utc);
        OrganizerData.Ring eventRing=OrganizerLogic.fire(s,3,due,due,utc);
        check(taskRing.label.equals("Task reminder")&&eventRing.label.equals("Appointment reminder"),"lock screen labels are generic");
        check(s.tasks.get(0).reminder==0&&s.appointments.get(0).reminder==0&&s.rings.size()==3,"consumed independently beside alarm");
        taskRing.label="private";eventRing.label="private";
        s=decode(encode(s));
        check(s.rings.get(1).label.equals("Task reminder")&&s.rings.get(2).label.equals("Appointment reminder"),"restore ignores stored reminder labels");
        scheduled.clear();OrganizerLogic.scheduleReminders(s,scheduled::put);
        check(scheduled.isEmpty()&&OrganizerLogic.fire(s,2,due,due+200,utc)==null,"no duplicate after restart");
        check(!OrganizerLogic.finish(s,2,due-1,true,due,0,1)&&s.rings.size()==3,"stale notification action ignored");
        for(int id:new int[]{2,3})check(OrganizerLogic.finish(s,id,due,true,due+200,0,1),"snooze reminder "+id);
        long later=due+540200;
        s=decode(encode(s));OrganizerLogic.scheduleReminders(s,scheduled::put);
        check(scheduled.size()==2&&scheduled.get(2)==later&&scheduled.get(3)==later,"both snoozes survive restart");
        check(OrganizerLogic.fire(s,3,due,later,utc)==null,"previous event delivery cannot fire snooze");
        check(OrganizerLogic.fire(s,3,later,later,utc)!=null&&OrganizerLogic.finish(s,3,later,false,later,0,1)
            &&s.appointments.get(0).reminder==0,"dismiss leaves event unscheduled");
        s.tasks.get(0).done=true;scheduled.clear();OrganizerLogic.scheduleReminders(s,scheduled::put);
        check(scheduled.isEmpty()&&OrganizerLogic.fire(s,2,later,later,utc)==null,"done task ignored");
        s.tasks.clear();check(OrganizerLogic.fire(s,2,later,later,utc)==null,"removed task ignored");
        s.appointments.get(0).reminder=later+1;
        check(OrganizerLogic.fire(s,3,later,later+1,utc)==null,"edited event ignores old due time");
        check(OrganizerLogic.fire(s,3,later+1,later+1,utc)!=null,"replacement rings");
        s.appointments.get(0).reminder=later+2;
        check(decode(encode(s)).rings.size()==1,"replaced event ring cannot return on restart");
        check(!OrganizerLogic.finish(s,3,later+1,true,later+1,0,1)&&s.appointments.get(0).reminder==later+2,"stale snooze cannot replace new reminder");
        s.appointments.clear();check(OrganizerLogic.fire(s,3,later+2,later+2,utc)==null,"removed appointment ignored");
    }
    public static void main(String[] args)throws Exception{
        TimeZone utc=TimeZone.getTimeZone("UTC");
        alarmStorage();
        reminders(utc);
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
        PocketCalculator pocket=new PocketCalculator();
        for(String row:new String[]{"2+3=5","8-3=5","6*7=42","28/2=14","1.5+2=3.5","200+10%=220",
                "200-10%=180","6*50%=3","2+3*4=20","0.1+0.2=0.3","1/3=0.333333333","123456789-9=123456780"}){
            pocket.reset();
            for(char c:row.substring(0,row.indexOf('=')+1).toCharArray()){
                int op="/*-+.%=".indexOf(c);
                if(op<0)pocket.digit(c);else pocket.select(op);
            }
            check(pocket.result.equals(row.substring(row.indexOf('=')+1)),row);
            String result=pocket.result;pocket.select(6);check(pocket.result.equals(result),"repeated equals "+row);
        }
        pocket.reset();pocket.digit('5');pocket.memory(0);pocket.clear();pocket.memory(1);
        check(pocket.first.equals("5"),"memory recall");
        pocket.memory(2);pocket.memory(3);check(pocket.memory.isEmpty()&&pocket.first.equals("-5"),"clear memory then negate");
        pocket.reset();for(char c:"1234567890".toCharArray())pocket.digit(c);
        check(pocket.first.equals("123456789"),"ninth digit");
        pocket.clear();pocket.digit('0');pocket.select(1);pocket.digit('9');pocket.select(6);
        check(pocket.error.contains("large"),"overflow");
        pocket.reset();pocket.select(0);pocket.digit('0');pocket.select(6);
        check(pocket.error.contains("zero"),"zero divisor");
        if(args.length>0){OriginalLanguage lng=OriginalLanguage.read(Files.newInputStream(Paths.get(args[0])));Map<String,Integer> slots=new HashMap<>();for(int i=0;i<lng.resourceCount();i++){String v=lng.slot(i).text;if(!slots.containsKey(v))slots.put(v,i);}
            for(String text:new String[]{"Notes","Tasks","Calendar","Timer","Stopwatch","Alarms","Calculator","Code memo","Save","Delete","Edit","Snooze","Turn off","New note","New task","New appointment","Time","Date","Start","Stop"}){
                Integer slot=slots.get(text);System.out.println("LABEL "+text+": "+(slot==null?"adaptation (exact English absent)":"original LNG slot "+slot));}
            check(slots.containsKey("Notes")&&slots.containsKey("Calendar")&&slots.containsKey("Calculator"),"primary organizer labels exist in original LNG");
        }
        System.out.println("PASS "+checks+" organizer host data, recurrence, delivery, timer, stopwatch and calculator checks; no device alarms scheduled");
    }
}
