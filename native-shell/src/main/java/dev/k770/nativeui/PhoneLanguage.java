package dev.k770.nativeui;

import android.content.Context;
import android.telephony.TelephonyManager;
import java.io.IOException;
import java.util.Locale;

/** Original Sony interface language, separate from the Android application locale. */
public final class PhoneLanguage {
    private static final String[] TAGS={"sim","en","tr","ru","ar","uk","az"};
    private final Context context;
    private final OriginalResources resources;
    private volatile OriginalLanguage current;
    private int choice;

    PhoneLanguage(Context context,OriginalResources resources){
        this.context=context.getApplicationContext();
        this.resources=resources;
        current=resources.language();
        String selected=context.getSharedPreferences("sony-language",0).getString("selected","en");
        for(int i=0;i<TAGS.length;i++)if(TAGS[i].equals(selected)){
            try{set(i,false);}catch(IOException ignored){choice=1;}
            return;
        }
        choice=1;
    }
    private String sim(){
        String country="";
        try{
            TelephonyManager manager=context.getSystemService(TelephonyManager.class);
            if(manager!=null)country=manager.getSimCountryIso();
        }catch(SecurityException|UnsupportedOperationException ignored){}
        switch(country==null?"":country.toLowerCase(Locale.ROOT)){
            case "tr":return "tr";
            case "az":return "az";
            case "ru":return "ru";
            case "ua":return "uk";
            case "sa":case "ae":case "eg":case "om":case "qa":case "kw":case "bh":
            case "iq":case "jo":case "lb":case "sy":case "ye":case "sd":case "ly":
            case "ma":case "dz":case "tn":case "ps":case "mr":return "ar";
            default:return "en";
        }
    }
    public void select(int index)throws IOException{set(index,true);}
    private void set(int index,boolean save)throws IOException{
        if(index<0||index>=TAGS.length)throw new IOException("Unknown phone language");
        String tag=index==0?sim():TAGS[index];
        OriginalLanguage language=tag.equals("en")?resources.language():SonyLanguagePack.load(context.getAssets(),tag);
        if(language.resourceCount()!=resources.language().resourceCount())throw new IOException("Language count mismatch");
        current=language;choice=index;
        if(save)context.getSharedPreferences("sony-language",0).edit().putString("selected",TAGS[index]).apply();
    }
    public int selected(){return choice;}
    public boolean english(){return current==resources.language();}
    public OriginalLanguage pack(){return current;}
    public String slot(int id)throws IOException{
        try{return current.slot(id).text;}
        catch(IOException missing){return resources.textSlot(id);}
    }
    public String title(String symbol)throws IOException{return slot(resources.textId(symbol));}
    public String label(OriginalMenu.Label label)throws IOException{
        return label.textId()==null||english()?label.requireText(resources):title(label.textId());
    }
}
