package android.content;

public final class ComponentName {
    private final String name;
    public ComponentName(Context context,Class<?> type){name=context.getPackageName()+"/"+type.getName();}
    private ComponentName(String value){name=value;}
    public static ComponentName unflattenFromString(String value){return new ComponentName(value);}
    @Override public int hashCode(){return name.hashCode();}
    @Override public boolean equals(Object other){
        return other instanceof ComponentName && name.equals(((ComponentName)other).name);
    }
}
