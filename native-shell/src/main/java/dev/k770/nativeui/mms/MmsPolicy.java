package dev.k770.nativeui.mms;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.net.URI;
import java.util.Locale;

/** Settings apply to future deliveries. A changed endpoint always needs another explicit approval. */
final class MmsPolicy {
    static final int ALWAYS=0, ASK_ROAMING=1, NOT_ROAMING=2, ASK=3, OFF=4;
    static final int ADS=1, ANONYMOUS=2;
    static final String[] PERIODS={"1 hour","12 hours","1 day","1 week","Network maximum"};
    static final String[] MODES={"Always","Ask in roaming","Not in roaming","Always ask","Off"};
    static final String[] FILTERS={"Advertisements","Anonymous"};
    private static final long[] SECONDS={3600,43200,86400,604800,0};
    static final String FILTERED="Filtered MMS";
    private MmsPolicy(){}

    static SharedPreferences prefs(Context c){return c.getSharedPreferences("sony-mms-ui",Context.MODE_PRIVATE);}
    static int validity(SharedPreferences p){
        int i=p.getInt("validity",4);
        return i>=0&&i<SECONDS.length?i:4;
    }
    static long seconds(SharedPreferences p){return SECONDS[validity(p)];}
    static int mode(SharedPreferences p){
        int i=p.getInt("download",ASK);
        return i>=0&&i<=OFF?i:ASK;
    }
    static int accepted(SharedPreferences p){return p.getInt("accept",ADS|ANONYMOUS)&3;}
    static boolean filtered(SharedPreferences p,MmsPdu.Decoded d){
        int mask=accepted(p);
        return ((mask&ADS)==0&&"advertisement".equals(d.messageClass))
                ||((mask&ANONYMOUS)==0&&d.from.trim().isEmpty());
    }
    static String origin(String location)throws IOException{
        URI u=URI.create(MmsLocation.check(location));
        return u.getScheme().toLowerCase(Locale.ROOT)+"://"+u.getRawAuthority().toLowerCase(Locale.ROOT);
    }
    static void remember(SharedPreferences p,MmsMessage m)throws IOException{
        if(!m.incoming||m.subscription<0||m.subscription==Integer.MAX_VALUE||!"Received".equals(m.status))return;
        String server=origin(m.location);
        // Only a short origin can be shown in full in the confirmation. Never persist the URL or token here.
        if(server.length()<=55)p.edit().putString("lastServer",server).putInt("lastSim",m.subscription).apply();
    }
    static boolean alerts(int mode,int network){
        return mode!=OFF&&(mode!=NOT_ROAMING||network!=MmsNetwork.ROAMING);
    }
    static boolean automatic(SharedPreferences p,MmsPdu.Decoded d,int sim,int network,long now)throws IOException{
        // Mode, origin and SIM must come from the same approval, even during a settings change.
        java.util.Map<String,?> approved=p.getAll();
        int mode=approved.get("download") instanceof Integer?(Integer)approved.get("download"):ASK;
        if(mode<0||mode>=ASK||sim<0||sim==Integer.MAX_VALUE||!Integer.valueOf(sim).equals(approved.get("approvedSim"))
                ||!(network==MmsNetwork.HOME||mode==ALWAYS&&network==MmsNetwork.ROAMING)
                ||d.type!=MmsPdu.NOTIFICATION||filtered(p,d)||d.size<=0
                ||d.size>Math.min(p.getInt("maximum",300*1024),MmsMessage.MAX_BYTES)
                ||!d.contentType.isEmpty()||d.expirySeconds<=(d.relativeExpiry?0:now/1000)
                ||!("personal".equals(d.messageClass)||"advertisement".equals(d.messageClass)
                     ||"informational".equals(d.messageClass)||"auto".equals(d.messageClass)))return false;
        long last=p.getLong("lastAuto",0);
        return now>0&&(last==0||now-last>=60000)&&origin(d.location).equals(approved.get("approvedServer"));
    }
}
