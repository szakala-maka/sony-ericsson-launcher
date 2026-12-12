package dev.k770.nativeui.writing;

import android.content.SharedPreferences;
import android.graphics.Canvas;
import dev.k770.nativeui.*;
import java.io.IOException;
import java.util.*;
import static dev.k770.nativeui.SonyApp.*;

/** A composition belongs to a single editor. Only explicit My words edits add vocabulary. */
public final class WritingSession {
    private static final String[] TAG={"en","tr","ru","ar","uk"};
    private static final String[] FLAGS={"dictionary","next","suggestions"};
    private static final int[] LABEL={1951,1949,1957,1966,1987};
    private enum Panel { CLOSED, OPTIONS, LANGUAGE, SWITCH, WORDS, EDIT, ACTIONS, DELETE, INFO, INVALID }
    private final SonyUi ui;
    private final SonyEditor editor,spell=new SonyEditor();
    private final SharedPreferences prefs;
    private final WritingPanel view;
    private final List<String> words=new ArrayList<>();
    private final List<Integer> modes=new ArrayList<>();
    private Panel panel=Panel.CLOSED;
    private int row,mode,flag,word,option;
    private boolean fromOptions;
    private volatile WordIndex index;
    private int indexed=-1;
    private volatile int generation;
    private String digits="",original="",held="";
    private List<String> choices=Collections.emptyList();
    private int start,pick;
    private boolean following,acceptedDigit;
    private Locale locale;

    public WritingSession(SonyUi ui,SonyEditor editor){
        this.ui=ui;this.editor=editor;prefs=WritingSettings.prefs(ui.activity);
        view=new WritingPanel(ui);spell.maximum=32;spell.sentenceCase=true;
    }
    public void reset(){
        finish();panel=Panel.CLOSED;held="";
        modes.clear();
        int mask=WritingSettings.allowed(prefs);
        for(int i=0;i<7;i++)if((mask&(1<<i))!=0)modes.add(i);
        bind(WritingSettings.active(prefs));
    }
    private void bind(int selected){
        mode=selected;
        SonyEditor.Alphabet keys=(digit,upper)->KeypadLetters.group(selected,digit,upper);
        editor.alphabet(mode,keys);spell.alphabet(mode,keys);
        words.clear();
        String saved=prefs.getString("words"+mode,"");
        if(!saved.isEmpty())Collections.addAll(words,saved.split("\n"));
        locale=mode<5?Locale.forLanguageTag(TAG[mode]):Locale.ROOT;
        if(predicting())load();
    }
    private boolean enabled(int f){return prefs.getBoolean(FLAGS[f],f==2);}
    private boolean predicting(){return mode<5&&enabled(0);}
    private void load(){
        if(indexed==mode)return;
        final int request=++generation,language=mode;
        try{index=WordIndex.build(null,language);}catch(IOException impossible){throw new IllegalStateException(impossible);}
        indexed=mode;
        new Thread(()->{
            try{
                OriginalLanguage source=language==0?ui.artwork.resources.language():
                        SonyLanguagePack.load(ui.activity.getAssets(),TAG[language]);
                WordIndex full=WordIndex.build(source,language);
                ui.activity.runOnUiThread(()->{if(generation==request)index=full;});
            }catch(IOException ignored){/* Starter list remains usable on a damaged language file. */}
        },"SonyWords").start();
    }
    public boolean standard(){return mode==5;}
    public void options(){finish();editor.commit();option=row=0;panel=Panel.OPTIONS;}
    private void languages(boolean nested){
        finish();editor.commit();fromOptions=nested;panel=Panel.LANGUAGE;row=modes.indexOf(mode);
    }
    private void finish(){digits="";choices=Collections.emptyList();pick=0;following=false;}
    private void showChoice(boolean complete){
        // Evaluate sentence case at the start of the replaced range, even when cycling.
        int end=editor.cursor;
        String value=editor.capitalizeAt(choices.get(pick),locale,start);
        if(!complete&&value.length()>digits.length())value=value.substring(0,digits.length());
        if(value.length()+editor.text.length()-(end-start)<=editor.maximum)
            editor.replaceRange(start,end,value);
    }
    private void predict(String keys){
        if(keys.isEmpty()){editor.replaceRange(start,editor.cursor,"");finish();return;}
        if(editor.text.length()-editor.cursor+start+keys.length()>editor.maximum)return;
        List<String> results=index.candidates(keys,words,32);
        if(results.isEmpty()){
            // Preserve the typed prefix for unknown words and allow further keys.
            StringBuilder fallback=new StringBuilder();
            for(int i=0;i<keys.length();i++)fallback.append(KeypadLetters.group(mode,keys.charAt(i)-'0',false).charAt(0));
            results=Collections.singletonList(fallback.toString());
        }
        digits=keys;pick=0;choices=results;showChoice(false);
    }
    public void afterSeparator(){
        if(!predicting()||!enabled(1)||editor.cursor<2||editor.text.charAt(editor.cursor-1)!=' ')return;
        int p=editor.cursor-1;
        while(p>0&&Character.isLetter(editor.text.charAt(p-1)))p--;
        choices=index.following(editor.text.substring(p,editor.cursor-1));
        following=!choices.isEmpty();start=editor.cursor;pick=0;
    }
    public boolean key(int key,int unicode,int repeat){
        if(panel!=Panel.CLOSED){panelKey(key,unicode,repeat);return true;}
        if(key==18&&unicode=='#'&&repeat>0){languages(false);return true;}
        if(key==17&&unicode=='*'){finish();if(repeat==0)editor.cycleCase();return true;}
        if(!predicting())return false;
        if(repeat==0){held="";acceptedDigit=false;}
        if(!choices.isEmpty()){
            if(key==UP||key==DOWN){
                pick=Math.floorMod(pick+(key==UP?-1:1),choices.size());
                if(!following)showChoice(false);
                return true;
            }
            if(key==SELECT){
                if(repeat==0){showChoice(true);finish();}
                return true;
            }
            if(key==BACK){finish();return true;}
            if(following)finish();
            else if(key==CLEAR){predict(digits.substring(0,digits.length()-1));return true;}
        }
        if(unicode>='2'&&unicode<='9'){
            if(repeat>0){
                if(held.isEmpty()){
                    if(acceptedDigit&&!digits.isEmpty())predict(digits.substring(0,digits.length()-1));
                    finish();held=String.valueOf((char)unicode);editor.insertText(held);
                }
            }else{
                if(digits.isEmpty())start=editor.cursor;
                if(digits.length()==32){finish();start=editor.cursor;}
                int length=digits.length();predict(digits+(char)unicode);
                acceptedDigit=digits.length()>length;
            }
            return true;
        }
        finish();return false;
    }

