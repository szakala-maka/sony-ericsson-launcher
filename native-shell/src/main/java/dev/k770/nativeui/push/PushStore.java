package dev.k770.nativeui.push;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class PushStore {
    private final SharedPreferences prefs;
    PushStore(Context context){this(context.getSharedPreferences("service-indications-v1",0));}
    PushStore(SharedPreferences prefs){this.prefs=prefs;}
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    void enable(boolean on){prefs.edit().putBoolean("enabled",on).apply();}
    int mode(){return Math.max(0,Math.min(2,prefs.getInt("mode",PushPolicy.ASK)));}
    void mode(int mode){prefs.edit().putInt("mode",mode).apply();}
    boolean restricted(){return prefs.getBoolean("restricted",false);}
    void restricted(boolean on){prefs.edit().putBoolean("restricted",on).apply();}
    private Set<String> allowed(){return new HashSet<>(prefs.getStringSet("allow",Collections.emptySet()));}
    List<String> entries(){
        List<String> list=new ArrayList<>(allowed());Collections.sort(list);return list;
    }
    boolean add(boolean ip,String value){
        String valid=ip?PushPolicy.address(value):PushPolicy.centre(value);
        Set<String> list=allowed();
        if(valid.isEmpty()||list.size()>=32||!list.add((ip?"ip:":"tel:")+valid))return false;
        prefs.edit().putStringSet("allow",list).apply();return true;
    }
    void remove(String entry){
        Set<String> list=allowed();list.remove(entry);prefs.edit().putStringSet("allow",list).apply();
    }
    // Called on the main thread by the protected receiver. The payload is at most 4 KiB.
    void receive(String centre,String gateway,byte[] body)throws IOException{
        if(!enabled())return;
        int decision=PushPolicy.decision(mode(),restricted(),allowed(),centre,gateway);
        if(decision==PushPolicy.NEVER)return;
        String text=ServiceIndication.read(body);
        long seq=prefs.getLong("seq",0)+1;
        SharedPreferences.Editor edit=prefs.edit().putLong("seq",seq);
        if(decision==PushPolicy.ASK){
            edit.putString("pending",text).putLong("pending-id",seq);
        }else append(edit,text);
        edit.apply();
    }
    private void append(SharedPreferences.Editor edit,String text){
        long slot=prefs.getLong("last",0)+1;
        edit.putLong("last",slot).putString("item."+slot,text);
        edit.remove("item."+(slot-20));
    }
    long pending(){return prefs.getLong("pending-id",0);}
    void decide(long expected,boolean accept){
        if(expected==0||expected!=pending())return;
        SharedPreferences.Editor edit=prefs.edit();
        if(accept)append(edit,prefs.getString("pending",""));
        edit.remove("pending").remove("pending-id").apply();
    }
    List<Long> messages(){
        List<Long> list=new ArrayList<>();
        long last=prefs.getLong("last",0);
        for(long slot=last;slot>0&&slot>last-20;slot--)if(prefs.contains("item."+slot))list.add(slot);
        return list;
    }
    String message(long slot){return prefs.getString("item."+slot,"");}
    void delete(long slot){prefs.edit().remove("item."+slot).apply();}
}
