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
    public static OrganizerData.Ring fire(OrganizerData.State s,int id,long at,long now,TimeZone zone){
        if(at<=0||at>now)return null;
        if(id==OrganizerData.TIMER_ID){if(s.timerDeadline!=at)return null;resetTimer(s);}
        else {OrganizerData.Alarm a=s.alarm(id);if(a==null||!a.enabled||a.next!=at)return null;
            a.snooze=0;if(a.weekdays==0){a.enabled=false;a.next=0;}else a.next=OrganizerData.nextAlarm(a,now,zone);
        }
        OrganizerData.Ring ring=new OrganizerData.Ring();ring.id=id;ring.at=at;
        OrganizerData.Alarm alarm=s.alarm(id);ring.label=id==OrganizerData.TIMER_ID?"Timer":alarm.label.isEmpty()?"Alarm":alarm.label;
        for(Iterator<OrganizerData.Ring> it=s.rings.iterator();it.hasNext();)if(it.next().id==id)it.remove();
        s.rings.add(ring);return ring;
    }
    public static boolean finish(OrganizerData.State s,int id,long at,boolean snooze,long now,long elapsed,int boot){
        boolean matched=false;for(Iterator<OrganizerData.Ring> it=s.rings.iterator();it.hasNext();){OrganizerData.Ring r=it.next();if(r.id==id&&r.at==at){it.remove();matched=true;}}
        if(matched&&snooze){if(id==OrganizerData.TIMER_ID)startTimer(s,9*60000L,now,elapsed,boot);
            else {OrganizerData.Alarm a=s.alarm(id);if(a!=null){a.enabled=true;a.snooze=now+9*60000L;a.next=a.snooze;}}}
        return matched;
    }
}
