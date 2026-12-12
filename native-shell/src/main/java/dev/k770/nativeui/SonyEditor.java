package dev.k770.nativeui;

import android.os.Bundle;
import android.os.SystemClock;

/** Physical alphabet input and phone-style multi-tap; no software keypad. */
public final class SonyEditor {
    public String text="";
    public int cursor;
    public boolean numeric;
    /** Opt-in original English multi-tap profile; generic/adaptation fields retain literal input. */
    public boolean sentenceCase,hashSeparators;
    public int maximum=4000;
    private long lastTime;
    private char lastKey;
    private char heldKey;
    private int tap=-1,lastPosition=-1;
    private int[] lineStarts,lineEnds;
    private int preferredColumn=-1;
    private int affinityLine=-1;
    private int viewport;
    private static final String[] GROUPS={" 0",".,?!'\"-1","abc2","def3","ghi4","jkl5","mno6","pqrs7","tuv8","wxyz9"};
    /** Optional firmware table for text fields. Service numbers and passwords opt out. */
    public interface Alphabet {String group(int digit,boolean upper);}
    private Alphabet alphabet;
    private int writingMode=-1;
    public void alphabet(int mode,Alphabet value){
        if(writingMode!=mode){commit();caseMode=0;}
        writingMode=mode;alphabet=value;
    }
    public void replaceRange(int start,int end,String replacement){
        if(start<0||end<start||end>text.length()||boundary(start)!=start||boundary(end)!=end
                ||replacement.length()+text.length()-(end-start)>maximum)throw new IllegalArgumentException("Invalid range");
        commit();text=text.substring(0,start)+replacement+text.substring(end);cursor=start+replacement.length();changed();
    }
    public String capitalize(String word,java.util.Locale locale){
        return capitalizeAt(word,locale,cursor);
    }
    public String capitalizeAt(String word,java.util.Locale locale,int position){
        if(word.isEmpty())return word;
        if(caseMode==1)return word.toUpperCase(locale);
        return sentenceCase&&(caseMode==3||caseMode==0&&uppercaseAt(boundary(position)))?word.substring(0,1).toUpperCase(locale)+word.substring(1):word;
    }
    public SonyEditor(){}
    public SonyEditor(String value,boolean numeric){set(value);this.numeric=numeric;}
    public void set(String value){text=value==null?"":value;cursor=text.length();changed();commit();}
    public void commit(){lastKey=0;heldKey=0;tap=-1;lastPosition=-1;}
    /** Literal palette insertion, including original newline/paragraph separators. */
    public boolean insertText(String value){
        if(value==null)return false;cursor=boundary(cursor);commit();if(text.length()+value.length()>maximum)return false;
        for(int p=0;p<value.length();p++){char ch=value.charAt(p);if(Character.isHighSurrogate(ch)){if(p+1>=value.length()||!Character.isLowSurrogate(value.charAt(++p)))return false;}else if(Character.isLowSurrogate(ch))return false;}
        insert(value);return true;
    }
    public boolean key(int key,int unicode,int repeat){
        cursor=boundary(cursor);
        if(key==SonyApp.CLEAR){commit();if(cursor>0){int start=text.offsetByCodePoints(cursor,-1);text=text.substring(0,start)+text.substring(cursor);cursor=start;changed();}return true;}
        if(key==SonyApp.LEFT){commit();preferredColumn=-1;affinityLine=-1;if(cursor>0)cursor=text.offsetByCodePoints(cursor,-1);return true;}
        if(key==SonyApp.RIGHT){commit();preferredColumn=-1;affinityLine=-1;if(cursor<text.length())cursor=text.offsetByCodePoints(cursor,1);return true;}
        if(key==SonyApp.UP||key==SonyApp.DOWN){commit();moveLine(key==SonyApp.UP?-1:1);return true;}
        // Android KEYCODE_POUND: the original English separator group starts with SPACE.
        boolean separator=!numeric&&hashSeparators&&key==18&&unicode=='#';
        if(separator&&repeat>0)return true;
        if(unicode<32||unicode>Character.MAX_CODE_POINT||unicode>=0xd800&&unicode<=0xdfff)return false;
        char ch=(char)unicode;long now=SystemClock.uptimeMillis();
        if(!numeric&&writingMode==6&&unicode>='0'&&unicode<='9'){
            if(repeat==0)insertText(String.valueOf(ch));
            return true;
        }
        if(!numeric&&unicode>='0'&&unicode<='9'&&repeat>0){
            if(heldKey==ch)return true;
            if(lastKey==ch&&lastPosition==cursor-1&&tap>=0){text=text.substring(0,lastPosition)+ch+text.substring(cursor);changed();}
            else if(text.length()<maximum)insert(String.valueOf(ch));
            commit();heldKey=ch;return true;
        }
        if(!numeric&&(unicode>='0'&&unicode<='9'||separator)&&repeat==0){
            heldKey=0;
            String group=separator?(writingMode==5?" \n\u2029#*":" \n\u2029"):GROUPS[ch-'0'];
            boolean continuing=lastKey==ch&&now-lastTime<900&&lastPosition==cursor-1&&tap>=0;
            boolean upper=sentenceCase&&(caseMode==1||caseMode==3||caseMode==0&&
                    (continuing?Character.isUpperCase(text.charAt(lastPosition))||uppercaseAt(lastPosition):uppercaseAt(cursor)));
            if(!separator&&alphabet!=null)group=alphabet.group(ch-'0',upper);
            else if(upper)group=group.toUpperCase(java.util.Locale.ROOT);
            if(lastKey==ch&&now-lastTime<900&&lastPosition==cursor-1&&tap>=0){tap=(tap+1)%group.length();text=text.substring(0,lastPosition)+group.charAt(tap)+text.substring(cursor);changed();}
            else{if(text.length()>=maximum)return true;tap=0;lastPosition=cursor;insert(String.valueOf(group.charAt(0)));}
            if(caseMode==3&&!separator)caseMode=0;
            lastKey=ch;lastTime=now;return true;
        }
        commit();if(numeric&&(unicode>127||"0123456789+*#pPwW,;".indexOf(ch)<0))return false;
        if(text.length()+Character.charCount(unicode)<=maximum)insert(new String(Character.toChars(unicode)));return true;
    }
    private void insert(String value){text=text.substring(0,cursor)+value+text.substring(cursor);cursor+=value.length();changed();}
    private void changed(){lineStarts=null;lineEnds=null;preferredColumn=-1;affinityLine=-1;}
    // SMS short-star switches between sentence case, upper and lower.
    private int caseMode;
    public void cycleCase(){
        commit();
        caseMode=caseMode==1?2:caseMode==2||caseMode==0&&!uppercaseNext()?3:1;
    }
    public void resetCase(){caseMode=0;}
    public int caseIcon(){return writingMode==6?60314:caseMode==1?60324:uppercaseNext()?60323:60318;}
    public boolean uppercaseNext(){return sentenceCase&&(caseMode==1||caseMode==3||caseMode==0&&uppercaseAt(boundary(cursor)));}

