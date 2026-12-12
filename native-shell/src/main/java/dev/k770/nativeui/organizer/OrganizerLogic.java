package dev.k770.nativeui.organizer;

import java.util.*;

/** Host-testable timer and alarm delivery transitions; never talks to the Android scheduler. */
public final class OrganizerLogic {
    private OrganizerLogic(){}
    public static long timerRemaining(OrganizerData.State s,long wall,long elapsed,int boot){
        if(s.timerDeadline==0)return s.timerPaused;
        if(s.timerBoot==boot&&s.timerElapsedDeadline>0)return Math.max(0,s.timerElapsedDeadline-elapsed);
        return Math.max(0,s.timerDeadline-wall);
    }
    public static void startTimer(OrganizerData.State s,long duration,long wall,long elapsed,int boot){
        if(duration<=0||duration>100L*3600000)throw new IllegalArgumentException("Timer duration out of range");
        s.timerDeadline=wall+duration;s.timerElapsedDeadline=elapsed+duration;s.timerBoot=boot;s.timerPaused=0;
    }
    public static void pauseTimer(OrganizerData.State s,long wall,long elapsed,int boot){s.timerPaused=timerRemaining(s,wall,elapsed,boot);s.timerDeadline=0;s.timerElapsedDeadline=0;}
    public static void resetTimer(OrganizerData.State s){s.timerDeadline=0;s.timerElapsedDeadline=0;s.timerPaused=0;}
    public interface Schedule { void register(int id,long at); }
    /** Absolute reminders survive timezone changes. Overdue occurrences are delivered once. */
    public static void scheduleReminders(OrganizerData.State s,Schedule schedule){
        for(OrganizerData.Task t:s.tasks)if(!t.done&&t.reminder>0)schedule.register(t.id,t.reminder);
        for(OrganizerData.Appointment a:s.appointments)if(a.reminder>0)schedule.register(a.id,a.reminder);
    }
    public static OrganizerData.Ring fire(OrganizerData.State s,int id,long at,long now,TimeZone zone){
        if(at<=0||at>now)return null;
        OrganizerData.Alarm a=s.alarm(id);
        String label;
        if(id==OrganizerData.TIMER_ID){if(s.timerDeadline!=at)return null;resetTimer(s);label="Timer";}
        else if(a!=null){
            if(!a.enabled||a.next!=at)return null;
            a.snooze=0;if(a.weekdays==0){a.enabled=false;a.next=0;}else a.next=OrganizerData.nextAlarm(a,now,zone);
            label=a.label.isEmpty()?"Alarm":a.label;
        }else{
            OrganizerData.ReminderRecord record=s.reminderRecord(id);
            if(record==null||record.reminder!=at)return null;
            record.reminder=0;
            label=record.publicLabel();
        }
        OrganizerData.Ring ring=new OrganizerData.Ring();ring.id=id;ring.at=at;ring.label=label;
        for(Iterator<OrganizerData.Ring> it=s.rings.iterator();it.hasNext();)if(it.next().id==id)it.remove();
        s.rings.add(ring);return ring;
    }
    public static boolean finish(OrganizerData.State s,int id,long at,boolean snooze,long now,long elapsed,int boot){
        for(Iterator<OrganizerData.Ring> it=s.rings.iterator();it.hasNext();){
            OrganizerData.Ring r=it.next();
            if(r.id!=id||r.at!=at)continue;
            it.remove();
            if(!snooze)return true;
            long delay=9*60000L;
            OrganizerData.Alarm a=s.alarm(id);
            if(id==OrganizerData.TIMER_ID)startTimer(s,delay,now,elapsed,boot);
            else if(a!=null){a.enabled=true;a.snooze=now+delay;a.next=a.snooze;}
            else{
                OrganizerData.ReminderRecord record=s.reminderRecord(id);
                if(record==null||record.reminder!=0)return false;
                record.reminder=now+delay;
            }
            return true;
        }
        return false;
    }
}
