package dev.k770.nativeui.signature;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

/** One local signature. A revision prevents stale editor/confirmation restores. */
public final class SignatureStore {
    private final SharedPreferences prefs;

    SignatureStore(Context context) {
        prefs=context.getSharedPreferences("message-signature", Context.MODE_PRIVATE);
    }

    String text(){return prefs.getString("text","");}
    boolean enabled(){return prefs.getBoolean("enabled",false) && !text().isEmpty();}
    String revision(){return prefs.getString("revision","");}

    void write(String value,boolean enabled){
        SharedPreferences.Editor change=prefs.edit();
        if(value.isEmpty())change.remove("text");
        else change.putString("text",value);
        change.putBoolean("enabled",enabled && !value.isEmpty())
              .putString("revision",UUID.randomUUID().toString()).apply();
    }

    /** Read only on an explicit insert action. No formatting or draft changes. */
    public static String selectedText(Context context){
        SignatureStore store=new SignatureStore(context);
        return store.enabled()?store.text():"";
    }
}