    private boolean uppercaseAt(int position){for(int i=position;i>0;){int cp=text.codePointBefore(i);i-=Character.charCount(cp);if(cp=='\n'||cp==0x2029)return true;if(Character.isWhitespace(cp))continue;return cp=='.'||cp=='!'||cp=='?';}return true;}
    private int boundary(int position){int p=Math.min(text.length(),Math.max(0,position));return p>0&&p<text.length()&&Character.isLowSurrogate(text.charAt(p))&&Character.isHighSurrogate(text.charAt(p-1))?p-1:p;}
    /** The renderer supplies actual wrapped rows; offsets retain every source character. */
    void visualLines(int[] starts,int[] ends){lineStarts=starts.clone();lineEnds=ends.clone();}
    private void hardLines(){
        java.util.List<Integer> starts=new java.util.ArrayList<>(),ends=new java.util.ArrayList<>();int start=0;
        for(int p=0;p<text.length();p++)if(text.charAt(p)=='\n'||text.charAt(p)=='\u2029'){starts.add(start);ends.add(p);start=p+1;}
        starts.add(start);ends.add(text.length());lineStarts=new int[starts.size()];lineEnds=new int[ends.size()];
        for(int i=0;i<starts.size();i++){lineStarts[i]=starts.get(i);lineEnds[i]=ends.get(i);}
    }
    int cursorLine(){if(lineStarts==null)hardLines();if(affinityLine>=0&&affinityLine<lineStarts.length&&cursor>=lineStarts[affinityLine]&&cursor<=lineEnds[affinityLine])return affinityLine;int row=0;while(row+1<lineStarts.length&&cursor>=lineStarts[row+1])row++;return row;}
    private void moveLine(int delta){
        int row=cursorLine();if(preferredColumn<0)preferredColumn=text.codePointCount(lineStarts[row],Math.min(cursor,lineEnds[row]));
        int target=Math.max(0,Math.min(lineStarts.length-1,row+delta));
        cursor=text.offsetByCodePoints(lineStarts[target],Math.min(preferredColumn,text.codePointCount(lineStarts[target],lineEnds[target])));
        affinityLine=target;
    }
    int visibleFirstLine(int rows){int row=cursorLine();viewport=Math.max(0,Math.min(viewport,Math.max(0,lineStarts.length-rows)));if(row<viewport)viewport=row;else if(row>=viewport+rows)viewport=row-rows+1;return viewport;}
    public Bundle save(){Bundle b=new Bundle();b.putString("text",text);b.putInt("cursor",cursor);b.putBoolean("numeric",numeric);b.putBoolean("sentenceCase",sentenceCase);b.putInt("caseMode",caseMode);b.putBoolean("hashSeparators",hashSeparators);b.putInt("maximum",maximum);b.putInt("viewport",viewport);return b;}
    public void restore(Bundle b){if(b==null)return;String value=b.getString("text","");text=value==null?"":value;cursor=boundary(b.getInt("cursor",text.length()));numeric=b.getBoolean("numeric");sentenceCase=b.getBoolean("sentenceCase",sentenceCase);caseMode=Math.min(3,Math.max(0,b.getInt("caseMode")));hashSeparators=b.getBoolean("hashSeparators",hashSeparators);maximum=Math.max(0,b.getInt("maximum",4000));viewport=Math.max(0,b.getInt("viewport",0));changed();commit();}
}
