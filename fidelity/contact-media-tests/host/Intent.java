package android.content;
import android.net.Uri;
public final class Intent {
    public String action,type,pkg,cls;
    public Uri uri;
    public Intent(String action){this.action=action;}
    public Intent(Intent other){action=other.action;type=other.type;uri=other.uri;}
    public Intent setDataAndType(Uri uri,String type){this.uri=uri;this.type=type;return this;}
    public Intent setClassName(String pkg,String cls){this.pkg=pkg;this.cls=cls;return this;}
}
