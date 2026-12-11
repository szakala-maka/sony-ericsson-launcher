package dev.k770.nativeui;

import android.os.Bundle;
import android.os.SystemClock;

/** Physical alphabet input and phone-style multi-tap; no software keypad. */
public final class SonyEditor {
    public String text="";
    public int cursor;
    public boolean numeric;
    public int maximum=4000;
    private long lastTime;
    private char lastKey;
    private char heldKey;
    private int tap=-1,lastPosition=-1;
    private static final String[] GROUPS={" 0",".,?!'\"-1","abc2","def3","ghi4","jkl5","mno6","pqrs7","tuv8","wxyz9"};
    public SonyEditor(){}
    public SonyEditor(String value,boolean numeric){set(value);this.numeric=numeric;}
    public void set(String value){text=value==null?"":value;cursor=text.length();commit();}
    public void commit(){lastKey=0;heldKey=0;tap=-1;lastPosition=-1;}
    public boolean key(int key,int unicode,int repeat){
        if(key==SonyApp.CLEAR){commit();if(cursor>0){int start=text.offsetByCodePoints(cursor,-1);text=text.substring(0,start)+text.substring(cursor);cursor=start;}return true;}
        if(key==SonyApp.LEFT){commit();if(cursor>0)cursor=text.offsetByCodePoints(cursor,-1);return true;}
        if(key==SonyApp.RIGHT){commit();if(cursor<text.length())cursor=text.offsetByCodePoints(cursor,1);return true;}
        if(unicode<32||unicode>Character.MAX_CODE_POINT)return false;
        char ch=(char)unicode;long now=SystemClock.uptimeMillis();
        if(!numeric&&ch>='0'&&ch<='9'&&repeat>0){
            if(heldKey==ch)return true;
            if(lastKey==ch&&lastPosition==cursor-1&&tap>=0)text=text.substring(0,lastPosition)+ch+text.substring(cursor);
            else if(text.length()<maximum)insert(String.valueOf(ch));
            commit();heldKey=ch;return true;
        }
        if(!numeric&&ch>='0'&&ch<='9'&&repeat==0){
            heldKey=0;
            String group=GROUPS[ch-'0'];
            if(lastKey==ch&&now-lastTime<900&&lastPosition==cursor-1&&tap>=0){tap=(tap+1)%group.length();text=text.substring(0,lastPosition)+group.charAt(tap)+text.substring(cursor);}
            else{if(text.length()>=maximum)return true;tap=0;lastPosition=cursor;insert(String.valueOf(group.charAt(0)));}
            lastKey=ch;lastTime=now;return true;
        }
        commit();if(numeric&&"0123456789+*#pPwW,;".indexOf(ch)<0)return false;
        if(text.length()<maximum)insert(new String(Character.toChars(unicode)));return true;
    }
    private void insert(String value){text=text.substring(0,cursor)+value+text.substring(cursor);cursor+=value.length();}
    public Bundle save(){Bundle b=new Bundle();b.putString("text",text);b.putInt("cursor",cursor);b.putBoolean("numeric",numeric);b.putInt("maximum",maximum);return b;}
    public void restore(Bundle b){if(b==null)return;text=b.getString("text","");cursor=Math.min(text.length(),Math.max(0,b.getInt("cursor",text.length())));numeric=b.getBoolean("numeric");maximum=b.getInt("maximum",4000);commit();}
}
