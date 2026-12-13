package android.content.pm;
public final class ResolveInfo {
    public final ActivityInfo activityInfo=new ActivityInfo();
    public ResolveInfo(String pkg,boolean enabled,boolean exported){
        activityInfo.packageName=pkg;
        activityInfo.name="Editor";
        activityInfo.enabled=enabled;
        activityInfo.exported=exported;
    }
}
