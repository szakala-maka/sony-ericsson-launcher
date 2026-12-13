package android.app;
import android.content.Intent;
import android.content.pm.PackageManager;
public final class Activity {
    private final PackageManager manager=new PackageManager();
    public Intent started;
    public PackageManager getPackageManager(){return manager;}
    public String getPackageName(){return "dev.k770.launcher";}
    public void startActivity(Intent intent){
        if("denied".equals(intent.pkg))throw new SecurityException();
        assert !"dev.k770.launcher".equals(intent.pkg);
        started=intent;
    }
}
