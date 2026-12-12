package android.os;
/** Host-only lifecycle data; never packaged in the app. */
public final class Bundle {
    private final java.util.Map<String,Object> values=new java.util.HashMap<>();
    public void putString(String k,String v){values.put(k,v);}
    public void putInt(String k,int v){values.put(k,v);}
    public void putLong(String k,long v){values.put(k,v);}
    public void putBoolean(String k,boolean v){values.put(k,v);}
    public void putBundle(String k,Bundle v){values.put(k,v);}
    public String getString(String k){return getString(k,null);}
    public String getString(String k,String fallback){Object v=values.get(k);return v instanceof String?(String)v:fallback;}
    public int getInt(String k){return getInt(k,0);}
    public int getInt(String k,int fallback){Object v=values.get(k);return v instanceof Integer?(Integer)v:fallback;}
    public long getLong(String k,long fallback){Object v=values.get(k);return v instanceof Long?(Long)v:fallback;}
    public boolean getBoolean(String k){return Boolean.TRUE.equals(values.get(k));}
    public boolean getBoolean(String k,boolean fallback){Object v=values.get(k);return v instanceof Boolean?(Boolean)v:fallback;}
    public Bundle getBundle(String k){return (Bundle)values.get(k);}
}
