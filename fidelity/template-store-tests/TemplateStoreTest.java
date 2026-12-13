package dev.k770.nativeui.messages;

import android.content.SharedPreferences;
import java.util.Arrays;
import java.util.Map;

public final class TemplateStoreTest {
    private static String fill(int length){
        char[] chars=new char[length];
        Arrays.fill(chars,'x');
        return new String(chars);
    }

    private static void rejects(SharedPreferences prefs,Class<? extends RuntimeException> error,Runnable action){
        Map<String,Object> before=prefs.getAll();
        try{action.run();throw new AssertionError("Expected "+error.getSimpleName());}
        catch(RuntimeException e){if(!error.isInstance(e))throw e;}
        assert before.equals(prefs.getAll()):"Rejected write changed preferences";
    }

    private static void legacyAndCrud(){
        SharedPreferences prefs=new SharedPreferences();
        String old="  Bună 🌍\r\n\t世界  ",other="Next\nmessage";
        prefs.edit().putInt("templates.count",2).putString("template.0",old)
             .putString("template.1",other).putString("template.2","deleted")
             .putString("template.29","stale").putString("draft.body","private draft").apply();
        Map<String,Object> original=prefs.getAll();
        TemplateStore store=new TemplateStore(prefs);
        assert store.bodies().equals(Arrays.asList(old,other));
        assert store.titles().equals(Arrays.asList("Bună 🌍 世界","Next message"));
        assert prefs.getAll().equals(original):"Read must leave the legacy file intact";

        store.put(0,"Salut 👋",old);
        assert !prefs.getAll().containsKey("template.2")&&!prefs.getAll().containsKey("template.29");
        store.put(-1,"帰宅","  帰ります。\n");
        TemplateStore reopened=new TemplateStore(prefs);
        assert reopened.bodies().equals(Arrays.asList(old,other,"  帰ります。\n"));
        assert reopened.titles().equals(Arrays.asList("Salut 👋","Next message","帰宅"));
        reopened.delete(0);
        assert store.bodies().equals(Arrays.asList(other,"  帰ります。\n"));
        assert store.titles().equals(Arrays.asList("Next message","帰宅"));
        assert !prefs.getAll().containsKey("template.title.0");
        assert !prefs.getAll().containsKey("template.2")&&!prefs.getAll().containsKey("template.title.2");
        rejects(prefs,IllegalArgumentException.class,()->store.put(2,"Gone","stale"));
        rejects(prefs,IllegalArgumentException.class,()->store.put(-2,"Wrong","invalid"));
        store.put(1," \t\u3000"," New\ntext ");
        assert store.titles().equals(Arrays.asList("Next message","New text"));
        assert !prefs.getAll().containsKey("template.title.1");
        store.put(-1,null,"Another");
        store.delete(1);
        assert store.bodies().equals(Arrays.asList(other,"Another"));
        assert store.titles().equals(Arrays.asList("Next message","Another"));
        store.delete(1);
        store.delete(0);
        assert store.bodies().isEmpty()&&store.titles().isEmpty();
        assert prefs.getAll().size()==2&&prefs.getInt("templates.count",-1)==0;
        assert "private draft".equals(prefs.getString("draft.body",null));
    }

    private static void limits(){
        SharedPreferences prefs=new SharedPreferences();
        TemplateStore store=new TemplateStore(prefs);
        String title=fill(62)+"🚲",body=fill(3998)+"🚲";
        store.put(-1,title,body);
        assert store.bodies().get(0).equals(body)&&store.titles().get(0).equals(title);
        for(String invalid:new String[]{null,""," \t\r\n\u00a0",body+"!"}){
            rejects(prefs,IllegalArgumentException.class,()->store.put(0,"Overwrite",invalid));
        }
        rejects(prefs,IllegalArgumentException.class,()->store.put(-1,title+"!","Too long"));
        store.put(-1,"",fill(63)+"🚲");
        assert store.titles().get(1).equals(fill(63)):"Preview split a surrogate pair";
        for(int i=2;i<30;i++)store.put(-1,"Title "+i,"Body "+i);
        rejects(prefs,IllegalStateException.class,()->store.put(-1,"Extra","Overflow"));
        store.put(29,"Edited","Changed");
        store.delete(15);
        assert store.bodies().get(28).equals("Changed")&&store.titles().get(28).equals("Edited");
        assert !prefs.getAll().containsKey("template.29")&&!prefs.getAll().containsKey("template.title.29");
        store.put(-1,"","Final");
        assert store.bodies().size()==30&&store.titles().get(29).equals("Final");
    }

    private static void preserveLegacyOutliers(){
        SharedPreferences prefs=new SharedPreferences();
        String longBody=fill(4001);
        prefs.edit().putInt("templates.count",3).putString("template.0","First")
             .putString("template.1",longBody).putString("template.2","   ").apply();
        TemplateStore store=new TemplateStore(prefs);
        store.delete(0);
        assert store.bodies().equals(Arrays.asList(longBody,"   "));
        assert store.titles().equals(Arrays.asList(fill(64),"Template 2"));
    }

    public static void main(String[] args){
        legacyAndCrud();
        preserveLegacyOutliers();
        limits();
        System.out.println("PASS template migration, CRUD, stale keys and indices, Unicode and capacity");
    }
}
