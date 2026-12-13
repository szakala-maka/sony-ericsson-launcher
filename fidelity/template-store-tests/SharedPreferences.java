package android.content;

import java.util.HashMap;
import java.util.Map;

/** Host double with staged edits, including Android's null-as-removal rule. */
public final class SharedPreferences {
    private final Map<String,Object> data=new HashMap<>();
    public Map<String,Object> getAll(){return new HashMap<>(data);}
    public int getInt(String key,int fallback){return (Integer)data.getOrDefault(key,fallback);}
    public String getString(String key,String fallback){return (String)data.getOrDefault(key,fallback);}
    public Editor edit(){return new Editor();}

    public final class Editor {
        private final Map<String,Object> pending=new HashMap<>();
        public Editor putInt(String key,int value){pending.put(key,value);return this;}
        public Editor putString(String key,String value){pending.put(key,value);return this;}
        public Editor remove(String key){pending.put(key,null);return this;}
        public void apply(){
            pending.forEach((key,value)->{
                if(value==null)data.remove(key);
                else data.put(key,value);
            });
        }
    }
}
