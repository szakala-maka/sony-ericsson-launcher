package dev.k770.nativeui.musicdj;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Native original four-lane MusicDJ surface; original pattern banks, never generated motifs. */
public final class SonyMusicDjApp implements SonyApp {
    public static final int IMPORT_REQUEST=7741,EXPORT_REQUEST=7742;
    private final SonyUi ui;
    private final Paint pixels=new Paint();
    private final SonyEditor editor=new SonyEditor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-musicdj-files");t.setDaemon(true);return t;});
    private OriginalMusicPatterns patterns;
    private MusicStore store;
    private MusicComposition composition=new MusicComposition(),saved=new MusicComposition();
    private String name="",screen="composer",notice="",noticeReturn="composer",pending="",nameReturn="composer";
    private int lane,column,firstColumn,picker,option,selected,clipboard,clipboardLane=-1,epoch;
    private boolean destroyed,visible,loading,insertion;
    private List<String> files=new ArrayList<>();
    private byte[] exportBytes;
    private MediaPlayer player;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private int playEpoch;
    private File playingFile;

    public SonyMusicDjApp(SonyUi ui){this.ui=ui;pixels.setFilterBitmap(false);pixels.setDither(false);pixels.setAntiAlias(false);}
    @Override public String appId(){return "musicdj";}
    @Override public boolean open(String id,Bundle arguments){
        if(destroyed||!"MidiComposer".equals(id))return false;visible=true;
        final String uri=arguments==null?null:arguments.getString("uri");
        initialize(()->{if(uri!=null)importUri(Uri.parse(uri));});return true;
    }
    private interface Job<T>{T run()throws Exception;}
    private interface Done<T>{void accept(T result)throws Exception;}
    private <T> void run(Job<T> job,Done<T> done,String failureReturn){
        if(destroyed)return;int token=++epoch;loading=true;ui.invalidate();
        worker.execute(()->{T result=null;Exception error=null;try{result=job.run();}catch(Exception ex){error=ex;}final T value=result;final Exception failure=error;
            main.post(()->{if(destroyed||epoch!=token){if(value instanceof File)((File)value).delete();return;}loading=false;try{if(failure!=null)throw failure;done.accept(value);}catch(Exception ex){message(errorText(ex),failureReturn);}ui.invalidate();});});
    }
    private String errorText(Exception ex){if(ex instanceof java.nio.file.FileAlreadyExistsException)return t("Name already exists");if(ex instanceof IllegalArgumentException)return ex.getMessage();return "Unable to read or save melody. "+(ex.getMessage()==null?"":ex.getMessage());}
    private void initialize(Runnable ready){
        if(patterns!=null&&store!=null){ready.run();return;}
        run(()->{OriginalMusicPatterns p=new OriginalMusicPatterns(path->ui.activity.getAssets().open(path));MusicStore s=new MusicStore(new File(ui.activity.getFilesDir(),"musicdj"));return new Object[]{p,s};},r->{patterns=(OriginalMusicPatterns)r[0];store=(MusicStore)r[1];ready.run();},"composer");
    }
    private String t(String text){try{return ui.text(text);}catch(IOException missing){return text;}}
    private String title(){try{return ui.label("MENU_SUBPROJECT_MIDI_COMPOSER_TXT");}catch(IOException missing){return "MusicDJ\u2122";}}
    private boolean dirty(){return !composition.equals(saved);}
    private void message(String body,String back){notice=body;noticeReturn=back;screen="notice";}
    private void editName(){nameReturn=screen.equals("confirm")?"confirm":"composer";editor.maximum=80;editor.numeric=false;editor.sentenceCase=false;editor.hashSeparators=true;editor.set(name.isEmpty()?t("My melody"):name);screen="name";}
    private List<String> options(){List<String> r=new ArrayList<>();if(!composition.empty()){r.add("Play");r.add("Send");if(dirty())r.add("Save melody");}r.add("Open melody");if(!composition.empty())r.add("New melody");if(!insertion&&composition.get(lane,column)!=0)r.add("Delete block");r.add("Set tempo");return r;}
    private List<String> translated(List<String> strings){List<String> result=new ArrayList<>();for(String s:strings)result.add(t(s));return result;}
    private void icon(Canvas c,int id,float x,float y)throws IOException{c.drawBitmap(ui.artwork.icon(id),x,y,pixels);}
    private void fill(Canvas c,int color,float x,float y,float right,float bottom){pixels.setColor(color);c.drawRect(x,y,right,bottom,pixels);}
    @Override public void draw(Canvas c)throws IOException{
        if(loading){composer(c);ui.message(c,title(),t("Please wait"),0,"","");return;}
        if(screen.equals("name")){ui.emailFieldEditor(c,t("Name:"),editor,t("OK"),t("More"),false);return;}
        if(screen.equals("tempo")){ui.smallEditor(c,t("Set tempo"),"(50 - 200 BPM):",editor,t("OK"),t("More"),60209);return;}
        if(screen.equals("files")){List<String> rows=new ArrayList<>();rows.add("MusicDJ demo");rows.addAll(files);rows.add("Open from device");ui.list(c,t("Music"),rows,selected,t("Select"),t("Play"));return;}
        if(screen.equals("notice")){ui.message(c,title(),notice,0,t("OK"),t("Back"));return;}
        composer(c);
        if(screen.equals("picker"))drawPicker(c);
        else if(screen.equals("more"))drawMore(c);
        else if(screen.equals("confirm")){iconPopup(c);ui.centered(c,t("Save melody?"),166,25,ui.artwork.color("Popup_text"));ui.softkeys(c,t("Yes"),t("No"));}
        else if(screen.equals("overwrite")){iconPopup(c);ui.centered(c,t("Replace existing file?"),145,20,ui.artwork.color("Popup_text"));ui.centered(c,editor.text,175,20,ui.artwork.color("Popup_text"));ui.softkeys(c,t("Yes"),t("No"));}
        else if(screen.equals("playing")){ui.softkeys(c,t("Stop"),t("Back"));}
    }
    private void composer(Canvas c)throws IOException{
        ui.title(c,title());fill(c,Color.BLACK,0,64,240,290);icon(c,60547,0,64);icon(c,60557,50,98);
        int[] instruments={60554,60552,60553,60551};int[] blocks={60548,60558,60540,60537};
        for(int t=0;t<4;t++)icon(c,instruments[t],0,98+42*t);
        for(int col=0;col<6;col++)drawNumber(c,firstColumn+col+1,53+col*30,74);
        int clip=c.save();c.clipRect(50,98,240,290);
        for(int row=0;row<4;row++)for(int col=firstColumn;col<Math.min(firstColumn+7,composition.length(row));col++){
            int code=composition.get(row,col);if(code!=0){int x=53+(col-firstColumn)*30,y=104+row*42;icon(c,blocks[(code-1)/8],x,y);drawNumber(c,code,x,108+row*42);}}
        if(insertion)icon(c,60555,53+(column-firstColumn)*30,98+lane*42);
        else icon(c,60544,53+(column-firstColumn)*30,101+lane*42);
        c.restoreToCount(clip);ui.softkeys(c,t(insertion?"Paste":composition.get(lane,column)==0?"Insert":"Copy"),t("More"));
    }
    private void drawNumber(Canvas c,int value,int x,int y)throws IOException{String digits=Integer.toString(value);for(int i=0;i<digits.length();i++)icon(c,60527+digits.charAt(i)-'0',x+(30-digits.length()*10)/2+i*10,y);}
    private void iconPopup(Canvas c)throws IOException{c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,pixels);}
    private void drawPicker(Canvas c)throws IOException{
        // Measured original 240x320 picker: section headings are unselectable;
        // style choices have their actual section dot, not invented instruments.
        iconPopup(c);fill(c,0xffa49db4,20,50,217,81);int[] small={60545,60518,60543,60517};icon(c,small[lane],17,50);ui.centered(c,t(MusicComposition.TRACK_NAMES[lane]),69,22,ui.artwork.color("Popup_title_text"));
        int visual=picker/8*9+1+picker%8,first=Math.max(0,visual-5);int[] dots={60550,60560,60542,60539};int save=c.save();c.clipRect(15,86,217,275);
        for(int i=first;i<Math.min(36,first+6);i++){int y=86+(i-first)*31,section=i/9,style=i%9-1;
            if(style<0){icon(c,new int[]{60549,60559,60541,60538}[section],27,y+4);ui.text(c,t(MusicComposition.SECTIONS[section]),74,y+24,25,ui.artwork.color("Popup_text"));}
            else{if(i==visual)fill(c,0xff52445a,27,y,203,y+33);icon(c,dots[section],18,y+4);ui.text(c,t(MusicComposition.STYLES[style]),53,y+24,25,ui.artwork.color(i==visual?"Popup_highlight_text":"Popup_text"));}}
        c.restoreToCount(save);
        fill(c,0xffc7c3d6,217,82,224,274);fill(c,0xffa49db4,218,82+picker*160/32,223,105+picker*160/32);ui.softkeys(c,t("Select"),"");
    }
    private void drawMore(Canvas c)throws IOException{
        List<String> rows=translated(options());option=Math.max(0,Math.min(option,rows.size()-1));int visible=Math.min(6,rows.size()),top=290-visible*31-9;
        // The MusicDJ panel is bottom anchored; its two-row empty form starts y219.
        fill(c,ui.artwork.color("Morelist_frame"),28,top,240,290);fill(c,ui.artwork.color("Morelist"),29,top+1,239,290);int first=Math.max(0,option-visible+1);
        for(int i=first;i<Math.min(rows.size(),first+visible);i++){int y=top+7+(i-first)*31;if(i==option)c.drawBitmap(ui.artwork.themeImage("Morelist_highlight_image"),null,new Rect(41,y,217,y+33),pixels);ui.text(c,rows.get(i),33,y+24,25,ui.artwork.color(i==option?"Morelist_highlight_text":"Morelist_text"));}ui.softkeys(c,t("Select"),"");
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed)return true;
        if(repeat>0&&(key==SELECT||key==LSK||key==RSK||key==BACK||key==END||key==MENU||key==CLEAR&&!screen.equals("name")&&!screen.equals("tempo")))return true;
        if(key==END){epoch++;loading=false;stop();request("exit");ui.invalidate();return true;}
        if(screen.equals("playing")&&(key==SELECT||key==LSK||key==RSK||key==BACK)){epoch++;loading=false;stop();screen="composer";ui.invalidate();return true;}
        if(loading)return true;
        try{
            if(screen.equals("notice")){if(key==SELECT||key==LSK||key==RSK||key==BACK)screen=noticeReturn;}
            else if(screen.equals("playing")){if(key==SELECT||key==LSK||key==RSK||key==BACK){stop();screen="composer";}}
            else if(screen.equals("composer")){
                if(key==UP)lane=(lane+3)%4;else if(key==DOWN)lane=(lane+1)%4;else if(key==LEFT)column=Math.max(0,column-1);else if(key==RIGHT)column=Math.min(MusicComposition.MAX_COLUMNS-1,column+1);
                else if(key==BACK){if(insertion){insertion=false;}else request("exit");}
                else if(key==CLEAR){if(insertion){insertion=false;clipboard=0;clipboardLane=-1;}else composition.delete(lane,column);}
                else if(key==RSK||key==MENU){option=0;screen="more";}
                else if(key==SELECT||key==LSK){if(insertion){if(clipboardLane!=lane)message("Select the "+t(MusicComposition.TRACK_NAMES[clipboardLane])+" track to paste this block.","composer");else composition.insert(lane,column,clipboard);}else if(composition.get(lane,column)!=0){clipboard=composition.get(lane,column);clipboardLane=lane;insertion=true;}else{picker=0;screen="picker";}}
                if(column<firstColumn)firstColumn=column;if(column>=firstColumn+6)firstColumn=column-5;
            }
            else if(screen.equals("picker")){
                if(key==UP)picker=(picker+31)%32;else if(key==DOWN)picker=(picker+1)%32;
                else if(key==BACK)screen="composer";
                else if(key==SELECT||key==LSK){composition.place(lane,column,picker+1);screen="composer";}
            }
            else if(screen.equals("more")){
                if(key==UP)option=(option+options().size()-1)%options().size();else if(key==DOWN)option=(option+1)%options().size();else if(key==BACK||key==RSK)screen="composer";else if(key==SELECT||key==LSK)choose(options().get(option));
            }
            else if(screen.equals("name")){
                if(key==BACK){screen=nameReturn;editor.commit();}else if(key==LSK||key==SELECT){editor.commit();MusicStore.validateName(editor.text);if(name.equals(editor.text))saveMelody(true);else if(store.exists(editor.text))screen="overwrite";else saveMelody(false);}else if(key!=RSK)editor.key(key,unicode,repeat);
            }
            else if(screen.equals("tempo")){
                if(key==BACK)screen="composer";else if(key==SELECT||key==LSK){try{composition.tempo(Integer.parseInt(editor.text));screen="composer";}catch(NumberFormatException ex){message("(50 - 200 BPM):","tempo");}}else if(key!=RSK)editor.key(key,unicode,repeat);
            }
            else if(screen.equals("confirm")){if(key==LSK||key==SELECT)editName();else if(key==RSK){if(pending.equals("exit")){composition=new MusicComposition();saved=composition.copy();name="";lane=column=firstColumn=0;insertion=false;clipboard=0;clipboardLane=-1;}finishPending();}else if(key==BACK){pending="";screen="composer";}}
            else if(screen.equals("overwrite")){if(key==LSK||key==SELECT)saveMelody(true);else if(key==RSK||key==BACK)screen="name";}
            else if(screen.equals("files")){
                if(key==UP)selected=Math.max(0,selected-1);else if(key==DOWN)selected=Math.min(files.size()+1,selected+1);else if(key==BACK)screen="composer";
                else if(key==LSK||key==SELECT){if(selected==files.size()+1)importPicker();else openSelected(false);}else if(key==RSK&&selected<=files.size())openSelected(true);
            }
        }catch(Exception ex){message(errorText(ex),screen.equals("tempo")?"tempo":"composer");}
        ui.invalidate();return true;
    }
    private void choose(String action){screen="composer";switch(action){case "Play":play(composition.copy());break;case "Send":exportPicker();break;case "Save melody":pending="";editName();break;case "Open melody":request("open");break;case "New melody":request("new");break;case "Delete block":composition.delete(lane,column);break;case "Set tempo":editor.numeric=true;editor.maximum=3;editor.set(Integer.toString(composition.tempo()));screen="tempo";break;default:break;}}
    private void request(String action){stop();pending=action;if(dirty()){screen="confirm";}else finishPending();}
    private void finishPending(){String action=pending;pending="";if(action.equals("exit")){visible=false;ui.exit();}else if(action.equals("new")){composition=new MusicComposition();saved=composition.copy();name="";lane=column=firstColumn=0;clipboard=0;clipboardLane=-1;insertion=false;screen="composer";}else if(action.equals("open")){run(()->store.list(),r->{files=r;selected=0;screen="files";},"composer");}else screen="composer";}
    private void saveMelody(boolean replace){final String nextName=editor.text;final MusicComposition snapshot=composition.copy();run(()->{store.save(new MusicStore.Entry(nextName,snapshot),replace);return snapshot;},result->{name=nextName;saved=result;screen="composer";finishPending();},"name");}
    private void openSelected(boolean preview){final int index=selected,token=playEpoch;final String selectedName=index==0?"":files.get(index-1);run(()->index==0?MusicMidi.composition(MusicMidi.parse(OriginalMusicPatterns.demo(path->ui.activity.getAssets().open(path)))):store.load(selectedName).composition,c->{if(preview){if(visible&&playEpoch==token)play(c);}else{composition=c;saved=c.copy();name=selectedName;lane=column=firstColumn=0;insertion=false;clipboard=0;clipboardLane=-1;screen="composer";}},"files");}
    private void importPicker(){try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("*/*");i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/midi","audio/x-midi","audio/sp-midi","application/x-midi"});ui.activity.startActivityForResult(i,IMPORT_REQUEST);}catch(RuntimeException unavailable){message("No file picker is available.","files");}}
    private void importUri(Uri uri){run(()->{try(InputStream in=ui.activity.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Melody unavailable");return MusicMidi.composition(MusicMidi.parse(MusicMidi.read(in,MusicMidi.MAX_BYTES)));}},c->{composition=c;name="";saved=new MusicComposition();lane=column=firstColumn=0;insertion=false;clipboard=0;clipboardLane=-1;screen="composer";},"files");}
    private void exportPicker(){run(()->MusicMidi.export(composition.copy(),patterns),bytes->{exportBytes=bytes;Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("audio/midi");i.putExtra(Intent.EXTRA_TITLE,(name.isEmpty()?t("My melody"):name)+".mid");try{ui.activity.startActivityForResult(i,EXPORT_REQUEST);}catch(RuntimeException unavailable){exportBytes=null;message("No file picker is available.","composer");}},"composer");}
    @Override public void activityResult(int request,int result,Intent data){if(destroyed||request!=IMPORT_REQUEST&&request!=EXPORT_REQUEST)return;if(result!=Activity.RESULT_OK||data==null||data.getData()==null){exportBytes=null;return;}if(request==IMPORT_REQUEST)importUri(data.getData());else if(exportBytes!=null){byte[] bytes=exportBytes;exportBytes=null;Uri uri=data.getData();run(()->{try(OutputStream out=ui.activity.getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Destination unavailable");out.write(bytes);out.flush();}return true;},r->{message(t("Saved"),"composer");},"composer");}}
    private void play(MusicComposition melody){
        if(destroyed||!visible||melody.empty())return;stop();final int token=playEpoch;screen="playing";
        run(()->{byte[] bytes=MusicMidi.export(melody,patterns);File file=File.createTempFile("sony-musicdj-",".mid",ui.activity.getCacheDir());try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}catch(IOException failure){file.delete();throw failure;}return file;},file->{
            if(!visible||playEpoch!=token){file.delete();return;}playingFile=file;
            try{audio=(AudioManager)ui.activity.getSystemService(Context.AUDIO_SERVICE);AudioAttributes attributes=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            if(audio==null)throw new IOException("Audio unavailable");focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes).setOnAudioFocusChangeListener(change->{if(change<0&&playEpoch==token){stop();screen="composer";ui.invalidate();}}).build();
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){stop();throw new IOException("Audio is in use");}
            final MediaPlayer next=new MediaPlayer();player=next;next.setAudioAttributes(attributes);next.setDataSource(file.getAbsolutePath());next.setOnPreparedListener(p->{if(player==p&&visible&&playEpoch==token){try{p.start();screen="playing";ui.invalidate();}catch(RuntimeException failure){stop();message("Unable to play melody.","composer");ui.invalidate();}}});next.setOnCompletionListener(p->{if(player==p){stop();screen="composer";ui.invalidate();}});next.setOnErrorListener((p,what,extra)->{if(player==p){stop();message("Unable to play melody.","composer");ui.invalidate();}return true;});next.prepareAsync();}catch(Exception failure){stop();throw failure;}
        },"composer");
    }
    private void stop(){playEpoch++;if(player!=null){try{player.release();}catch(RuntimeException ignored){}player=null;}if(audio!=null&&focus!=null){audio.abandonAudioFocusRequest(focus);focus=null;}if(playingFile!=null){playingFile.delete();playingFile=null;}}
    @Override public void pause(){visible=false;stop();if(screen.equals("playing"))screen="composer";}
    @Override public void resume(){if(!destroyed)visible=true;}
    @Override public void destroy(){destroyed=true;epoch++;pause();worker.shutdown();}
    @Override public Bundle save(){Bundle b=new Bundle();try{b.putByteArray("composition",MusicStore.encode(new MusicStore.Entry("draft",composition)));b.putByteArray("baseline",MusicStore.encode(new MusicStore.Entry("baseline",saved)));b.putString("name",name);b.putInt("lane",lane);b.putInt("column",column);}catch(IOException ignored){}return b;}
    @Override public void restore(Bundle state){if(destroyed||state==null)return;stop();epoch++;loading=false;insertion=false;clipboard=0;clipboardLane=-1;pending="";exportBytes=null;lane=column=firstColumn=0;try{composition=MusicStore.decode(state.getByteArray("composition")).composition;saved=MusicStore.decode(state.getByteArray("baseline")).composition;name=state.getString("name","");if(!name.isEmpty())MusicStore.validateName(name);lane=Math.min(3,Math.max(0,state.getInt("lane")));column=Math.min(MusicComposition.MAX_COLUMNS-1,Math.max(0,state.getInt("column")));firstColumn=Math.max(0,column-5);screen="composer";initialize(()->{});}catch(Exception malformed){composition=new MusicComposition();saved=composition.copy();name="";message("Unable to restore melody.","composer");}}
}
