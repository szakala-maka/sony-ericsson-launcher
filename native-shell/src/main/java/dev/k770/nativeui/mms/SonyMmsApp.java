package dev.k770.nativeui.mms;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.telephony.SubscriptionManager;
import dev.k770.nativeui.*;
import dev.k770.nativeui.messages.MmsRecipientPicker;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Original picture-message local workflow on shared Sony Canvas primitives. */
public final class SonyMmsApp implements SonyApp {
    public static final int PICK_IMAGE=7770,PICK_AUDIO=7771;
    // Keep successive captures distinct even if an old result arrives after a new launch.
    private static final int CAMERA_BASE=0x4d00;
    private int cameraSequence;
    public static boolean cameraRequest(int request){return (request&~255)==CAMERA_BASE;}
    private enum Page {COMPOSE,MORE,SLIDE,PICTURE,IMAGE_EDIT,TEXT,NUMBER,SUBJECT,DURATION,REVIEW,INBOX,READ,READ_MORE,SETTINGS,PROFILE,LAYOUT,RESIZE,CREATION,IMPORT_CONFIRM,SIZE,NOTICE,DELETE,BUSY,PREVIEW,EXIT,TEMPLATE_TITLE,TEMPLATES,SOUND,VOICE,ADDRESS,CONTACTS,VOICE_COPY,VALIDITY,DOWNLOAD,FILTER,APPROVE}
    private final SonyUi ui;private final SonyEditor editor=new SonyEditor();private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-mms-ui");t.setDaemon(true);return t;});
    private final Paint paint=new Paint();private final SharedPreferences preferences;
    private Page page=Page.INBOX,back=Page.INBOX,noticeBack=Page.INBOX;private String notice="";private MmsMessage message;private List<MmsMessage> messages=new ArrayList<>();
    private int row,slide,tool,scroll,epoch;private boolean active,destroyed,drafts,reviewPresented;private String attachmentId="";private int attachmentSlide=-1,attachmentRequest;private Intent deferredPicker;private Bitmap picture;
    private final MmsComposerView composerView;
    private final MmsPreview previewView;
    private final PictureTemplates library;
    private boolean previewOnly,templateEdit,startOnLoad,playing;
    private String templateKey="",templateTitle="";
    private long revision;
    private Page previewBack;
    private static final String[] MORE={"Send","Add picture","Add sound","Edit text","Slide","Layout",
            "Subject","Save message","Preview","Delete message","Save as template"};
    private static final String[] TEMPLATE_MORE={"Save","Add picture","Add sound","Edit text","Slide","Layout","Preview"};
    private final VoicePanel voice;
    private final VoiceLabels voiceLabels;
    private final MmsRecipientPicker contacts;
    private boolean newVoice;
    private MmsMessage proposed;
    private boolean direct;
    private final MmsSettingsView settingsView;
    private int acceptMask,serverSim;
    private String server;
    private boolean approvalDrawn;
    private String label(String s){return MmsSettingsLabels.text(ui,s);}
    private static boolean policyPage(Page p){return p==Page.VALIDITY||p==Page.DOWNLOAD||p==Page.FILTER;}
    private String[] options(){
        return page==Page.FILTER?MmsPolicy.FILTERS:page==Page.DOWNLOAD?MmsPolicy.MODES:MmsPolicy.PERIODS;
    }
    private void drawPolicy(Canvas c)throws IOException{
        if(page==Page.APPROVE){
            String warning=server.isEmpty()?"First download an MMS manually from your carrier. Then return to approve its server.":
                    "Allow automatic MMS "+(row==MmsPolicy.ALWAYS?"even when roaming":"on your home network")
                    +"? Data charges may apply.\nSIM "+serverSim+"\n"+server;
            boolean ready=!server.isEmpty()&&scroll>=ui.wrap(warning,20,230).size()-9;
            ui.message(c,label("Auto download"),warning,scroll,ready?label("Yes"):server.isEmpty()?label("OK"):"",label("Cancel"));
            approvalDrawn=ready&&active;
            return;
        }
        String[] names=options().clone();
        for(int i=0;i<names.length;i++)names[i]=label(names[i]);
        boolean multi=page==Page.FILTER;
        settingsView.draw(c,label(multi?"Accept messages":page==Page.DOWNLOAD?"Auto download":"Validity period"),
                names,row,multi?acceptMask:checked(page),multi,
                label(multi?((acceptMask&(1<<row))==0?"Mark":"Unmark"):"Select"),multi?label("Save"):"");
    }
    private void policyKey(int key,int repeat,boolean previous,boolean select){
        if(repeat!=0&&key!=UP&&key!=DOWN)return;
        if(page==Page.APPROVE){
            if(previous||key==RSK||server.isEmpty()&&select){page=Page.DOWNLOAD;scroll=0;}
            else if(key==DOWN||key==UP){scroll=Math.max(0,scroll+(key==DOWN?1:-1));approvalDrawn=false;}
            else if(key==LSK&&approvalDrawn){
                preferences.edit().putInt("download",row).putInt("approvedSim",serverSim)
                        .putString("approvedServer",server).apply();
                page=Page.DOWNLOAD;closeChoices();
            }
            return;
        }
        if(previous){closeChoices();return;}
        if(key==UP||key==DOWN){
            int count=options().length;
            row=(row+count+(key==DOWN?1:-1))%count;
        }else if(page==Page.FILTER){
            if(select)acceptMask^=1<<row;
            else if(key==RSK){preferences.edit().putInt("accept",acceptMask).apply();closeChoices();}
        }else if(select){
            if(page==Page.VALIDITY)preferences.edit().putInt("validity",row).apply();
            else if(row>=MmsPolicy.ASK){
                preferences.edit().putInt("download",row).remove("approvedServer").remove("approvedSim").apply();
            }else{
                java.util.Map<String,?> snapshot=preferences.getAll();
                server=snapshot.get("lastServer") instanceof String?(String)snapshot.get("lastServer"):"";
                serverSim=snapshot.get("lastSim") instanceof Integer?(Integer)snapshot.get("lastSim"):-1;
                if(serverSim<0)server="";
                page=Page.APPROVE;approvalDrawn=false;scroll=0;
                return;
            }
            closeChoices();
        }
    }
    private static Page setting(String id){
        switch(id){
            case "Msg_Sett_Unified_ValidityPeriod":return Page.VALIDITY;
            case "Msg_Sett_Unified_AutoDownload":return Page.DOWNLOAD;
            case "Msg_Sett_Unified_Filter":return Page.FILTER;
            case "Msg_Sett_Unified_ResizeMode":return Page.RESIZE;
            case "Msg_Sett_Unified_Layout":return Page.LAYOUT;
            case "Msg_Sett_Unified_CreationMode":return Page.CREATION;
            default:return null;
        }
    }
    private int scaling(){return MmsPicture.scaling(preferences.getInt("scaling",0));}
    private int creation(){return MmsPicture.creation(preferences.getInt("creation",1));}
    private int checked(Page target){
        if(target==Page.VALIDITY)return MmsPolicy.validity(preferences);
        if(target==Page.DOWNLOAD)return MmsPolicy.mode(preferences);
        if(target==Page.FILTER)return 0;
        if(target==Page.RESIZE)return scaling();
        if(target==Page.CREATION)return creation();
        return (back==Page.COMPOSE&&current()!=null?current().textTop:preferences.getBoolean("textTop",false))?1:0;
    }
    private void choices(Page target,Page from){page=target;back=from;row=checked(target);acceptMask=MmsPolicy.accepted(preferences);}
    private void closeChoices(){
        if(direct){active=false;ui.exit();return;}
        row=page==Page.DOWNLOAD?1:page==Page.FILTER?8:page==Page.VALIDITY?9:page==Page.RESIZE?6:page==Page.CREATION?7:2;
        page=back;
    }
    private void drawChoices(Canvas c)throws IOException{
        boolean layout=page==Page.LAYOUT;
        String[] labels=layout?MmsPicture.POSITION:page==Page.RESIZE?MmsPicture.SCALING:MmsPicture.CREATION;
        ui.title(c,t(layout?"Text position":page==Page.RESIZE?"Picture scaling":"Creation mode"));
        int selected=checked(page);
        for(int i=0;i<labels.length;i++){
            int y=64+31*i;
            if(i==row)c.drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(15,y,215,y+32),paint);
            c.drawBitmap(ui.artwork.icon(i==selected?58914:60983),4,y+4,paint);
            ui.text(c,t(labels[i]),31,y+24,25,ui.artwork.color(i==row?"Highlight_text":"Text"));
        }
        paint.setColor(ui.artwork.color("Text"));
        int line=79+31*labels.length;
        c.drawRect(57,line,175,line+1,paint);
        ui.softkeys(c,t("Select"),page==Page.CREATION?t("Info"):"");
    }
    private final Runnable tick=this::advance;
    public SonyMmsApp(SonyUi ui){this(ui,false);}
    SonyMmsApp(SonyUi ui,boolean mutePlayback){
        this(ui,mutePlayback,new VoiceRecorder(ui.activity),VoicePanel.microphone(ui),null);
    }
    SonyMmsApp(SonyUi ui,boolean mutePlayback,VoiceCapture recorder,VoicePanel.Access access,
               MmsRecipientPicker.Source source){
        this.ui=ui;
        voiceLabels=new VoiceLabels(ui);
        voice=new VoicePanel(ui,recorder,access,mutePlayback,new VoicePanel.Host(){
            public void use(byte[] clip,boolean saveOnly){attachVoice(clip,saveOnly);}
            public void leave(){
                if(newVoice){message=null;newVoice=false;active=false;ui.exit();}
                else{page=Page.SOUND;row=0;}
            }
        });
        MmsRecipientPicker.Host recipientHost=new MmsRecipientPicker.Host(){
            public void cancel(){finishLookup(null);}
            public void selected(String number){finishLookup(number);}
        };
        contacts=source==null?new MmsRecipientPicker(ui,recipientHost):new MmsRecipientPicker(ui,recipientHost,source);
        composerView=new MmsComposerView(ui);
        previewView=new MmsPreview(ui,mutePlayback);
        library=new PictureTemplates(ui.activity);
        preferences=MmsPolicy.prefs(ui.activity);
        settingsView=new MmsSettingsView(ui);
        editor.sentenceCase=true;editor.hashSeparators=true;
    }
    @Override public String appId(){return "mms";}
    @Override public boolean needsContinuousRedraw(){return page==Page.VOICE||page==Page.PREVIEW;}
    @Override public boolean open(String id,Bundle args){
        if(destroyed)return false;
        Page target=setting(id);
        if(target==null&&!Arrays.asList("Msg_Sett_MMS","Msg_Sett_MMS_Profile","MmsCompose","MmsInbox","MmsRead").contains(id))return false;
        voice.reset();contacts.close();newVoice=false;
        stopPreview();message=null;messages.clear();drafts=false;reviewPresented=false;
        active=true;epoch++;row=slide=scroll=0;tool=-1;picture=null;
        previewOnly=templateEdit=false;templateKey=templateTitle="";revision=0;
        clearAttachment();
        proposed=null;direct=target!=null;
        if(direct){choices(target,Page.SETTINGS);return true;}
        if(id.equals("Msg_Sett_MMS")){page=Page.SETTINGS;return true;}if(id.equals("Msg_Sett_MMS_Profile")){page=Page.PROFILE;return true;}
        if(id.equals("MmsCompose")){
            if(args!=null&&(args.containsKey("pictureTemplate")||args.getBoolean("templateEdit")||args.getBoolean("previewOnly"))){
                openTemplate(args,false);
                return true;
            }
            String draft=args==null?null:args.getString("draft");
            if(MmsMessage.validId(draft)){load(draft,Page.COMPOSE);return true;}
            message=new MmsMessage();message.voice=args!=null&&args.getBoolean("voice");
            String to=args==null?"":args.getString("recipient","");
            if(MmsMessage.recipient(to))message.recipient=to;
            MmsMessage.Slide s=new MmsMessage.Slide();
            s.textTop=preferences.getBoolean("textTop",false);
            String body=args==null?"":args.getString("body","");
            if(!message.voice&&body.length()<=MmsMessage.MAX_TEXT)s.text=body;
            message.slides.add(s);
            if(message.voice){newVoice=true;beginVoice();}
            else persist(Page.COMPOSE,true);
            return true;
        }
        if(id.equals("MmsRead")){load(args==null?"":args.getString("id",""),Page.READ);return true;}
        drafts=args!=null&&args.getBoolean("drafts");refresh();return true;
    }
    private void openTemplate(Bundle args,boolean restoring){
        previewOnly=args.getBoolean("previewOnly");
        templateEdit=!previewOnly&&args.getBoolean("templateEdit");
        templateKey=args.getString("pictureTemplate","");
        revision=args.getLong("revision");
        templateTitle=args.getString("title","");
        if(templateEdit&&templateKey.isEmpty()){
            message=new MmsMessage();
            MmsMessage.Slide first=new MmsMessage.Slide();
            first.textTop=preferences.getBoolean("textTop",false);
            message.slides.add(first);
            page=Page.COMPOSE;
            return;
        }
        final String key=templateKey;
        final long version=revision;
        final boolean use=!previewOnly&&!templateEdit;
        startOnLoad=previewOnly&&!restoring;
        job(()->{
            MmsMessage source=library.open(key,version);
            if(source.slides.isEmpty())throw new IOException("Empty picture template");
            // Transfer only the independently loaded slides. Stock titles must not become subjects.
            MmsMessage fresh=new MmsMessage();
            fresh.slides.addAll(source.slides);
            return ()->{
                message=fresh;
                current();
                if(use){
                    // Only the current load may create a draft. A superseded worker only read the library.
                    templateKey=templateTitle="";revision=0;
                    persist(Page.COMPOSE,true);
                    return;
                }
                if(previewOnly){
                    previewBack=Page.TEMPLATES;
                    if(active&&startOnLoad)startSlide();
                }
            };
        },previewOnly?Page.PREVIEW:Page.COMPOSE);
    }
    private void templates(String key){
        stopPreview();
        epoch++;active=false;page=Page.TEMPLATES;
        Bundle args=new Bundle();
        args.putString("pictureTemplate",key);
        ui.open("Msg_Templates",args);
    }
    private void titleEditor(){
        edit(Page.TEMPLATE_TITLE,templateEdit?templateTitle:"",false,64);
    }
    private void saveTemplate(){
        String title=editor.text;
        if(title.trim().isEmpty()){note("Enter a template title",Page.TEMPLATE_TITLE);return;}
        MmsMessage snapshot=message.copy();
        boolean editing=templateEdit;
        String replace=editing&&MmsMessage.validId(templateKey)?templateKey:"";
        long version=revision;
        job(()->{
            String key=library.save(snapshot,title,replace,version);
            return ()->{
                if(editing){
                    templateKey=key;
                    if(active)templates(key);
                    else page=Page.TEMPLATES;
                }else note(t("Saved"),Page.COMPOSE);
            };
        },Page.COMPOSE);
    }
    private String t(String s){try{return ui.text(s);}catch(IOException missing){return s;}}
    private List<String> tr(String... values){List<String> out=new ArrayList<>();for(String v:values)out.add(t(v));return out;}
    private MmsMessage.Slide current(){if(message==null||message.slides.isEmpty())return null;slide=Math.max(0,Math.min(slide,message.slides.size()-1));return message.slides.get(slide);}
    private boolean editable(){return !previewOnly&&message!=null&&!message.incoming&&!message.pending&&message.status.equals("Draft");}
    private void note(String value,Page destination){notice=value;noticeBack=destination;page=Page.NOTICE;scroll=0;ui.invalidate();}
    // Workers operate on snapshots. Only a current completion may change the screen or selection.
    private interface Job{Runnable run()throws Exception;}
    private void job(Job job,Page destination){
        if(destroyed)return;
        int generation=++epoch;page=Page.BUSY;reviewPresented=false;ui.invalidate();
        worker.execute(()->{
            try{
                Runnable apply=job.run();
                main.post(()->{
                    if(destroyed||generation!=epoch)return;
                    page=destination;picture=null;
                    if(apply!=null)apply.run();
                    ui.invalidate();
                });
            }catch(Exception failed){
                String error=failed instanceof IOException&&failed.getMessage()!=null?failed.getMessage():"MMS operation could not complete.";
                main.post(()->{
                    if(destroyed||generation!=epoch)return;
                    Page failure=message==null?Page.INBOX:destination==Page.READ?Page.READ:editable()?Page.COMPOSE:Page.READ;
                    if(message==null&&(previewOnly||templateEdit||!templateKey.isEmpty()))failure=Page.TEMPLATES;
                    note(error,failure);
                });
            }
        });
    }
    private void load(String id,Page destination){
        job(()->{
            MmsMessage result=MmsBackend.store(ui.activity).load(id);
            return ()->{
                message=result;if(destination==Page.LAYOUT)row=checked(destination);
                if(deferredPicker!=null){
                    Intent data=deferredPicker;deferredPicker=null;
                    activityResult(attachmentRequest,Activity.RESULT_OK,data);
                }
                if(destination!=Page.READ&&destination!=Page.READ_MORE&&!editable())page=Page.READ;
            };
        },destination);
    }
    private void persist(Page destination){persist(destination,false);}
    private void persist(Page destination,boolean fresh){
        if(!editable()){page=Page.READ;return;}
        if(templateEdit){picture=null;page=Page.COMPOSE;return;}
        MmsMessage snapshot=message.copy();
        job(()->{
            MmsBackend.store(ui.activity).saveDraft(snapshot,fresh);
            if(destination==Page.INBOX)return ()->{drafts=true;refresh();};
            return null;
        },destination);
    }
    private void delete(String id){
        job(()->{
            synchronized(MmsBackendLock.LOCK){MmsBackend.store(ui.activity).delete(id);}
            return this::refresh;
        },Page.INBOX);
    }
    private void refresh(){
        final boolean showDrafts=drafts;
        message=null;messages.clear();row=0;
        job(()->{
            List<MmsMessage> result=MmsBackend.store(ui.activity).folder(showDrafts);
            return ()->messages=result;
        },Page.INBOX);
    }
    private Runnable loaded(String id)throws IOException{
        MmsMessage result=MmsBackend.store(ui.activity).load(id);
        return ()->message=result;
    }
    @Override public void draw(Canvas c)throws IOException{
        ui.background(c);switch(page){
            case COMPOSE:composer(c);break;
            case PREVIEW:previewView.draw(c,current(),picture(),t(playing?"Stop":"Play"),t("Back"));break;
            case MORE:composer(c);ui.dimMessages(c);ui.messageMore(c,tr(templateEdit?TEMPLATE_MORE:MORE),row,t("Select"),t("Back"));break;
            case TEMPLATE_TITLE:ui.smallEditor(c,t("Save as template"),t("Title:"),editor,t("Save"),t("Cancel"));break;
            case SOUND:ui.list(c,v("Sound"),soundRows(),Math.min(row,soundRows().size()-1),v("Select"),v("Back"));break;
            case VOICE:voice.draw(c);break;
            case VOICE_COPY:ui.message(c,v("Voice message"),"Draft changed. Save this recording and the original slides as a new draft?",0,v("Yes"),v("No"));break;
            case ADDRESS:ui.list(c,v("Send to"),Arrays.asList(v("Contacts look-up"),v("Enter phone no.")),row,v("Select"),v("Back"));break;
            case CONTACTS:contacts.draw(c);break;
            case SLIDE:ui.list(c,t("Slide"),tr("Add before","Add after","Delete slide","Slide timing"),Math.min(row,3),t("Select"),t("Back"));break;
            case PICTURE:ui.list(c,t("Picture options"),tr("Replace","Timing","Rotate","Resize","Edit","Information"),Math.min(row,5),t("Select"),t("Back"));break;
            case IMAGE_EDIT:ui.list(c,t("Edit"),tr("Rotate","Resize","Remove"),Math.min(row,2),t("Select"),t("Back"));break;
            case TEXT:ui.messageEditor(c,editor,t("OK"),t("Cancel"));break;
            case NUMBER:ui.smallEditor(c,t("Phone number"),t("Number:"),editor,t("OK"),t("Contacts"),60185);break;
            case SUBJECT:ui.smallEditor(c,t("Subject"),"",editor,t("OK"),t("Cancel"));break;
            case DURATION:ui.smallEditor(c,t("Slide timing"),t("Duration (sec.):"),editor,t("OK"),t("Cancel"),60314);break;
            case REVIEW:ui.messageReview(c,message==null?"":message.recipient,t("Send"),t("Back"));ui.text(c,"MMS · "+encodedSize()+" KB",21,232,18,ui.artwork.color("Input_text"));reviewPresented=active;break;
            case INBOX:{List<String> rows=new ArrayList<>();for(MmsMessage m:messages)rows.add(MmsPolicy.FILTERED.equals(m.error)?MmsPolicy.FILTERED:(m.incoming?m.sender:m.recipient).isEmpty()?m.subject.isEmpty()?t("(no recipient)"):m.subject:(m.incoming?m.sender:m.recipient));if(rows.isEmpty())ui.message(c,t(drafts?"Drafts":"Inbox"),t("No messages"),0,t("Write new"),t("Back"));else ui.list(c,t(drafts?"Drafts":"Inbox"),rows,Math.min(row,rows.size()-1),t("View"),t("Back"));break;}
            case READ:ui.message(c,message!=null&&message.voice?v("Voice message"):t("Picture msg"),readText(),scroll,t(message!=null&&message.status.equals("Download available")?"Download":message!=null&&message.status.equals("Draft")?"Edit":"View"),t("More"));break;
            case READ_MORE:ui.list(c,t("More"),tr("View","Copy to draft","Delete message","Close pending result"),Math.min(row,3),t("Select"),t("Back"));break;
            case VALIDITY:case DOWNLOAD:case FILTER:case APPROVE:drawPolicy(c);break;
            case SETTINGS:ui.list(c,t("Picture message"),Arrays.asList(label("MMS profile"),label("Auto download"),t("Text layout"),
                    t("Message size"),t("Drafts"),t("Inbox"),label("Picture scaling"),label("Creation mode"),
                    label("Accept messages"),label("Validity period")),Math.min(row,9),t("Select"),t("Back"));break;
            case PROFILE:ui.message(c,t("MMS profile"),"Android carrier profile\nSIM: "+SubscriptionManager.getDefaultSmsSubscriptionId()+"\nUses the selected SIM's carrier MMS provisioning.\nNo local MMS server is configured.\nSelect to open Android APN settings.",0,t("Select"),t("Back"));break;
            case LAYOUT:case RESIZE:case CREATION:drawChoices(c);break;
            case IMPORT_CONFIRM:ui.message(c,t("Creation mode"),"Picture exceeds 640 x 480. Some phones may not display it. Add anyway?",0,t("Yes"),t("No"));break;
            case SIZE:ui.list(c,t("Message size"),Arrays.asList("100 KB","300 KB","600 KB"),Math.min(row,2),t("Select"),t("Back"));break;
            case NOTICE:ui.message(c,t("Picture msg"),notice,scroll,t("OK"),t("Back"));break;
            case DELETE:ui.message(c,t("Delete message"),t("Delete message?"),0,t("Yes"),t("No"));break;
            case EXIT:ui.messageExit(c,Math.min(row,2),t("Select"),t("Back"));break;
            case TEMPLATES:case BUSY:ui.message(c,t("Picture msg"),t("Please wait"),0,"","");break;
        }
    }
    private int encodedSize(){if(message==null)return 0;return (message.payloadBytes()+1023)/1024;}
    private Bitmap picture(){
        MmsMessage.Slide s=current();
        if(!MmsPicture.hasPicture(s))return null;
        if(picture==null){
            try{picture=decode(s.media,720);}
            catch(IOException invalid){return null;}
        }
        return picture;
    }
    private void composer(Canvas c)throws IOException{
        String left=tool==-1?(templateEdit?"Save":"Continue"):"Select";
        composerView.draw(c,message,slide,tool,picture(),t(left),t("More"));
    }
    static Bitmap decode(byte[] bytes,int edge)throws IOException{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(o.outWidth<=0||o.outHeight<=0||o.outWidth>12000||o.outHeight>12000||((long)o.outWidth*o.outHeight)>40000000)throw new IOException("Image dimensions exceed safety limit");o.inJustDecodeBounds=false;o.inSampleSize=1;while(o.outWidth/o.inSampleSize>edge||o.outHeight/o.inSampleSize>edge)o.inSampleSize*=2;Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(b==null)throw new IOException("Image could not be decoded");return b;}
    private String readText(){if(message==null)return "";StringBuilder out=new StringBuilder();out.append(message.sender.isEmpty()?message.recipient:message.sender).append('\n').append(message.subject).append('\n').append(message.status).append('\n');if(message.declaredSize>0)out.append((message.declaredSize+1023)/1024).append(" KB\n");if(!message.error.isEmpty())out.append(message.error).append('\n');for(MmsMessage.Slide s:message.slides){out.append(s.text).append('\n');if(s.audio.length>0)out.append(s.audioMime).append(" · ").append((s.audio.length+1023)/1024).append(" KB\n");if(s.media.length>0)out.append(s.mime).append(" · ").append((s.media.length+1023)/1024).append(" KB\n");}if(message.status.equals("Download available"))out.append("Download uses mobile carrier data only after you select Download.");return out.toString();}
    private void edit(Page target,String text,boolean numeric,int max){back=page;page=target;editor.maximum=max;editor.numeric=numeric;editor.set(text);}
    private void preview(){
        if(current()==null||!active)return;
        previewBack=page==Page.READ||page==Page.READ_MORE?Page.READ:Page.COMPOSE;
        page=Page.PREVIEW;
        slide=0;
        startSlide();
    }
    private void stopPreview(){
        playing=startOnLoad=false;
        main.removeCallbacks(tick);
        previewView.stop();
    }
    private void startSlide(){
        stopPreview();
        picture=null;
        if(!active||destroyed||page!=Page.PREVIEW||current()==null)return;
        playing=true;
        main.postDelayed(tick,current().durationMs());
        previewView.play(MmsPicture.sound(current()),()->{
            stopPreview();
            note("This audio attachment cannot be played on this Android device.",Page.PREVIEW);
        });
    }
    private void advance(){
        if(!playing||!active||destroyed||page!=Page.PREVIEW)return;
        if(previewBack!=Page.SOUND&&slide+1<message.slides.size()){slide++;startSlide();}
        else stopPreview();
        ui.invalidate();
    }
    private void previewKey(int key,boolean previous,int repeat){
        if((key==LSK||key==SELECT)&&repeat!=0)return;
        if(previous||key==RSK||((key==LSK||key==SELECT)&&playing)){
            stopPreview();
            if(previewOnly)templates(templateKey);
            else page=previewBack;
        }else if(key==LEFT||key==RIGHT){
            if(previewBack==Page.SOUND)return;
            int count=message.slides.size();
            slide=(slide+count+(key==RIGHT?1:-1))%count;
            startSlide();
        }else if(key==LSK||key==SELECT){
            if(previewBack!=Page.SOUND)slide=0;
            startSlide();
        }
    }
    private String v(String key){return voiceLabels.text(key);}
    private List<String> soundRows(){
        List<String> rows=new ArrayList<>(Arrays.asList(v("From recorder"),v("From file")));
        if(current()!=null&&MmsPicture.sound(current()).length!=0){
            rows.add(v("Play"));rows.add(v("Remove"));
        }
        return rows;
    }
    private void soundAction(){page=Page.SOUND;row=0;}
    private int maximum(){return preferences.getInt("maximum",300*1024);}
    private void beginVoice(){
        if(!editable()||current()==null)return;
        try{
            int bytes=VoiceClip.capacity(message,slide,maximum());
            page=Page.VOICE;voice.open(newVoice,bytes);
        }catch(IOException invalid){note(invalid.getMessage(),Page.COMPOSE);}
    }
    private void attachVoice(byte[] clip,boolean saveOnly){
        if(!editable()||page!=Page.VOICE||current()==null)return;
        final boolean first=newVoice;
        final MmsMessage original=message;
        final MmsMessage next;
        try{next=VoiceClip.attach(message,slide,clip,maximum());}
        catch(IOException invalid){note(invalid.getMessage(),Page.VOICE);return;}
        if(templateEdit){voice.reset();message=next;picture=null;page=Page.COMPOSE;return;}
        // Keep the previous slide and the reviewed take until the private write succeeds.
        int token=++epoch;
        page=Page.BUSY;reviewPresented=false;
        worker.execute(()->{
            try{
                MmsStore store=MmsBackend.store(ui.activity);
                if(first)store.saveDraft(next,true);
                else if(!store.replaceAudio(original,next)){
                    main.post(()->{
                        if(token!=epoch||destroyed)return;
                        voice.reset();proposed=next;message=null;page=Page.VOICE_COPY;ui.invalidate();
                    });
                    return;
                }
                main.post(()->{
                    if(token!=epoch||destroyed)return;
                    voice.reset();message=next;newVoice=false;picture=null;page=Page.COMPOSE;
                    if(first){
                        if(saveOnly){drafts=true;refresh();return;}
                        if(message.recipient.isEmpty()){row=0;page=Page.ADDRESS;}
                        else edit(Page.NUMBER,message.recipient,true,21);
                    }
                    ui.invalidate();
                });
            }catch(IOException|RuntimeException problem){
                main.post(()->{
                    if(token==epoch&&!destroyed)note("Cannot save this recording. Check draft storage.",Page.VOICE);
                });
            }
        });
    }
    private void lookup(){
        page=Page.CONTACTS;contacts.open();
    }
    private void finishLookup(String number){
        if(!active||page!=Page.CONTACTS)return;
        contacts.close();page=Page.NUMBER;
        if(number!=null){
            if(MmsMessage.recipient(number))editor.set(number);
            else note("Choose a phone number with up to 20 digits.",Page.NUMBER);
        }
        ui.invalidate();
    }
    /** Focus changes and overlays can hide the recorder without pausing the Activity. */
    public void interruptVoice(){voice.interrupt();}
    private void composeKey(int key,int unicode,int repeat,boolean previous){
        if(!editable()){page=Page.READ;return;}
        if(previous){page=Page.EXIT;row=0;}
        else if(key==RSK||key==MENU){page=Page.MORE;row=0;}
        else if(key==LEFT||key==RIGHT){
            if(tool>=0)tool=(tool+(key==RIGHT?1:5))%6;
            else{
                slide=Math.max(0,Math.min(message.slides.size()-1,slide+(key==RIGHT?1:-1)));
                picture=null;
                if(tool==-2&&!MmsPicture.hasPicture(current()))tool=-1;
            }
        }else if(key==DOWN){
            if(tool==-2)tool=-1;
            else if(tool==-1)tool=0;
        }else if(key==UP){
            if(tool>=0)tool=-1;
            else if(MmsPicture.hasPicture(current()))tool=-2;
        }else if(key==LSK&&tool==-1){
            if(templateEdit)titleEditor();
            else edit(Page.NUMBER,message.recipient,true,21);
        }else if(key==SELECT||key==LSK){
            switch(tool){
                case -2:case 0:
                    if(MmsPicture.hasPicture(current())){page=Page.PICTURE;row=0;}
                    else pick(false);
                    break;
                case 1:page=Page.SLIDE;row=0;break;
                case 2:soundAction();break;
                case 3:if(repeat==0)capture();break;
                case -1:case 4:edit(Page.TEXT,current().text,false,MmsMessage.MAX_TEXT);break;
                case 5:preview();break;
            }
        }else if(unicode>=32){
            tool=-1;
            edit(Page.TEXT,current().text,false,MmsMessage.MAX_TEXT);
            editor.key(key,unicode,repeat);
        }
    }
    private void editorKey(int key,int unicode,int repeat,boolean previous,boolean select){
        if(previous||key==RSK){page=back;return;}
        if(!select){editor.key(key,unicode,repeat);return;}
        if(!editable()||repeat!=0)return;
        switch(page){
            case TEXT:current().text=editor.text;tool=-1;break;
            case NUMBER:
                if(templateEdit)return;
                if(!MmsMessage.recipient(editor.text)){note("Enter one phone number (optional leading +).",Page.NUMBER);return;}
                message.recipient=editor.text;break;
            case SUBJECT:message.subject=editor.text;break;
            case TEMPLATE_TITLE:saveTemplate();return;
            case DURATION:
                try{MmsPicture.duration(current(),Integer.parseInt(editor.text));}
                catch(IllegalArgumentException invalid){note("Duration must be between 1 and 60 seconds.",Page.DURATION);return;}
                break;
            default:return;
        }
        persist(page==Page.NUMBER?Page.REVIEW:Page.COMPOSE);
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed||!active)return false;
        boolean select=key==SELECT||key==LSK,previous=key==BACK||key==END;
        if(policyPage(page)||page==Page.APPROVE){
            policyKey(key,repeat,previous,select);ui.invalidate();return true;
        }
        if(page==Page.BUSY){
            if((previous||key==RSK)&&message==null&&(previewOnly||!templateKey.isEmpty()))templates(templateKey);
            return true;
        }
        // Results normally precede input. If Android lost one, allow another attempt
        // and never let a late photo target a slide the user has since changed.
        if(!attachmentId.isEmpty()){
            if(repeat!=0)return true;
            clearAttachment();
        }
        if(page==Page.VOICE_COPY){
            if(repeat!=0)return true;
            if(key==LSK&&proposed!=null){
                message=proposed;proposed=null;
                message.id=UUID.randomUUID().toString();message.created=System.currentTimeMillis();
                persist(Page.COMPOSE,true);
            }else if(previous||key==RSK||key==SELECT){
                proposed=null;drafts=true;refresh();
            }
            ui.invalidate();return true;
        }
        if(page==Page.VOICE){voice.key(key,repeat);return true;}
        if(page==Page.CONTACTS){contacts.key(key,unicode,repeat);return true;}
        if(page==Page.ADDRESS){
            if(previous||key==RSK)page=Page.COMPOSE;
            else if(key==UP||key==DOWN)row=1-row;
            else if(select&&repeat==0){
                int method=row;
                edit(Page.NUMBER,message.recipient,true,21);
                if(method==0)lookup();
            }
            ui.invalidate();return true;
        }
        if(page==Page.NUMBER&&key==RSK){
            if(repeat==0)lookup();
            ui.invalidate();return true;
        }
        if(page==Page.TEXT||page==Page.NUMBER||page==Page.SUBJECT||page==Page.DURATION||page==Page.TEMPLATE_TITLE){
            editorKey(key,unicode,repeat,previous,select);ui.invalidate();return true;
        }
        if(page==Page.NOTICE){
            if(select||previous||key==RSK){
                if(noticeBack==Page.TEMPLATES)templates(templateKey);
                else page=noticeBack;
            }else if(key==DOWN)scroll++;else if(key==UP)scroll=Math.max(0,scroll-1);
            ui.invalidate();return true;
        }
        if(page==Page.PREVIEW){previewKey(key,previous,repeat);ui.invalidate();return true;}
        if(previewOnly)return true;
        if(page==Page.COMPOSE){composeKey(key,unicode,repeat,previous);ui.invalidate();return true;}
        if(page==Page.IMPORT_CONFIRM){
            if(previous||key==RSK){proposed=null;page=Page.COMPOSE;}
            else if(select&&repeat==0&&proposed!=null){
                MmsMessage next=proposed;proposed=null;
                if(templateEdit){message=next;picture=null;page=Page.COMPOSE;}
                else job(()->{MmsBackend.store(ui.activity).saveDraft(next,false);return ()->message=next;},Page.COMPOSE);
            }
            ui.invalidate();return true;
        }
        if(page==Page.CREATION&&key==RSK){
            note("Pictures over 640 x 480 after scaling: Unlimited allows them, Alert asks first, Limited refuses them. Message size limits still apply.",Page.CREATION);
            return true;
        }
        if(page==Page.READ&&key==RSK){page=Page.READ_MORE;row=0;ui.invalidate();return true;}
        if(previous||key==RSK){switch(page){case READ:refresh();break;case READ_MORE:page=Page.READ;break;case IMAGE_EDIT:page=Page.PICTURE;row=0;break;case MORE:case PICTURE:case SOUND:case SLIDE:case REVIEW:case EXIT:page=editable()?Page.COMPOSE:Page.READ;break;case DELETE:page=Page.READ;break;case RESIZE:case CREATION:case LAYOUT:closeChoices();break;case SIZE:page=back;break;case PROFILE:page=Page.SETTINGS;break;default:active=false;ui.exit();}ui.invalidate();return true;}
        int max=page==Page.MORE?(templateEdit?TEMPLATE_MORE:MORE).length-1:page==Page.SOUND?soundRows().size()-1:page==Page.SLIDE||page==Page.READ_MORE?3:page==Page.PICTURE?5:page==Page.SETTINGS?9:page==Page.RESIZE?3:page==Page.CREATION?2:page==Page.LAYOUT?1:page==Page.SIZE||page==Page.EXIT||page==Page.IMAGE_EDIT?2:page==Page.INBOX?Math.max(0,messages.size()-1):0;
        if(key==UP||key==DOWN){if(page==Page.READ)scroll=Math.max(0,scroll+(key==DOWN?1:-1));else row=Math.max(0,Math.min(max,row+(key==DOWN?1:-1)));ui.invalidate();return true;}
        if(key==CLEAR&&page==Page.READ){page=Page.DELETE;ui.invalidate();return true;}
        if(!select)return false;
        switch(page){
            case INBOX:if(messages.isEmpty()){open("MmsCompose",null);}else load(messages.get(Math.min(row,messages.size()-1)).id,Page.READ);break;
            case READ:if(message==null)break;if(message.status.equals("Download available")){String downloadId=message.id;if(enrollment())job(()->{new MmsOperations(MmsBackend.store(ui.activity),new MmsBackend(ui.activity)).download(downloadId);return loaded(downloadId);},Page.READ);}else if(editable()){page=Page.COMPOSE;}else if(!message.slides.isEmpty())preview();else note(readText(),Page.READ);break;
            case MORE:more();break;
            case READ_MORE:if(message==null)break;if(row==0){if(!message.slides.isEmpty())preview();else note(readText(),Page.READ);}else if(row==1){if(message.slides.isEmpty()){note("No decoded content is available to copy.",Page.READ);break;}message=message.copy();message.id=UUID.randomUUID().toString();message.created=System.currentTimeMillis();message.incoming=false;message.pending=false;message.token="";message.transaction="";message.location="";message.raw=new byte[0];message.status="Draft";message.error="";persist(Page.COMPOSE,true);}else if(row==2)page=Page.DELETE;else{String id=message.id,token=message.token;job(()->{new MmsOperations(MmsBackend.store(ui.activity),new MmsBackend(ui.activity)).abandon(id);if(MmsMessage.validId(token))MmsTransferProvider.revoke(ui.activity,token);return loaded(id);},Page.READ);}break;
            case SLIDE:slideAction();break;
            case PICTURE:pictureAction();break;
            case SOUND:
                if(repeat!=0||!editable()||current()==null)break;
                if(row==0)beginVoice();
                else if(row==1){page=Page.COMPOSE;pick(true);}
                else if(row==2){previewBack=Page.SOUND;page=Page.PREVIEW;startSlide();}
                else{MmsPicture.removeSound(current());message.voice=false;persist(Page.COMPOSE);}
                break;
            case IMAGE_EDIT:
                if(row==0)transform(true);
                else if(row==1)transform(false);
                else{MmsPicture.removePicture(current());tool=-1;persist(Page.COMPOSE);}
                break;
            case REVIEW:if(templateEdit||key!=LSK||repeat!=0||!reviewPresented||!editable())break;if(!enrollment())break;if(message.payloadBytes()>preferences.getInt("maximum",300*1024)){note("Message exceeds selected message-size limit.",Page.COMPOSE);break;}final String sendId=message.id;final long validity=MmsPolicy.seconds(preferences);job(()->{new MmsOperations(MmsBackend.store(ui.activity),new MmsBackend(ui.activity)).send(sendId,validity);return loaded(sendId);},Page.READ);break;
            case SETTINGS:switch(row){case 0:page=Page.PROFILE;break;case 1:choices(Page.DOWNLOAD,Page.SETTINGS);break;case 8:choices(Page.FILTER,Page.SETTINGS);break;case 9:choices(Page.VALIDITY,Page.SETTINGS);break;case 2:choices(Page.LAYOUT,Page.SETTINGS);break;case 6:choices(Page.RESIZE,Page.SETTINGS);break;case 7:choices(Page.CREATION,Page.SETTINGS);break;case 3:back=Page.SETTINGS;page=Page.SIZE;row=1;break;case 4:drafts=true;row=0;refresh();break;case 5:drafts=false;row=0;refresh();break;default:break;}break;
            case PROFILE:try{ui.activity.startActivity(new Intent(android.provider.Settings.ACTION_APN_SETTINGS));}catch(RuntimeException unavailable){note("Android carrier APN settings unavailable.",Page.PROFILE);}break;
            case RESIZE:preferences.edit().putInt("scaling",row).apply();closeChoices();break;
            case CREATION:preferences.edit().putInt("creation",row).apply();closeChoices();break;
            case LAYOUT:if(back==Page.SETTINGS){preferences.edit().putBoolean("textTop",row==1).apply();closeChoices();}else if(editable()){current().textTop=row==1;persist(Page.COMPOSE);}break;
            case SIZE:preferences.edit().putInt("maximum",new int[]{100,300,600}[row]*1024).apply();page=Page.SETTINGS;break;
            case DELETE:if(message!=null){String id=message.id;delete(id);}break;
            case EXIT:
                if(row==0){if(templateEdit)titleEditor();else persist(Page.INBOX);}
                else if(row==1){if(templateEdit)templates(templateKey);else delete(message.id);}
                else page=Page.COMPOSE;
                break;
            default:break;
        }ui.invalidate();return true;
    }
    private boolean enrollment(){if(MmsBackend.enrolled(ui.activity))return true;note("Complete messaging enrollment, then return and select Send or Download again.",Page.READ);Bundle b=new Bundle();b.putBoolean("mmsEnrollment",true);ui.open("Msg_Inbox",b);return false;}
    private void more(){
        if(!editable()){note("This message is read-only. Clear deletes it after confirmation.",Page.READ);return;}
        if(templateEdit&&row==0){titleEditor();return;}
        if(templateEdit&&row==6){preview();return;}
        switch(row){
            case 0:edit(Page.NUMBER,message.recipient,true,21);break;
            case 1:pick(false);break;
            case 2:soundAction();break;
            case 3:edit(Page.TEXT,current().text,false,MmsMessage.MAX_TEXT);break;
            case 4:page=Page.SLIDE;row=0;break;
            case 5:choices(Page.LAYOUT,Page.COMPOSE);break;
            case 6:edit(Page.SUBJECT,message.subject,false,120);break;
            case 7:persist(Page.COMPOSE);break;
            case 8:preview();break;
            case 9:page=Page.DELETE;break;
            case 10:titleEditor();break;
        }
    }
    private void slideAction(){if(!editable())return;if(row==3){edit(Page.DURATION,String.valueOf(current().seconds),true,2);return;}if(row==2){if(message.slides.size()==1){note("A message must contain at least one slide.",Page.COMPOSE);return;}message.slides.remove(slide);slide=Math.min(slide,message.slides.size()-1);}else{if(message.slides.size()>=MmsMessage.MAX_SLIDES){note("Maximum 20 slides.",Page.COMPOSE);return;}if(row==1)slide++;MmsMessage.Slide s=new MmsMessage.Slide();s.textTop=preferences.getBoolean("textTop",false);message.slides.add(slide,s);}persist(Page.COMPOSE);}
    private void pictureAction(){if(!editable())return;switch(row){case 0:pick(false);break;case 1:edit(Page.DURATION,String.valueOf(current().seconds),true,2);break;case 2:transform(true);break;case 3:transform(false);break;case 4:page=Page.IMAGE_EDIT;row=0;break;case 5:BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(current().media,0,current().media.length,o);note(o.outWidth+"x"+o.outHeight+"\n"+(current().media.length+1023)/1024+" KB\n"+current().mime,Page.PICTURE);break;default:break;}}
    private void transform(boolean rotate){
        boolean draft=!templateEdit;
        MmsMessage next=message.copy();
        MmsMessage.Slide s=next.slides.get(slide);
        int maximum=preferences.getInt("maximum",300*1024);
        job(()->{
            Bitmap source=decode(s.media,1600),result=null;
            try{
                if(rotate){
                    Matrix matrix=new Matrix();matrix.postRotate(90);
                    result=Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),matrix,false);
                }else{
                    float ratio=Math.min(160f/Math.max(source.getWidth(),source.getHeight()),1f);
                    result=Bitmap.createScaledBitmap(source,Math.max(1,(int)(source.getWidth()*ratio)),
                            Math.max(1,(int)(source.getHeight()*ratio)),true);
                }
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                if(!result.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Picture conversion failed");
                s.media=out.toByteArray();s.mime="image/jpeg";s.name="";
            }finally{
                if(result!=null&&result!=source)result.recycle();
                source.recycle();
            }
            if(next.payloadBytes()>Math.min(maximum,MmsMessage.MAX_BYTES))
                throw new IOException("Picture exceeds selected message-size limit");
            if(draft)MmsBackend.store(ui.activity).saveDraft(next,false);
            return ()->message=next;
        },Page.COMPOSE);
    }
    private void pick(boolean audio){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(audio?"audio/*":"image/*")
                .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        requestAttachment(intent,audio?PICK_AUDIO:PICK_IMAGE);
    }
    private void capture(){
        Intent intent=new Intent().setClassName(ui.activity,"dev.k770.nativeui.imaging.NativeCameraActivity")
                .putExtra("mms-photo",true);
        requestAttachment(intent,CAMERA_BASE|(cameraSequence++&255));
    }
    private void requestAttachment(Intent intent,int request){
        if(!editable()||current()==null||!attachmentId.isEmpty())return;
        attachmentId=message.id;attachmentSlide=slide;attachmentRequest=request;
        try{ui.activity.startActivityForResult(intent,request);}
        catch(RuntimeException unavailable){
            clearAttachment();
            note(cameraRequest(request)?"Camera unavailable.":"Android document picker unavailable.",Page.COMPOSE);
        }
    }
    private void clearAttachment(){
        deferredPicker=null;attachmentId="";attachmentSlide=-1;attachmentRequest=0;
    }
    @Override public void activityResult(int request,int result,Intent data){
        if(destroyed||request!=attachmentRequest||attachmentId.isEmpty()||deferredPicker!=null)return;
        Uri uri=result==Activity.RESULT_OK&&data!=null?data.getData():null;
        if(page==Page.BUSY&&message==null&&uri!=null){deferredPicker=new Intent().setData(uri);return;}
        String id=attachmentId;int index=attachmentSlide;
        clearAttachment();
        if(uri==null||!editable()||!id.equals(message.id)||index<0||index>=message.slides.size())return;
        boolean camera=cameraRequest(request),image=camera||request==PICK_IMAGE;
        if(camera&&page!=Page.COMPOSE)return;
        if(!"content".equals(uri.getScheme())||uri.getAuthority()==null||uri.getAuthority().isEmpty()){
            note(camera?"Camera picture unavailable.":"Choose a document from Android's document picker.",Page.COMPOSE);
            return;
        }
        boolean draft=!templateEdit;
        MmsMessage original=message.copy();
        // Default camera copies to VGA, respecting the user's explicit picture scaling choice.
        int mode=camera?MmsPicture.scaling(preferences.getInt("scaling",1)):image?scaling():0;
        int creationMode=creation();
        int maximum=preferences.getInt("maximum",300*1024);
        job(()->{
            ContentResolver resolver=ui.activity.getContentResolver();
            String mime=resolver.getType(uri);
            if(!MmsPdu.allowed(mime)||!mime.startsWith(image?"image/":"audio/"))
                throw new IOException("Attachment type not supported");
            byte[] bytes;
            try(InputStream in=resolver.openInputStream(uri)){
                if(in==null)throw new IOException("Attachment unavailable");
                bytes=MmsStore.bounded(in,MmsPicture.sourceLimit(mode));
            }
            if(bytes.length==0)throw new IOException("Attachment is empty");
            MmsPicture.Decision decision=MmsPicture.Decision.ACCEPT;
            if(image){
                BitmapFactory.Options o=new BitmapFactory.Options();
                o.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);
                MmsPicture plan=new MmsPicture(o.outWidth,o.outHeight,mode);
                if(!mime.equals(o.outMimeType))throw new IOException("Picture type does not match document");
                decision=plan.decision(creationMode);
                if(decision==MmsPicture.Decision.BLOCK)
                    throw new IOException("Limited mode requires pictures up to 640 x 480. Enable picture scaling or choose a smaller picture.");
                if(plan.resize)bytes=scaledCopy(bytes,mime,plan);
                else decode(bytes,720).recycle();
            }
            MmsMessage next=MmsPicture.attach(original,index,mime,bytes,maximum);
            if(decision==MmsPicture.Decision.CONFIRM)return ()->{proposed=next;page=Page.IMPORT_CONFIRM;};
            if(draft)MmsBackend.store(ui.activity).saveDraft(next,false);
            return ()->message=next;
        },Page.COMPOSE);
    }
    private static byte[] scaledCopy(byte[] bytes,String mime,MmsPicture plan)throws IOException{
        if("image/gif".equals(mime))throw new IOException("GIF cannot be scaled. Choose another picture or switch picture scaling off.");
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inSampleSize=plan.sample;
        Bitmap source=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o),result=null;
        if(source==null)throw new IOException("Image could not be decoded");
        try{
            if(source.getWidth()<plan.width||source.getHeight()<plan.height)
                throw new IOException("Picture could not be scaled without enlargement");
            result=Bitmap.createScaledBitmap(source,plan.width,plan.height,true);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            Bitmap.CompressFormat format="image/png".equals(mime)?Bitmap.CompressFormat.PNG:Bitmap.CompressFormat.JPEG;
            if(!result.compress(format,85,out))throw new IOException("Picture conversion failed");
            return out.toByteArray();
        }finally{
            if(result!=null&&result!=source)result.recycle();
            source.recycle();
        }
    }
    @Override public void pause(){
        reviewPresented=false;
        stopPreview();
        approvalDrawn=false;voice.interrupt();contacts.pause();
        if(active&&!newVoice&&!templateEdit&&page!=Page.VOICE&&page!=Page.BUSY&&!cameraRequest(attachmentRequest)&&editable()){
            if(page==Page.TEXT)current().text=editor.text;
            else if(page==Page.SUBJECT)message.subject=editor.text;
            else if(page==Page.NUMBER&&MmsMessage.recipient(editor.text))message.recipient=editor.text;
            final MmsMessage snapshot=message.copy();
            worker.execute(()->{
                try{MmsBackend.store(ui.activity).saveDraft(snapshot,false);}
                catch(IOException ignored){}
            });
        }
        active=false;
    }
    @Override public void resume(){
        if(destroyed)return;
        active=true;
        if(page==Page.CONTACTS)contacts.resume();
        if(page==Page.TEMPLATES){templates(templateKey);return;}
        if(page==Page.PREVIEW&&!previewOnly){stopPreview();page=previewBack;}
        if(page==Page.READ&&message!=null&&message.pending)load(message.id,Page.READ);
        ui.invalidate();
    }
    @Override public void destroy(){
        pause();destroyed=true;epoch++;voice.destroy();contacts.destroy();
        worker.shutdown();main.removeCallbacksAndMessages(null);
        if(picture!=null)picture.recycle();
        picture=null;
    }
    @Override public Bundle save(){
        Bundle b=new Bundle();
        b.putInt("acceptMask",acceptMask);b.putBoolean("direct",direct);b.putString("page",page.name());b.putString("back",back.name());
        b.putInt("slide",slide);b.putInt("tool",tool);b.putInt("row",row);b.putBoolean("drafts",drafts);
        b.putInt("cameraSequence",cameraSequence);
        if(newVoice&&page!=Page.BUSY){
            b.putBoolean("newVoice",true);b.putString("recipient",message.recipient);
            return b;
        }
        if(previewOnly||templateEdit||!templateKey.isEmpty()){
            b.putString("pictureTemplate",templateKey);b.putLong("revision",revision);
            b.putBoolean("previewOnly",previewOnly);b.putBoolean("templateEdit",templateEdit);
            b.putString("title",templateTitle);
        }else{
            // A second recreation can interrupt load() before it binds the restored draft.
            if(page==Page.BUSY&&message==null&&cameraRequest(attachmentRequest)){
                b.putString("id",attachmentId);
                if(deferredPicker!=null)b.putString("cameraUri",deferredPicker.getData().toString());
            }else b.putString("id",message==null?"":message.id);
            b.putBundle("editor",editor.save());
            b.putString("attachmentId",attachmentId);b.putInt("attachmentSlide",attachmentSlide);
            b.putInt("attachmentRequest",attachmentRequest);
        }
        return b;
    }
    @Override public void restore(Bundle b){
        if(b==null||destroyed)return;
        voice.reset();contacts.close();newVoice=false;
        if(b.getBoolean("newVoice")){
            Bundle args=new Bundle();args.putBoolean("voice",true);
            args.putString("recipient",b.getString("recipient",""));open("MmsCompose",args);return;
        }
        stopPreview();epoch++;message=null;proposed=null;picture=null;clearAttachment();
        cameraSequence=b.getInt("cameraSequence");
        templateKey=templateTitle="";previewOnly=templateEdit=false;revision=0;
        direct=b.getBoolean("direct");reviewPresented=false;active=true;
        slide=Math.max(0,Math.min(MmsMessage.MAX_SLIDES-1,b.getInt("slide")));
        tool=Math.max(-2,Math.min(5,b.getInt("tool",-1)));row=0;
        drafts=b.getBoolean("drafts");attachmentId=b.getString("attachmentId","");
        attachmentSlide=b.getInt("attachmentSlide",-1);attachmentRequest=b.getInt("attachmentRequest",0);
        if(b.containsKey("pictureTemplate")){
            // A recreation can reopen a template, never repeat Use, Save, or playback.
            if(Page.TEMPLATES.name().equals(b.getString("page"))||!b.getBoolean("previewOnly")&&!b.getBoolean("templateEdit")){
                templateKey=b.getString("pictureTemplate","");page=Page.TEMPLATES;
            }else openTemplate(b,true);
            return;
        }
        String id=b.getString("id","");
        editor.restore(b.getBundle("editor"));
        Page restored;
        try{
            restored=Page.valueOf(b.getString("page","INBOX"));
            back=Page.valueOf(b.getString("back","COMPOSE"));
        }catch(IllegalArgumentException bad){restored=Page.INBOX;}
        if(restored==Page.APPROVE)restored=Page.DOWNLOAD;
        if(policyPage(restored)){
            choices(restored,Page.SETTINGS);
            row=Math.max(0,Math.min(options().length-1,b.getInt("row")));
            acceptMask=b.getInt("acceptMask",acceptMask)&3;
            return;
        }
        if(restored==Page.BUSY&&cameraRequest(attachmentRequest)&&id.equals(attachmentId)){
            restored=Page.COMPOSE;
            if(b.containsKey("cameraUri"))deferredPicker=new Intent().setData(Uri.parse(b.getString("cameraUri")));
        }
        if(restored==Page.IMPORT_CONFIRM||restored==Page.VOICE)restored=Page.COMPOSE;
        if(restored==Page.CONTACTS)restored=Page.NUMBER;
        if(restored==Page.VOICE_COPY){drafts=true;restored=Page.INBOX;}
        if(back==Page.VOICE||back==Page.CONTACTS)back=Page.COMPOSE;
        if(restored==Page.REVIEW||restored==Page.BUSY||restored==Page.PREVIEW||restored==Page.DELETE
                ||restored==Page.EXIT||restored==Page.NOTICE)restored=Page.READ;
        if(restored==Page.INBOX)refresh();
        else if(MmsMessage.validId(id))load(id,restored);
        else if(restored==Page.RESIZE||restored==Page.CREATION||restored==Page.LAYOUT&&back==Page.SETTINGS)
            choices(restored,Page.SETTINGS);
        else if(restored==Page.SETTINGS||restored==Page.PROFILE||restored==Page.SIZE)page=restored;
        else refresh();
    }
}
