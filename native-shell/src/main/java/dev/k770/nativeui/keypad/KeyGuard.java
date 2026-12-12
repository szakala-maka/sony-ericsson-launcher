package dev.k770.nativeui.keypad;

/** Foreground keypad guard. It does not own the Android screen or any credentials. */
public final class KeyGuard {
    public static final long AUTO_MS=26500, NOTICE_MS=1650, UNLOCK_MS=3000;
    private long since=-1,noticeEnd,unlockEnd;
    private boolean locked;

    public void update(boolean eligible,boolean automatic,long now){
        if(!eligible){resetTimer();return;}
        if(!automatic||locked)return;
        if(since<0)since=now;
        if(now-since>=AUTO_MS)lock(now);
    }
    public boolean locked(){return locked;}
    public boolean notice(long now){return locked&&now<noticeEnd;}
    public boolean prompt(long now){return locked&&now<unlockEnd;}
    public void resetTimer(){since=-1;}
    public void interrupt(){resetTimer();noticeEnd=unlockEnd=0;}
    public void lock(long now){
        interrupt();
        locked=true;
        noticeEnd=now+NOTICE_MS;
    }
    public void restore(boolean value){interrupt();locked=value;}
    public void press(boolean star,boolean right,long now){
        resetTimer();
        if(!locked)return;
        boolean unlock=right&&prompt(now);
        noticeEnd=unlockEnd=0;
        if(unlock)locked=false;
        else if(star)unlockEnd=now+UNLOCK_MS;
    }
}
