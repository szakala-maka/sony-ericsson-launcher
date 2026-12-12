package android.content;
import java.util.HashMap;
public class SharedPreferences {
    private final HashMap<String,Object> data=new HashMap<>();
    public String getString(String k,String fallback){return (String)data.getOrDefault(k,fallback);}
    public boolean getBoolean(String k,boolean fallback){return (Boolean)data.getOrDefault(k,fallback);}
    public Editor edit(){return new Editor();}
    public class Editor {
        private final HashMap<String,Object> next=new HashMap<>(data);
        public Editor putString(String k,String v){next.put(k,v);return this;}
        public Editor putBoolean(String k,boolean v){next.put(k,v);return this;}
        public Editor remove(String k){next.remove(k);return this;}
        public void apply(){data.clear();data.putAll(next);}
    }
}
