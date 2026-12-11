package dev.k770.nativeui.organizer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Platform-free local organizer schema. Times are epoch milliseconds; weekday bit 0 is Monday. */
public final class OrganizerData {
    private OrganizerData() {}
    public static final int TIMER_ID = -1;
    public static final int MAX_RECORDS = 10000;
    public static final class Note { public int id; public String text=""; public long modified; }
    public static final class Task { public int id; public String text="", day=""; public boolean done; }
    public static final class Appointment { public int id; public String text="", day=""; public int minute=540; }
    public static final class Alarm {
        public int id, hour=7, minute, weekdays;
        public String label="";
        public boolean enabled=true;
        public long next, snooze;
        public Alarm copy() { Alarm a=new Alarm();a.id=id;a.hour=hour;a.minute=minute;a.weekdays=weekdays;a.label=label;a.enabled=enabled;a.next=next;a.snooze=snooze;return a; }
    }
    public static final class State {
        public int nextId=1;
        public final List<Note> notes=new ArrayList<>();
        public final List<Task> tasks=new ArrayList<>();
        public final List<Appointment> appointments=new ArrayList<>();
        public final List<Alarm> alarms=new ArrayList<>();
        public boolean watchRunning;
        public long watchAccumulated, watchElapsedStart, watchWallStart;
        public int watchBoot=-1;
        public final List<Long> laps=new ArrayList<>();
        public long timerDeadline, timerPaused, timerElapsedDeadline;
        public int timerBoot=-1;
        public final List<Ring> rings=new ArrayList<>();
        public String calculation="";
        public double answer;
        public int allocateId() { if(nextId<1||nextId==Integer.MAX_VALUE)throw new IllegalStateException("Organizer record limit reached");return nextId++; }
        public Alarm alarm(int id) { for(Alarm a:alarms)if(a.id==id)return a;return null; }
    }
    public static final class Ring { public int id;public long at;public String label=""; }