    private void returnToOptions(){panel=Panel.OPTIONS;row=option;}
    private void editWord(int index){
        word=index;original=index==0?"":words.get(index-1);
        spell.set(original);spell.resetCase();panel=Panel.EDIT;
    }
    private void saveWords(){
        prefs.edit().putString("words"+mode,android.text.TextUtils.join("\n",words)).apply();
        row=Math.min(words.size(),word);panel=Panel.WORDS;
    }
    private boolean valid(String value){
        if(value.isEmpty()||word==0&&words.size()>=512)return false;
        for(int i=0;i<value.length();i++)if(!Character.isLetter(value.charAt(i)))return false;
        String sig=KeypadLetters.signature(mode,value);
        return sig.matches("[2-9]+")&&(!words.contains(value)||value.equals(original));
    }
    private int count(){
        switch(panel){
            case OPTIONS:return LABEL.length;
            case LANGUAGE:return modes.size();
            case WORDS:return words.size()+1;
            default:return 2;
        }
    }
    private void panelKey(int key,int unicode,int repeat){
        boolean back=key==BACK||key==RSK||key==END;
        boolean select=key==LSK||key==SELECT;
        if(panel==Panel.OPTIONS&&key==RSK){panel=Panel.INFO;return;}
        if(panel==Panel.INFO){if(repeat==0)panel=Panel.OPTIONS;return;}
        if(panel==Panel.INVALID){if(repeat==0)panel=Panel.EDIT;return;}
        if(panel==Panel.EDIT){
            if(back){panel=Panel.WORDS;row=word;}
            else if(select&&repeat==0){
                String value=spell.text.toLowerCase(locale);
                if(!valid(value)){panel=Panel.INVALID;return;}
                if(word==0){words.add(0,value);word=1;}else words.set(word-1,value);
                saveWords();
            }else if(key==17&&unicode=='*'){if(repeat==0)spell.cycleCase();}
            else spell.key(key,unicode,repeat);
            return;
        }
        if(key==UP||key==DOWN){row=Math.floorMod(row+(key==UP?-1:1),count());return;}
        if(repeat!=0)return;
        if(back){
            if(panel==Panel.OPTIONS||panel==Panel.LANGUAGE&&!fromOptions)panel=Panel.CLOSED;
            else if(panel==Panel.ACTIONS||panel==Panel.DELETE){panel=Panel.WORDS;row=word;}
            else returnToOptions();
        }else if(select)switch(panel){
            case OPTIONS:
                option=row;
                if(row==0)languages(true);
                else if(mode>=5)languages(true);
                else if(row==2){panel=Panel.WORDS;row=0;}
                else {flag=row==1?0:row-2;panel=Panel.SWITCH;row=enabled(flag)?0:1;}
                break;
            case LANGUAGE:
                bind(modes.get(row));prefs.edit().putInt("active",mode).apply();panel=Panel.CLOSED;break;
            case SWITCH:
                prefs.edit().putBoolean(FLAGS[flag],row==0).apply();
                if(predicting())load();
                panel=Panel.CLOSED;break;
            case WORDS:
                if(row==0)editWord(0);
                else{word=row;row=0;panel=Panel.ACTIONS;}
                break;
            case ACTIONS:
                if(row==0)editWord(word);else{row=1;panel=Panel.DELETE;}
                break;
            case DELETE:
                if(row==0){words.remove(word-1);saveWords();}
                else{row=word;panel=Panel.WORDS;}
                break;
            default:break;
        }
    }
    private String slot(int id)throws IOException{return ui.artwork.language.slot(id);}
    public void draw(Canvas c,boolean small)throws IOException{
        if(predicting())c.drawBitmap(ui.artwork.icon(60322),small?159:169,small?76:32,null);
        if(panel==Panel.CLOSED){
            if(!choices.isEmpty()&&(following||enabled(2)||pick!=0))view.candidates(c,choices,pick,small,editor,locale,start);
            return;
        }
        List<String> rows=new ArrayList<>();
        String title=slot(1990);int radio=-1;
        switch(panel){
            case OPTIONS:for(int id:LABEL)rows.add(slot(id));break;
            case LANGUAGE:
                title=slot(1951);radio=modes.indexOf(mode);
                for(int m:modes)rows.add(WritingSettings.name(ui,m));break;
            case SWITCH:
                title=slot(LABEL[option]);radio=enabled(flag)?0:1;
                rows.add(slot(2244));rows.add(slot(2242));break;
            case WORDS:title=slot(1957);rows.add(slot(1934));rows.addAll(words);break;
            case ACTIONS:title=words.get(word-1);rows.add(ui.text("Edit"));rows.add(ui.text("Delete"));break;
            case DELETE:title=ui.text("Delete")+"?";rows.add(ui.text("Yes"));rows.add(ui.text("No"));break;
            case EDIT:ui.background(c);ui.smallEditor(c,slot(1934),null,spell,ui.text("Save"),ui.text("Cancel"),60188);return;
            case INFO:
                String[] tips={"Hold # to switch between languages marked in Settings.",
                    "Press 2 to 9 once per letter. Use Up or Down to choose and centre to accept. Local suggestions use Sony menu words.",
                    "Save, edit or remove your own words for this language.",
                    "After a space, offer words that follow the previous word in the phone language files.",
                    "Show or hide word choices as you type. Up and Down still cycle alternatives."};
                ui.message(c,slot(LABEL[row]),tips[row],0,ui.text("OK"),"");return;
            case INVALID:ui.message(c,slot(1934),"Enter a new word using letters on keys 2 to 9. Limit 512 words.",0,ui.text("OK"),"");return;
            default:return;
        }
        view.menu(c,title,rows,row,radio,panel==Panel.OPTIONS);
    }
}
