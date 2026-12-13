package dev.k770.nativeui.files;

import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;

/** Remember explicit choices independently for each mounted path or document URI. */
final class FolderLayouts {
    static final List<String> NAMES=Arrays.asList("5 x 5 thumbnails","3 x 3 thumbnails","Thumbnail list","List");
    static final int FIVE=0,THREE=1,THUMB_LIST=2,LIST=3;
    private static final String HISTORY="file-layouts-v1";
    private final SharedPreferences prefs;
    private String current,key;
    private int override=-1;

    FolderLayouts(SharedPreferences prefs){this.prefs=prefs;}

    private void select(String folder){
        if(folder.equals(current))return;
        current=folder;
        try{
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(folder.getBytes(StandardCharsets.UTF_8));
            StringBuilder id=new StringBuilder("layout.");
            for(byte b:digest)id.append(Integer.toHexString((b&255)|256).substring(1));
            key=id.toString();
        }catch(NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
        override=prefs.getInt(key,-1);
    }
    int mode(String folder,PictureBrowser browser){
        if(folder==null)return LIST;
        select(folder);
        if(override>=FIVE&&override<=LIST)return override;
        if(!browser.defaultGrid)return LIST;
        return browser.videoFolder?THREE:FIVE;
    }
    void choose(String folder,int value){
        if(folder==null||value<FIVE||value>LIST)return;
        select(folder);
        SharedPreferences.Editor change=prefs.edit();
        StringBuilder history=new StringBuilder(key);
        int kept=1;
        for(String old:prefs.getString(HISTORY,"").split(",")){
            if(old.equals(key)||!old.matches("layout[.][0-9a-f]{64}"))continue;
            if(kept++<96)history.append(',').append(old);
            else change.remove(old);
        }
        override=value;
        change.putInt(key,value).putString(HISTORY,history.toString()).apply();
    }
}
