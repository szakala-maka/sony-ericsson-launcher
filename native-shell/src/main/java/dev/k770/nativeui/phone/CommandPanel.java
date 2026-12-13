package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.messages.MmsRecipientPicker;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import static dev.k770.nativeui.SonyApp.*;

/** A command is a local sound template. A match never authorizes a telephone action. */
final class CommandPanel {
    interface Host {
        void dial(String number);
        void exit();
        void respond(VoiceCall expected,boolean answer);
        boolean current(VoiceCall expected);
        void refreshCard();
    }

    static class Access {
        final Activity activity;
        Access(Activity activity){this.activity=activity;}
        boolean granted(){return activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
        void request(){activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},7736);}
        boolean shortcut(){return activity.getSharedPreferences("voice-control",0).getBoolean("volume",false);}
        void shortcut(boolean on){activity.getSharedPreferences("voice-control",0).edit().putBoolean("volume",on).apply();}
    }
    private Boolean empty;
    boolean emptyForMenu(){
        if(empty==null){
            empty=false;
            int ticket=generation;
            worker.execute(()->{
                CommandStore.Snapshot saved=store.read();
                main.post(()->{
                    if(ticket!=generation)return;
                    empty=!saved.damaged&&saved.tags.isEmpty();
                    ui.invalidate();
                });
            });
        }
        return empty&&!access.shortcut();
    }
    boolean shortcutEnabled(){return access.shortcut();}

    private enum Page { CLOSED, LOADING, HOME, TAGS, NUMBER, CONTACTS, ITEM, READY, LISTEN,
        MATCH, SAVE, DELETE, ERASE, RESULT, INFO, WRITING }
    private enum Mode { DIAL, ANSWER, MAGIC, ERASE, CARD, RING, QUICK }
    private enum Task { TRAIN, REPEAT, TEST, FIND, WAKE, RESPOND }
    private static final String ANSWER="answer",BUSY="busy",MAGIC="magic";
    private final SonyUi ui;
    private final Host host;
    private final CommandView view;
    private final Access access;
    private final CommandMic mic;
    private final CommandStore store;
    private final SonyEditor editor=new SonyEditor("",true);
    private final MmsRecipientPicker contacts;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private CommandStore.Snapshot data;
    private Page page=Page.CLOSED,afterInfo;
    private Mode mode;
    private Task task;
    private VoiceCall ringing;
    private final List<String> numbers=new ArrayList<>();
    private String key="",body="",result="";
    private int row,index,item,scroll,generation,elapsed,peak;
    private boolean presented,yes;
    private byte[] first;

    CommandPanel(SonyUi ui,Host host,CommandStore store,CommandMic mic,Access access,MmsRecipientPicker.Source source){
        this.ui=ui;this.host=host;this.mic=mic;this.store=store;this.access=access;
        view=new CommandView(ui);editor.maximum=21;
        contacts=new MmsRecipientPicker(ui,new MmsRecipientPicker.Host(){
            public void selected(String raw){if(page==Page.CONTACTS)number(raw);}
            public void cancel(){if(page==Page.CONTACTS)show(Page.HOME);}
        },source);
    }
    private String t(String text){return CommandLabels.text(ui,text);}
    private static boolean special(String value){return ANSWER.equals(value)||BUSY.equals(value)||MAGIC.equals(value);}
    private String name(String value){
        switch(value){
            case ANSWER:return t("Answer");
            case BUSY:return t("Busy");
            case MAGIC:return t("Magic word");
            default:return value;
        }
    }
    private String title(){
        switch(mode){
            case ANSWER:case RING:return t("Voice answer");
            case MAGIC:return t("Magic word");
            case ERASE:return t("Delete all");
            case CARD:return t("Voice command");
            default:return t("Voice dialling");
        }
    }
    boolean visible(){return page!=Page.CLOSED;}
    boolean onCall(){return visible()&&mode==Mode.RING;}
    private void show(Page next){
        page=next;scroll=0;presented=yes=false;ui.invalidate();
    }
    private void info(String message,Page next){body=message;afterInfo=next;show(Page.INFO);}
    boolean checkCall(){
        if(onCall()&&!host.current(ringing)){close();ui.invalidate();return false;}
        return true;
    }
    private boolean foreground(){
        KeyguardManager lock=ui.activity.getSystemService(KeyguardManager.class);
        return ui.activity.hasWindowFocus()&&!ui.activity.isFinishing()&&!ui.activity.isDestroyed()
                &&lock!=null&&!lock.isKeyguardLocked()&&!lock.isDeviceLocked()
                &&(!onCall()||host.current(ringing));
    }
    private void snapshot(CommandStore.Snapshot loaded){
        empty=!loaded.damaged&&loaded.tags.isEmpty();data=loaded;numbers.clear();
        for(String number:loaded.tags.keySet())if(!special(number))numbers.add(number);
        index=Math.min(index,Math.max(0,numbers.size()-1));
    }
    void preload(){
        int ticket=generation;
        worker.execute(()->{
            CommandStore.Snapshot loaded=store.read();
            main.post(()->{if(generation==ticket&&!visible()){snapshot(loaded);host.refreshCard();}});
        });
    }
    boolean recorded(String raw){return data!=null&&data.tags.containsKey(VideoDialer.number(raw));}
    void open(String id){
        switch(id){
            case "VoiceControl_AnswerCalls_Id":start(Mode.ANSWER,"",null);break;
            case "VoiceControl_MagicWord_Id":start(Mode.MAGIC,MAGIC,null);break;
            case "VoiceControl_EraseAll_Id":start(Mode.ERASE,"",null);break;
            case "VoiceShortcut":start(Mode.QUICK,"",null);break;
            default:start(Mode.DIAL,"",null);
        }
    }
    void card(String raw){start(Mode.CARD,VideoDialer.number(raw),null);}
    void incoming(VoiceCall call){start(Mode.RING,"",call);}
    private void start(Mode initial,String target,VoiceCall call){
        close();mode=initial;key=target;ringing=call;show(Page.LOADING);
        int ticket=generation;
        worker.execute(()->{
            CommandStore.Snapshot loaded=store.read();
            main.post(()->{
                if(generation!=ticket)return;
                snapshot(loaded);
                if(initial==Mode.ERASE){
                    if(!data.damaged&&data.tags.isEmpty()&&!access.shortcut())info("No voice commands.",Page.CLOSED);
                    else show(Page.ERASE);
                }else if(data.damaged)info("Voice commands unreadable. Use Delete all to reset.",Page.CLOSED);
                else if(initial==Mode.CARD){
                    if(key.isEmpty())info("Choose a regular phone number.",Page.CLOSED);
                    else show(Page.ITEM);
                }else if(initial==Mode.QUICK)find();
                else if(initial==Mode.RING){
                    if(!data.answer||!foreground())leave();
                    else ready(Task.RESPOND);
                }else show(Page.HOME);
            });
        });
    }
    private void find(){
        if(numbers.isEmpty())info("Add a number and record its name first.",mode==Mode.QUICK?Page.CLOSED:Page.HOME);
        else ready(data.magic?Task.WAKE:Task.FIND);
    }
    private void number(String raw){
        String value=VideoDialer.number(raw);
        if(value.isEmpty()){
            info("Enter 3 to 20 digits. Hold 0 for +.",page==Page.NUMBER?Page.NUMBER:Page.HOME);
        }else if(numbers.size()>=29&&!numbers.contains(value))info("Delete a voice name first.",Page.HOME);
        else {key=value;item=0;show(Page.ITEM);}
    }
    private void ready(Task next){
        if(next!=Task.REPEAT)first=null;
        task=next;show(Page.READY);
    }
    private void record(){
        if(!foreground())return;
        if(!access.granted()){
            if(onCall()){info("Allow microphone access in Voice control first.",Page.CLOSED);return;}
            try{access.request();}catch(RuntimeException refused){info("Microphone unavailable.",Page.READY);}
            return;
        }
        elapsed=peak=0;show(Page.LISTEN);
        int ticket=++generation;
        mic.start(new CommandMic.Listener(){
            public void level(int time,int amplitude){
                if(ticket!=generation)return;
                if(!foreground()||!access.granted()){interrupt();return;}
                elapsed=time;peak=amplitude;ui.invalidate();
            }
            public void done(short[] pcm){
                if(ticket!=generation||page!=Page.LISTEN){Arrays.fill(pcm,(short)0);return;}
                if(!foreground()||!access.granted()){Arrays.fill(pcm,(short)0);interrupt();return;}
                show(Page.MATCH);evaluate(pcm);
            }
            public void failed(String reason){
                if(ticket==generation&&page==Page.LISTEN){
                    if(task==Task.FIND&&data.magic)task=Task.WAKE;
                    info(reason,Page.READY);
                }
            }
        });
    }
    private void evaluate(short[] pcm){
        int ticket=++generation;
        Task operation=task;
        String subject=key;
        byte[] training=first;
        CommandStore.Snapshot original=data;
        worker.execute(()->{
            String error="",matched="";
            byte[] encoded=null;
            try{
                encoded=VoicePrint.encode(pcm);
                CommandStore.Snapshot latest=store.read();
                List<String> keys=new ArrayList<>(latest.tags.keySet());
                if(latest.damaged||latest.answer!=original.answer||latest.magic!=original.magic
                        ||!latest.tags.keySet().equals(original.tags.keySet()))error="Voice commands changed.";
                for(String k:keys)if(!Arrays.equals(original.tags.get(k),latest.tags.get(k)))error="Voice commands changed.";
                if(error.isEmpty()){
                    if(operation==Task.TRAIN||operation==Task.REPEAT){
                        for(String k:keys)if(!subject.equals(k)&&
                                VoicePrint.same(encoded,latest.tags.get(k))&&special(k)==special(subject)){
                            error="Sounds too similar. Choose another word.";break;
                        }
                        if(operation==Task.REPEAT&&!VoicePrint.same(encoded,training))error="Recordings differ. Try again.";
                    }else{
                        if(operation==Task.RESPOND)keys.retainAll(Arrays.asList(ANSWER,BUSY));
                        else if(operation==Task.WAKE)keys.retainAll(Arrays.asList(MAGIC));
                        else if(operation==Task.TEST)keys.retainAll(Arrays.asList(subject));
                        else keys.removeAll(Arrays.asList(MAGIC,ANSWER,BUSY));
                        List<byte[]> samples=new ArrayList<>();
                        for(String k:keys)samples.add(latest.tags.get(k));
                        int hit=VoicePrint.match(encoded,samples);
                        if(hit<0)error="No clear match. Try again.";
                        else matched=keys.get(hit);
                    }
                }
            }catch(RuntimeException invalid){error="No clear command. Try again.";}
            finally{Arrays.fill(pcm,(short)0);}
            String problem=error,hit=matched;
            byte[] features=encoded;
            main.post(()->{
                if(ticket!=generation||page!=Page.MATCH)return;
                if(!foreground()||!access.granted()){interrupt();return;}
                if(!problem.isEmpty()){
                    if(task==Task.FIND&&data.magic)task=Task.WAKE;
                    if(task==Task.REPEAT){first=null;task=Task.TRAIN;}
                    info(problem,Page.READY);return;
                }
                switch(operation){
                    case TRAIN:first=features;ready(Task.REPEAT);break;
                    case REPEAT:show(Page.SAVE);break;
                    case TEST:info("Matched\n"+name(hit),Page.ITEM);break;
                    case WAKE:ready(Task.FIND);record();break;
                    case FIND:case RESPOND:result=hit;show(Page.RESULT);break;
                }
            });
        });
    }
    private interface Change {boolean save(CommandStore.Snapshot before);}
    private void change(Change action,Page next){
        int ticket=++generation;
        CommandStore.Snapshot before=data;
        show(Page.WRITING);
        worker.execute(()->{
            boolean ok=action.save(before);
            CommandStore.Snapshot loaded=store.read();
            main.post(()->{
                if(ticket!=generation)return;
                first=null;snapshot(loaded);item=0;
                if(!ok||loaded.damaged)info("Unable to save. Reopen Voice control.",Page.CLOSED);
                else if(next==Page.CLOSED)leave();
                else show(next);
            });
        });
    }
    private void leave(){
        boolean contact=mode==Mode.CARD,call=onCall();
        close();
        if(contact)preload();
        else if(!call)host.exit();
        ui.invalidate();
    }
    void close(){
        generation++;empty=null;mic.cancel();contacts.close();
        page=Page.CLOSED;ringing=null;first=null;data=null;
        numbers.clear();editor.set("");body=key=result="";row=item=index=0;
    }
    void destroy(){close();contacts.destroy();worker.shutdown();}
    void interrupt(){
        if(!visible())return;
        presented=false;
        if(onCall()){close();ui.invalidate();return;}
        if(page==Page.LISTEN||page==Page.MATCH||page==Page.RESULT||page==Page.SAVE){
            generation++;mic.cancel();first=null;
            if(task==Task.REPEAT)task=Task.TRAIN;
            if(mode==Mode.QUICK||task==Task.FIND||task==Task.WAKE)ready(data.magic?Task.WAKE:Task.FIND);
            else show(Page.READY);
        }
    }
    void pause(){interrupt();contacts.pause();}
    void resume(){if(page==Page.CONTACTS)contacts.resume();}

    private String[] rows(){
        if(page==Page.TAGS)return numbers.toArray(new String[0]);
        if(page==Page.ITEM)return data.tags.containsKey(key)
                ?new String[]{t("Record new"),"Test",t("Delete")}:new String[]{t("Record")};
        if(mode==Mode.ANSWER)return new String[]{tag(ANSWER),tag(BUSY),toggle(data.answer),t("Info")};
        if(mode==Mode.MAGIC)return new String[]{tag(MAGIC),toggle(data.magic),t("Info")};
        return new String[]{"Start",t("Contacts"),t("Enter number"),t("Edit names"),
                "Volume +  "+t(access.shortcut()?"On":"Off"),"Android voice",t("Info")};
    }
    private String toggle(boolean on){return t(on?"Deactivate":"Activate");}
    private String tag(String value){return name(value)+(data.tags.containsKey(value)?"  "+t("recorded"):"");}
    private void root(){
        if(mode==Mode.ANSWER||mode==Mode.MAGIC){
            int count=mode==Mode.ANSWER?2:1;
            if(row<count){
                key=mode==Mode.MAGIC?MAGIC:row==0?ANSWER:BUSY;item=0;show(Page.ITEM);
            }else if(row==count){
                boolean answer=mode==Mode.ANSWER;
                if(answer?(!data.tags.containsKey(ANSWER)||!data.tags.containsKey(BUSY)):!data.tags.containsKey(MAGIC))
                    info(t("First record some commands"),Page.HOME);
                else change(before->store.enable(before,answer?ANSWER:MAGIC,!(answer?before.answer:before.magic)),Page.HOME);
            }else info(mode==Mode.ANSWER?
                    "Record different words for Answer and Busy. Activate and connect a headset. On an unlocked incoming call press Clear, then Record. Confirm the result to answer or reject.":
                    "Choose a distinctive phrase. Once activated, Start listens for it before the name. Two short recordings, up to 4 seconds each. Nothing listens in standby.",Page.HOME);
        }else switch(row){
            case 0:find();break;
            case 1:show(Page.CONTACTS);contacts.open();break;
            case 2:editor.set("");show(Page.NUMBER);break;
            case 3:
                if(numbers.isEmpty())info(t("No commands recorded"),Page.HOME);
                else{index=0;show(Page.TAGS);}
                break;
            case 4:access.shortcut(!access.shortcut());presented=false;break;
            case 5:close();ui.open("AndroidVoice",new Bundle());break;
            default:info("Select a contact or type a number. Record a short name twice. Save stores its sound pattern and number privately. Contact changes do not update this copy.\n"+
                    "Start listens for up to 4 seconds. Hold Volume Up on standby to open Start when enabled. Check the matched number and use Call in the dialer.",Page.HOME);
        }
    }
    private void back(){
        switch(page){
            case TAGS:case NUMBER:show(Page.HOME);break;
            case ITEM:
                if(mode==Mode.CARD)leave();
                else show(mode==Mode.DIAL&&row==3&&!numbers.isEmpty()?Page.TAGS:Page.HOME);
                break;
            case DELETE:case SAVE:first=null;show(Page.ITEM);break;
            case READY:case MATCH:case LISTEN:case RESULT:
                generation++;mic.cancel();first=null;
                if(mode==Mode.QUICK||onCall())leave();
                else show(task==Task.TEST||task==Task.TRAIN||task==Task.REPEAT?Page.ITEM:Page.HOME);
                break;
            case INFO:if(afterInfo==Page.CLOSED)leave();else show(afterInfo);break;
            case WRITING:break;
            default:leave();
        }
    }
    void key(int code,int ch,int repeat){
        if(page==Page.CLOSED||page==Page.WRITING)return;
        if(page==Page.CONTACTS){contacts.key(code,ch,repeat);return;}
        boolean ok=code==SELECT||code==LSK;
        if(code==BACK||code==RSK){if(repeat==0)back();return;}
        int step=code==UP?-1:code==DOWN?1:0;
        if(page==Page.NUMBER&&!ok){
            if(ch=='#'||ch=='*'&&!editor.text.isEmpty()){
                editor.set("");info("Service codes cannot be saved.",Page.NUMBER);return;
            }
            if(ch=='0'&&repeat==1&&editor.text.equals("0"))editor.set("+");
            else if(ch==0||repeat==0&&(ch>='0'&&ch<='9'||ch=='+'))editor.key(code,ch,repeat);
            else if(ch=='*'&&editor.text.isEmpty())editor.set("+");
            ui.invalidate();return;
        }
        if(step!=0){
            switch(page){
                case HOME:row=Math.floorMod(row+step,rows().length);break;
                case ITEM:item=Math.floorMod(item+step,rows().length);break;
                case TAGS:index=Math.floorMod(index+step,numbers.size());break;
                case INFO:scroll=Math.max(0,Math.min(scroll+step,ui.wrap(body,20,230).size()-9));break;
                case RESULT:case DELETE:case ERASE:yes=!yes;break;
                default:return;
            }
            presented=false;ui.invalidate();return;
        }
        if(!ok||repeat!=0)return;
        if(page==Page.LISTEN){mic.finish();return;}
        if(!presented||!foreground())return;
        boolean confirmed=code==LSK||yes;
        final String target=key;
        switch(page){
            case HOME:root();break;
            case NUMBER:number(editor.text);break;
            case TAGS:key=numbers.get(index);item=0;show(Page.ITEM);break;
            case ITEM:
                if(item==2)show(Page.DELETE);
                else ready(item==1?Task.TEST:Task.TRAIN);
                break;
            case READY:record();break;
            case SAVE:
                byte[] sample=first;
                change(before->store.put(before,target,sample),Page.ITEM);break;
            case DELETE:
                if(!confirmed){back();break;}
                change(before->store.remove(before,target),mode==Mode.CARD?Page.CLOSED:Page.HOME);break;
            case ERASE:
                if(!confirmed){back();break;}
                change(before->{
                    if(!store.erase(before))return false;
                    access.shortcut(false);return true;
                },Page.CLOSED);break;
            case RESULT:
                if(onCall()){
                    if(!confirmed){leave();break;}
                    VoiceCall expected=ringing;
                    boolean answer=ANSWER.equals(result);
                    close();host.respond(expected,answer);
                }else{
                    String value=result;close();host.dial(value);
                }
                break;
            case INFO:back();break;
            default:break;
        }
        ui.invalidate();
    }

    private void question(Canvas canvas,String prompt)throws IOException{
        ui.message(canvas,title(),prompt,0,t("Yes"),t("No"));
        ui.messageMore(canvas,Arrays.asList(t("Yes"),t("No")),yes?0:1,t("Yes"),t("No"));
    }
    private String subject(){
        switch(task){
            case WAKE:return t("Magic word");
            case FIND:return t("Voice dialling");
            case RESPOND:return t("Voice answer");
            default:return name(key);
        }
    }
    private String instruction(){
        switch(task){
            case REPEAT:return "Repeat the command";
            case WAKE:return "Magic word, then name\n2 x 4 sec.";
            case FIND:return "Say the saved name";
            case RESPOND:return "Say Answer or Busy";
            case TEST:return "Test your command";
            default:return special(key)?"Say your command":"Say a short name";
        }
    }
    void draw(Canvas canvas)throws IOException{
        String back=t("Back");
        switch(page){
            case CLOSED:return;
            case HOME:case TAGS:case ITEM:
                view.menu(canvas,page==Page.ITEM?name(key):title(),rows(),
                        page==Page.HOME?row:page==Page.TAGS?index:item,t("Select"),back);break;
            case NUMBER:ui.smallEditor(canvas,title(),null,editor,t("Select"),back,60185);break;
            case CONTACTS:contacts.draw(canvas);break;
            case INFO:ui.message(canvas,title(),body,scroll,t("OK"),back);break;
            case ERASE:question(canvas,t("Delete all voice commands")+"?");break;
            case DELETE:question(canvas,t("Delete voice command?")+"\n"+name(key));break;
            case READY:case LISTEN:
                boolean live=page==Page.LISTEN;
                view.prompt(canvas,title(),subject(),instruction(),live?elapsed:-1,peak,
                        live?t("Stop"):access.granted()?t("Record"):"Allow",t("Cancel"));break;
            case SAVE:ui.message(canvas,title(),name(key)+"\nSave this voice command?\nOnly the sound pattern and its target are kept. No audio clip is saved.",
                    0,t("Save"),t("Cancel"));break;
            case RESULT:
                if(onCall())question(canvas,name(result)+"?");
                else ui.message(canvas,title(),"Matched\n"+result+"\nOpen number in dialer?",0,t("Open"),back);
                break;
            default:ui.message(canvas,title(),t("Please wait"),0,"",page==Page.WRITING?"":back);break;
        }
        presented=true;
    }
}
