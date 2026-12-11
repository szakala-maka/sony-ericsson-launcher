package android.os;
public final class Bundle {
    private final java.util.Map<String,Object> entries=new java.util.HashMap<>();
    public int size(){return entries.size();}
    public void putString(String key,String value){entries.put(key,value);}
    public void putInt(String key,int value){entries.put(key,value);}
    public void putBoolean(String key,boolean value){entries.put(key,value);}
    public String getString(String key,String fallback){Object value=entries.get(key);return value instanceof String?(String)value:fallback;}
    public int getInt(String key,int fallback){Object value=entries.get(key);return value instanceof Integer?(Integer)value:fallback;}
    public boolean getBoolean(String key){return Boolean.TRUE.equals(entries.get(key));}
}
