package android.net;
public final class Uri {
    private final String value;
    public Uri(String value){this.value=value;}
    public String toString(){return value;}
    public static Uri withAppendedPath(Uri base,String path){return new Uri(base+"/"+path);}
}