    /** Strictly future local clock occurrence. Nonexistent DST minutes normalize forward. */
    public static long nextAlarm(Alarm alarm,long now,TimeZone zone) {
        if(alarm.hour<0||alarm.hour>23||alarm.minute<0||alarm.minute>59||(alarm.weekdays&~127)!=0)
            throw new IllegalArgumentException("Invalid alarm time or weekdays");
        if(!alarm.enabled)return 0;
        if(alarm.snooze>now)return alarm.snooze;
        Calendar base=Calendar.getInstance(zone);base.setTimeInMillis(now);
        for(int i=0;i<8;i++) {
            Calendar c=(Calendar)base.clone();c.add(Calendar.DAY_OF_MONTH,i);
            int monday=(c.get(Calendar.DAY_OF_WEEK)+5)%7;
            if(alarm.weekdays!=0&&(alarm.weekdays&(1<<monday))==0)continue;
            c.set(Calendar.HOUR_OF_DAY,alarm.hour);c.set(Calendar.MINUTE,alarm.minute);c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);
            if(c.getTimeInMillis()>now)return c.getTimeInMillis();
        }
        throw new IllegalArgumentException("No future alarm occurrence");
    }
    public static String day(Calendar c) { return String.format(Locale.US,"%04d-%02d-%02d",c.get(Calendar.YEAR),c.get(Calendar.MONTH)+1,c.get(Calendar.DAY_OF_MONTH)); }
    public static Calendar parseDay(String text,TimeZone zone) {
        if(text==null||!text.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException("Use YYYY-MM-DD");
        Calendar c=Calendar.getInstance(zone);c.clear();c.setLenient(false);
        c.set(Integer.parseInt(text.substring(0,4)),Integer.parseInt(text.substring(5,7))-1,Integer.parseInt(text.substring(8,10)),12,0);
        if(c.get(Calendar.YEAR)<1900||c.get(Calendar.YEAR)>9999)throw new IllegalArgumentException("Year must be 1900–9999");
        c.getTimeInMillis();return c;
    }
    public static int parseTime(String value) {
        String s=value.trim();if(s.matches("[0-9]{4}"))s=s.substring(0,2)+":"+s.substring(2);
        if(!s.matches("[0-9]{1,2}:[0-9]{2}"))throw new IllegalArgumentException("Use HH:MM (or HHMM)");
        int h=Integer.parseInt(s.substring(0,s.indexOf(':'))),m=Integer.parseInt(s.substring(s.indexOf(':')+1));
        if(h>23||m>59)throw new IllegalArgumentException("Time must be 00:00–23:59");return h*60+m;
    }
    public static long duration(String value) {
        String s=value.trim();if(!s.matches("[0-9]{1,2}:[0-9]{2}:[0-9]{2}"))throw new IllegalArgumentException("Use HH:MM:SS");
        String[] parts=s.split(":");int h=Integer.parseInt(parts[0]),m=Integer.parseInt(parts[1]),sec=Integer.parseInt(parts[2]);
        if(m>59||sec>59)throw new IllegalArgumentException("Minutes and seconds must be 00–59");
        long result=(h*3600L+m*60L+sec)*1000;if(result<=0)throw new IllegalArgumentException("Enter a duration above zero");return result;
    }
    public static long watchMillis(State s,long elapsed,long wall,int boot) {
        if(!s.watchRunning)return s.watchAccumulated;
        long delta=(s.watchBoot==boot&&elapsed>=s.watchElapsedStart)?elapsed-s.watchElapsedStart:Math.max(0,wall-s.watchWallStart);
        return s.watchAccumulated+delta;
    }
    public static String clock(int minute) { return String.format(Locale.US,"%02d:%02d",minute/60,minute%60); }
    public static String elapsed(long ms,boolean hundredths) {
        long n=Math.max(0,ms);return String.format(Locale.US,"%02d:%02d:%02d",n/3600000,(n/60000)%60,(n/1000)%60)+(hundredths?String.format(Locale.US,".%02d",(n/10)%100):"");
    }

    public static void write(State s,OutputStream output)throws IOException {
        DataOutputStream d=new DataOutputStream(output);d.writeInt(0x534f4e59);d.writeInt(1);d.writeInt(s.nextId);
        count(d,s.notes.size());for(Note n:s.notes){d.writeInt(n.id);string(d,n.text);d.writeLong(n.modified);}
        count(d,s.tasks.size());for(Task t:s.tasks){d.writeInt(t.id);string(d,t.text);string(d,t.day);d.writeBoolean(t.done);}
        count(d,s.appointments.size());for(Appointment a:s.appointments){d.writeInt(a.id);string(d,a.text);string(d,a.day);d.writeInt(a.minute);}
        count(d,s.alarms.size());for(Alarm a:s.alarms){d.writeInt(a.id);string(d,a.label);d.writeInt(a.hour);d.writeInt(a.minute);d.writeInt(a.weekdays);d.writeBoolean(a.enabled);d.writeLong(a.next);d.writeLong(a.snooze);}
        d.writeBoolean(s.watchRunning);d.writeLong(s.watchAccumulated);d.writeLong(s.watchElapsedStart);d.writeLong(s.watchWallStart);d.writeInt(s.watchBoot);
        count(d,s.laps.size());for(long l:s.laps)d.writeLong(l);
        d.writeLong(s.timerDeadline);d.writeLong(s.timerPaused);d.writeLong(s.timerElapsedDeadline);d.writeInt(s.timerBoot);
        count(d,s.rings.size());for(Ring r:s.rings){d.writeInt(r.id);d.writeLong(r.at);string(d,r.label);}
        string(d,s.calculation);d.writeDouble(s.answer);d.flush();
    }
    public static State read(InputStream input)throws IOException {
        DataInputStream d=new DataInputStream(input);if(d.readInt()!=0x534f4e59||d.readInt()!=1)throw new IOException("Unsupported organizer data");
        State s=new State();s.nextId=d.readInt();if(s.nextId<1)throw new IOException("Invalid organizer IDs");
        Set<Integer> ids=new HashSet<>();
        for(int i=count(d);i>0;i--){Note n=new Note();n.id=id(d,ids,s.nextId);n.text=string(d);n.modified=d.readLong();s.notes.add(n);}
        for(int i=count(d);i>0;i--){Task t=new Task();t.id=id(d,ids,s.nextId);t.text=string(d);t.day=string(d);t.done=d.readBoolean();validDay(t.day,true);s.tasks.add(t);}
        for(int i=count(d);i>0;i--){Appointment a=new Appointment();a.id=id(d,ids,s.nextId);a.text=string(d);a.day=string(d);a.minute=d.readInt();validDay(a.day,false);if(a.minute<0||a.minute>1439)throw new IOException("Invalid appointment time");s.appointments.add(a);}
        for(int i=count(d);i>0;i--){Alarm a=new Alarm();a.id=id(d,ids,s.nextId);a.label=string(d);a.hour=d.readInt();a.minute=d.readInt();a.weekdays=d.readInt();a.enabled=d.readBoolean();a.next=d.readLong();a.snooze=d.readLong();if(a.hour<0||a.hour>23||a.minute<0||a.minute>59||(a.weekdays&~127)!=0||a.next<0||a.snooze<0)throw new IOException("Invalid alarm data");s.alarms.add(a);}
        s.watchRunning=d.readBoolean();s.watchAccumulated=d.readLong();s.watchElapsedStart=d.readLong();s.watchWallStart=d.readLong();s.watchBoot=d.readInt();
        for(int i=count(d);i>0;i--){long lap=d.readLong();if(lap<0)throw new IOException("Invalid lap");s.laps.add(lap);}
        s.timerDeadline=d.readLong();s.timerPaused=d.readLong();s.timerElapsedDeadline=d.readLong();s.timerBoot=d.readInt();
        for(int i=count(d);i>0;i--){Ring r=new Ring();r.id=d.readInt();r.at=d.readLong();r.label=string(d);if(r.at<0||r.id==0)throw new IOException("Invalid ringing alarm");s.rings.add(r);}
        s.calculation=string(d);s.answer=d.readDouble();
        if(s.watchAccumulated<0||s.watchElapsedStart<0||s.timerDeadline<0||s.timerPaused<0||s.timerElapsedDeadline<0||Double.isNaN(s.answer)||Double.isInfinite(s.answer)||d.read()!=-1)throw new IOException("Invalid organizer state");return s;
    }
    private static void validDay(String day,boolean optional)throws IOException { if(optional&&day.isEmpty())return;try{parseDay(day,TimeZone.getTimeZone("UTC"));}catch(IllegalArgumentException ex){throw new IOException("Invalid organizer date",ex);} }
    private static int id(DataInputStream d,Set<Integer> ids,int next)throws IOException {int id=d.readInt();if(id<1||id>=next||!ids.add(id))throw new IOException("Invalid or duplicate record ID");return id;}
    private static int count(DataInputStream d)throws IOException {int n=d.readInt();if(n<0||n>MAX_RECORDS)throw new IOException("Invalid record count");return n;}
    private static void count(DataOutputStream d,int n)throws IOException {if(n<0||n>MAX_RECORDS)throw new IOException("Organizer record limit reached");d.writeInt(n);}
    private static String string(DataInputStream d)throws IOException {int size=d.readInt();if(size<0||size>65536)throw new IOException("Invalid text length");byte[] b=new byte[size];d.readFully(b);return new String(b,StandardCharsets.UTF_8);}
    private static void string(DataOutputStream d,String value)throws IOException {byte[] b=value.getBytes(StandardCharsets.UTF_8);if(b.length>65536)throw new IOException("Text is too long");d.writeInt(b.length);d.write(b);}
}
