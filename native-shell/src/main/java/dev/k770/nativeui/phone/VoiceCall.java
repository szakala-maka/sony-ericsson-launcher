package dev.k770.nativeui.phone;

import android.telecom.Call;
import android.telecom.TelecomManager;

/** The display only sees the presented identity. Never retain DTMF or post-dial digits. */
final class VoiceCall {
    enum Action { ANSWER, END, HOLD, SWITCH, MUTE, SPEAKER, CONTINUE, CANCEL, TONE, SILENCE, ACCOUNT }
    interface Source {
        VoiceCall read();
        String perform(VoiceCall shown,Action action,char tone);
        String endReason();
    }
    final Object token;
    final int state;
    final String name,number,second;
    final long seconds;
    final boolean hold,swap,mute,speaker,postDial,headset;
    VoiceCall(Object token,int state,String name,String number,String second,long seconds,
              boolean hold,boolean swap,boolean mute,boolean speaker,boolean postDial,boolean headset){
        this.token=token;this.state=state;this.name=name;this.number=number;this.second=second;
        this.seconds=seconds;this.hold=hold;this.swap=swap;this.mute=mute;
        this.speaker=speaker;this.postDial=postDial;this.headset=headset;
    }
    boolean ringing(){return state==Call.STATE_RINGING;}
    boolean talking(){return state==Call.STATE_ACTIVE;}
    boolean held(){return state==Call.STATE_HOLDING;}
    boolean choosing(){return state==Call.STATE_SELECT_PHONE_ACCOUNT;}
    boolean ending(){return state==Call.STATE_DISCONNECTING;}
    String label(){
        if(ringing())return second.isEmpty()?"Incoming call":"Call waiting";
        if(talking())return "Ongoing call";
        if(held())return "On hold";
        if(choosing())return "Select calling account";
        if(ending())return "Ending call";
        return state==Call.STATE_NEW?"Connecting":"Calling";
    }
    boolean sameControls(VoiceCall next){
        return next!=null&&token==next.token&&state==next.state&&swap==next.swap&&hold==next.hold
                &&postDial==next.postDial&&mute==next.mute&&speaker==next.speaker&&headset==next.headset;
    }

    static final class Telecom implements Source {
        private final android.content.Context context;
        Telecom(android.content.Context context){this.context=context;}
        public String endReason(){return SonyInCallService.endReason();}
        public VoiceCall read(){
            Call c=SonyInCallService.primary();
            if(c==null)return null;
            boolean swap=false;
            String second="";
            for(Call other:SonyInCallService.all()){
                if(other==c)continue;
                if(other.getState()==Call.STATE_HOLDING&&other.getDetails()!=null
                        &&other.getDetails().can(Call.Details.CAPABILITY_HOLD))swap=true;
                if(other.getState()==Call.STATE_HOLDING||other.getState()==Call.STATE_ACTIVE)
                    second=SonyInCallService.identity(other);
            }
            String remaining=c.getRemainingPostDialSequence();
            return new VoiceCall(c,c.getState(),SonyInCallService.identity(c),SonyInCallService.number(c),
                    second,SonyInCallService.seconds(c),c.getDetails()!=null&&c.getDetails().can(Call.Details.CAPABILITY_HOLD),
                    swap,SonyInCallService.muted(),SonyInCallService.speaker(),
                    remaining!=null&&!remaining.isEmpty()&&c.getState()==Call.STATE_ACTIVE,SonyInCallService.headset());
        }
        // Telecom accepts the default dialer in lieu of privileged MODIFY_PHONE_STATE.
        // Check the current role on every press and handle vendor refusal locally.
        @android.annotation.SuppressLint("MissingPermission")
        static String silence(android.content.Context context){
            SonyInCallService.silenceAnnouncement();
            try{
                TelecomManager telecom=context.getSystemService(TelecomManager.class);
                if(telecom==null||!context.getPackageName().equals(telecom.getDefaultDialerPackage()))
                    return "Default phone required";
                telecom.silenceRinger();
                return null;
            }catch(RuntimeException refused){return "Unable to silence ringer";}
        }
        public String perform(VoiceCall shown,Action action,char tone){
            if(!shown.sameControls(read()))return "Call changed";
            switch(action){
                case ANSWER:return SonyInCallService.answer();
                case END:return SonyInCallService.end();
                case HOLD:return SonyInCallService.hold();
                case SWITCH:return SonyInCallService.resumeHeld();
                case MUTE:return SonyInCallService.mute();
                case SPEAKER:return SonyInCallService.speakerphone();
                case TONE:return SonyInCallService.dtmf(tone);
                case SILENCE:
                    if(!shown.ringing())break;
                    return silence(context);
                case CONTINUE:case CANCEL:
                    if(!shown.postDial)break;
                    try{((Call)shown.token).postDialContinue(action==Action.CONTINUE);return null;}
                    catch(RuntimeException refused){return "Unable to change waiting digits";}
                default:break;
            }
            return "Unavailable";
        }
    }
}
