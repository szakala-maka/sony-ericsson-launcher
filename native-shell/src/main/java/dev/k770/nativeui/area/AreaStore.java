package dev.k770.nativeui.area;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local channel directory. Never controls the baseband or Android emergency alerts. */
final class AreaStore {
    private final SharedPreferences prefs;
    AreaStore(SharedPreferences prefs){this.prefs=prefs;}
    static boolean valid(String number){return number!=null&&number.matches("[0-9]{3}");}
    List<String> numbers(){
        List<String> ids=new ArrayList<>();
        for(String key:prefs.getAll().keySet())if(valid(key))ids.add(key);
        Collections.sort(ids);
        return ids;
    }
    boolean exists(String number){return valid(number)&&prefs.contains(number);}
    String name(String number){return prefs.getString(number,"");}
    boolean marked(String number){return prefs.getBoolean("on."+number,false);}
    void mark(String number,boolean on){
        if(exists(number))prefs.edit().putBoolean("on."+number,on).apply();
    }
    boolean put(String number,String description,boolean editing){
        String label=description.trim();
        if(!valid(number)||label.isEmpty()||label.length()>64||exists(number)!=editing)return false;
        SharedPreferences.Editor change=prefs.edit().putString(number,label);
        if(!editing)change.putBoolean("on."+number,true);
        change.apply();return true;
    }
    void delete(String number){
        if(exists(number))prefs.edit().remove(number).remove("on."+number).apply();
    }
    boolean enabled(boolean cell){return prefs.getBoolean(cell?"cell":"reception",false);}
    void enable(boolean cell,boolean on){prefs.edit().putBoolean(cell?"cell":"reception",on).apply();}
    int languages(){return prefs.getInt("languages",1)&63;}
    void toggle(int row){
        int bits=languages();
        if(row==0)bits=bits==1?0:1;
        else if((bits&1)==0&&row>=1&&row<=5)bits^=1<<row;
        prefs.edit().putInt("languages",bits).apply();
    }
}
