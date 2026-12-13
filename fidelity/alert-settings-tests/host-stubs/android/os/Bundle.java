package android.os;

import java.util.*;

public final class Bundle {
    private final Map<String,Object> data=new HashMap<>();
    public void putInt(String k,int v){data.put(k,v);}
    public void putString(String k,String v){data.put(k,v);}
    public void putBoolean(String k,boolean v){data.put(k,v);}
    public void putBundle(String k,Bundle v){data.put(k,v);}
    public int getInt(String k,int fallback){return (Integer)data.getOrDefault(k,fallback);}
    public int getInt(String k){return getInt(k,0);}
    public String getString(String k,String fallback){return (String)data.getOrDefault(k,fallback);}
    public boolean getBoolean(String k){return (Boolean)data.getOrDefault(k,false);}
    public Bundle getBundle(String k){return (Bundle)data.get(k);}
}
