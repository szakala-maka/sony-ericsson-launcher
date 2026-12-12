package android.os;
import java.util.*;
/** Host-only lifecycle container; does not emulate Android parceling. */
public final class Bundle {
    private final Map<String,Object> values=new HashMap<>();
    public void putString(String k,String v){values.put(k,v);}
    public String getString(String k){return getString(k,null);}
    public String getString(String k,String fallback){Object v=values.get(k);return v instanceof String?(String)v:fallback;}
    public void putInt(String k,int v){values.put(k,v);}
    public int getInt(String k){return getInt(k,0);}
    public int getInt(String k,int fallback){Object v=values.get(k);return v instanceof Integer?(Integer)v:fallback;}
    public void putBoolean(String k,boolean v){values.put(k,v);}
    public boolean getBoolean(String k){return getBoolean(k,false);}
    public boolean getBoolean(String k,boolean fallback){Object v=values.get(k);return v instanceof Boolean?(Boolean)v:fallback;}
    public void putBundle(String k,Bundle v){values.put(k,v);}
    public Bundle getBundle(String k){Object v=values.get(k);return v instanceof Bundle?(Bundle)v:null;}
    public boolean containsKey(String k){return values.containsKey(k);}
    public Set<String> keySet(){return values.keySet();}
    public Object get(String k){return values.get(k);}
}
