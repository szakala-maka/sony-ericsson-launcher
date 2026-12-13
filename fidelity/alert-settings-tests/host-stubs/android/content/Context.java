package android.content;

public class Context {
    public void startActivity(Intent intent){throw new AssertionError();}
    private final SharedPreferences prefs=new SharedPreferences();
    public SharedPreferences getSharedPreferences(String name,int mode){
        if(!"sony-activity-v1".equals(name)||mode!=0)throw new AssertionError(name);
        return prefs;
    }
}
