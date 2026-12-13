package dev.k770.nativeui.messages;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** Keep legacy bodies in place. Only explicitly named templates need a title key. */
final class TemplateStore {
    private static final String COUNT="templates.count", BODY="template.", TITLE="template.title.";
    private static final int LIMIT=30, MAX_TITLE=64, MAX_BODY=4000;
    private final SharedPreferences preferences;

    TemplateStore(SharedPreferences preferences){this.preferences=preferences;}

    private int size(){return Math.max(0,Math.min(LIMIT,preferences.getInt(COUNT,0)));}
    private String body(int index){return preferences.getString(BODY+index,"");}

    List<String> bodies(){
        int count=size();
        List<String> result=new ArrayList<>(count);
        for(int i=0;i<count;i++)result.add(body(i));
        return result;
    }

    List<String> titles(){
        int count=size();
        List<String> result=new ArrayList<>(count);
        for(int i=0;i<count;i++){
            String title=preferences.getString(TITLE+i,"");
            if(title.isEmpty())title=label(body(i));
            result.add(title.isEmpty()?"Template "+(i+1):title);
        }
        return result;
    }

    // Single-line preview, bounded like SonyEditor without splitting a surrogate pair.
    private static String label(String text){
        StringBuilder out=new StringBuilder();
        boolean space=false;
        for(int i=0;i<text.length();){
            int cp=text.codePointAt(i);
            i+=Character.charCount(cp);
            if(Character.isWhitespace(cp)||Character.isSpaceChar(cp)){
                space=out.length()>0;
                continue;
            }
            if(out.length()+(space?1:0)+Character.charCount(cp)>MAX_TITLE)break;
            if(space)out.append(' ');
            out.appendCodePoint(cp);
            space=false;
        }
        return out.toString();
    }

    void put(int index,String title,String body){
        int count=size();
        if(index==-1){
            if(count==LIMIT)throw new IllegalStateException("30 templates maximum");
            index=count++;
        }else if(index<0||index>=count){
            throw new IllegalArgumentException("Template no longer available.");
        }
        if(body==null||label(body).isEmpty())throw new IllegalArgumentException("Enter template text.");
        if(body.length()>MAX_BODY)throw new IllegalArgumentException("Template text exceeds 4000 characters.");
        if(title==null)title="";
        if(title.length()>MAX_TITLE)throw new IllegalArgumentException("Template title exceeds 64 characters.");
        String name=label(title);
        SharedPreferences.Editor edit=preferences.edit().putString(BODY+index,body);
        if(name.isEmpty())edit.remove(TITLE+index);
        else edit.putString(TITLE+index,name);
        finish(edit,count);
    }

    void delete(int index){
        int count=size();
        if(index<0||index>=count)return;
        SharedPreferences.Editor edit=preferences.edit();
        for(int i=index;i<count-1;i++){
            edit.putString(BODY+i,body(i+1));
            // SharedPreferences treats a null string as removal.
            edit.putString(TITLE+i,preferences.getString(TITLE+(i+1),null));
        }
        finish(edit,count-1);
    }

    private void finish(SharedPreferences.Editor edit,int count){
        // Legacy deletes left old messages past the end of the list.
        for(int i=count;i<LIMIT;i++)edit.remove(BODY+i).remove(TITLE+i);
        edit.putInt(COUNT,count).apply();
    }
}
