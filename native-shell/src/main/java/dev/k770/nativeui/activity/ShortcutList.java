package dev.k770.nativeui.activity;

import android.content.SharedPreferences;
import java.util.*;
import org.json.*;

/** Delete and Move act on a local shortcut, never its target. */
final class ShortcutList {
    private final SharedPreferences preferences;
    private final ArrayList<String> items=new ArrayList<>();
    private static final int LIMIT=32;
    static final String[] ORIGINAL={"BlueTooth_Settings","MediaPlayer","RSS_Reader","MusicRecognition",
            "DemoMode_Id","Menu_CalendarMain","Msg_WriteNew","main"};
    ShortcutList(SharedPreferences preferences){
        this.preferences=preferences;
        String raw=preferences.getString("shortcuts",null);
        if(raw!=null)try{
            JSONArray saved=new JSONArray(raw);
            for(int i=0;i<Math.min(saved.length(),LIMIT);i++){
                String key=saved.getString(i);
                if(key.length()<=2048&&!items.contains(key))items.add(key);
            }
            return;
        }catch(JSONException invalid){items.clear();}
        items.addAll(Arrays.asList(ORIGINAL));
    }
    int size(){return items.size();}
    String get(int index){return items.get(index);}
    int find(String key){return items.indexOf(key);}
    boolean add(String key){
        if(items.size()>=LIMIT||items.contains(key)||key.length()>2048)return false;
        items.add(0,key);save();return true;
    }
    void remove(int index){items.remove(index);save();}
    void move(int from,int to){items.add(to,items.remove(from));save();}
    private void save(){preferences.edit().putString("shortcuts",new JSONArray(items).toString()).apply();}
}
