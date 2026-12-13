package android.content;

import java.util.*;

public final class SharedPreferences {
    private final Map<String,Boolean> switches=new HashMap<>();
    private final Map<String,Set<String>> sets=new HashMap<>();
    public int writes;
    public boolean getBoolean(String key,boolean fallback){return switches.getOrDefault(key,fallback);}
    public Set<String> getStringSet(String key,Set<String> fallback){return sets.getOrDefault(key,fallback);}
    public Editor edit(){return new Editor();}
    public final class Editor {
        public Editor putBoolean(String key,boolean value){switches.put(key,value);return this;}
        public Editor putStringSet(String key,Set<String> value){
            sets.put(key,Collections.unmodifiableSet(new HashSet<>(value)));return this;
        }
        public void apply(){writes++;}
    }
}
