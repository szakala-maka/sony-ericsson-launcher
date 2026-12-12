package dev.k770.nativeui.mms;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.telephony.SubscriptionManager;
import dev.k770.nativeui.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Original picture-message local workflow on shared Sony Canvas primitives. */
public final class SonyMmsApp implements SonyApp {
    public static final int PICK_IMAGE=7770,PICK_AUDIO=7771;
    private enum Page {COMPOSE,MORE,SLIDE,PICTURE,IMAGE_EDIT,TEXT,NUMBER,SUBJECT,DURATION,REVIEW,INBOX,READ,READ_MORE,SETTINGS,PROFILE,LAYOUT,RESIZE,CREATION,IMPORT_CONFIRM,SIZE,NOTICE,DELETE,BUSY,PREVIEW,EXIT}
    private final SonyUi ui;private final SonyEditor editor=new SonyEditor();private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"sony-mms-ui");t.setDaemon(true);return t;});
    private final Paint paint=new Paint();private final SharedPreferences preferences;
    private Page page=Page.INBOX,back=Page.INBOX,noticeBack=Page.INBOX;private String notice="";private MmsMessage message;private List<MmsMessage> messages=new ArrayList<>();
    private int row,slide,tool,scroll,epoch;private boolean active,destroyed,drafts,reviewPresented;private String attachmentId="";private int attachmentSlide=-1,attachmentRequest;private Intent deferredPicker;private Bitmap picture;
    private android.media.MediaPlayer audio;
    private MmsMessage proposed;
    private boolean direct;
    private static Page setting(String id){
        switch(id){
            case "Msg_Sett_Unified_ResizeMode":return Page.RESIZE;
            case "Msg_Sett_Unified_Layout":return Page.LAYOUT;
            case "Msg_Sett_Unified_CreationMode":return Page.CREATION;
            default:return null;
        }
    }
    private int scaling(){return MmsPicture.scaling(preferences.getInt("scaling",0));}
    private int creation(){return MmsPicture.creation(preferences.getInt("creation",1));}
    private int checked(Page target){
        if(target==Page.RESIZE)return scaling();
        if(target==Page.CREATION)return creation();
        return (back==Page.COMPOSE&&current()!=null?current().textTop:preferences.getBoolean("textTop",false))?1:0;
    }
    private void choices(Page target,Page from){page=target;back=from;row=checked(target);}
    private void closeChoices(){
        if(direct){active=false;ui.exit();return;}
        row=page==Page.RESIZE?6:page==Page.CREATION?7:2;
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
    private final Runnable tick=new Runnable(){@Override public void run(){if(active&&page==Page.PREVIEW&&message!=null&&!message.slides.isEmpty()){slide=(slide+1)%message.slides.size();picture=null;playAudio();ui.invalidate();main.postDelayed(this,current().seconds*1000L);}}};
    public SonyMmsApp(SonyUi ui){this.ui=ui;preferences=ui.activity.getSharedPreferences("sony-mms-ui",Context.MODE_PRIVATE);editor.sentenceCase=true;editor.hashSeparators=true;}
    @Override public String appId(){return "mms";}
    @Override public boolean open(String id,Bundle args){
        Page target=setting(id);
        if(target==null&&!Arrays.asList("Msg_Sett_MMS","Msg_Sett_MMS_Profile","MmsCompose","MmsInbox","MmsRead").contains(id))return false;
        main.removeCallbacks(tick);stopAudio();message=null;messages.clear();drafts=false;reviewPresented=false;
        active=true;epoch++;row=slide=tool=scroll=0;picture=null;deferredPicker=null;attachmentId="";attachmentSlide=-1;
        proposed=null;direct=target!=null;
        if(direct){choices(target,Page.SETTINGS);return true;}
        if(id.equals("Msg_Sett_MMS")){page=Page.SETTINGS;return true;}if(id.equals("Msg_Sett_MMS_Profile")){page=Page.PROFILE;return true;}
        if(id.equals("MmsCompose")){
            String draft=args==null?null:args.getString("draft");
            if(MmsMessage.validId(draft)){load(draft,Page.COMPOSE);return true;}
            message=new MmsMessage();message.voice=args!=null&&args.getBoolean("voice");
            String to=args==null?"":args.getString("recipient","");
            if(MmsMessage.recipient(to))message.recipient=to;
            MmsMessage.Slide s=new MmsMessage.Slide();
            s.textTop=preferences.getBoolean("textTop",false);
            String body=args==null?"":args.getString("body","");
            if(!message.voice&&body.length()<=MmsMessage.MAX_TEXT)s.text=body;
            message.slides.add(s);persist(Page.COMPOSE,true);return true;
        }
        if(id.equals("MmsRead")){load(args==null?"":args.getString("id",""),Page.READ);return true;}
        drafts=args!=null&&args.getBoolean("drafts");refresh();return true;
    }
    private String t(String s){try{return ui.text(s);}catch(IOException missing){return s;}}
    private List<String> tr(String... values){List<String> out=new ArrayList<>();for(String v:values)out.add(t(v));return out;}
    private MmsMessage.Slide current(){if(message==null||message.slides.isEmpty())return null;slide=Math.max(0,Math.min(slide,message.slides.size()-1));return message.slides.get(slide);}
    private boolean editable(){return message!=null&&!message.incoming&&!message.pending&&message.status.equals("Draft");}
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
                    note(error,message==null?Page.INBOX:destination==Page.READ?Page.READ:editable()?Page.COMPOSE:Page.READ);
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
            case COMPOSE:case PREVIEW:composer(c);break;
            case MORE:composer(c);ui.popup(c,t("More"),tr("Send","Add picture","Add sound","Edit text","Slide","Layout","Subject","Save message","Preview","Delete message"),Math.min(row,9),null,t("Select"),t("Back"));break;
            case SLIDE:ui.list(c,t("Slide"),tr("Add before","Add after","Delete slide","Slide timing"),Math.min(row,3),t("Select"),t("Back"));break;
            case PICTURE:ui.list(c,t("Picture options"),tr("Replace","Timing","Rotate","Resize","Edit","Information"),Math.min(row,5),t("Select"),t("Back"));break;
            case IMAGE_EDIT:ui.list(c,t("Edit"),tr("Rotate","Resize","Remove"),Math.min(row,2),t("Select"),t("Back"));break;
            case TEXT:ui.messageEditor(c,editor,t("OK"),t("Cancel"));break;
            case NUMBER:ui.smallEditor(c,t("Phone number"),t("Number:"),editor,t("OK"),t("Cancel"),60185);break;
            case SUBJECT:ui.smallEditor(c,t("Subject"),"",editor,t("OK"),t("Cancel"));break;
            case DURATION:ui.smallEditor(c,t("Slide timing"),t("Duration (sec.):"),editor,t("OK"),t("Cancel"),60314);break;
            case REVIEW:ui.messageReview(c,message==null?"":message.recipient,t("Send"),t("Back"));ui.text(c,"MMS · "+encodedSize()+" KB",21,232,18,ui.artwork.color("Input_text"));reviewPresented=active;break;
            case INBOX:{List<String> rows=new ArrayList<>();for(MmsMessage m:messages)rows.add((m.incoming?m.sender:m.recipient).isEmpty()?m.subject.isEmpty()?t("(no recipient)"):m.subject:(m.incoming?m.sender:m.recipient));if(rows.isEmpty())ui.message(c,t(drafts?"Drafts":"Inbox"),t("No messages"),0,t("Write new"),t("Back"));else ui.list(c,t(drafts?"Drafts":"Inbox"),rows,Math.min(row,rows.size()-1),t("View"),t("Back"));break;}
            case READ:ui.message(c,t("Picture msg"),readText(),scroll,t(message!=null&&message.status.equals("Download available")?"Download":message!=null&&message.status.equals("Draft")?"Edit":"View"),t("More"));break;
            case READ_MORE:ui.list(c,t("More"),tr("View","Copy to draft","Delete message","Close pending result"),Math.min(row,3),t("Select"),t("Back"));break;
            case SETTINGS:ui.list(c,t("Picture message"),tr("MMS profile","Auto-download","Text layout","Message size","Drafts","Inbox","Picture scaling","Creation mode"),Math.min(row,7),t("Select"),t("Back"));break;
            case PROFILE:ui.message(c,t("MMS profile"),"Android carrier profile\nSIM: "+SubscriptionManager.getDefaultSmsSubscriptionId()+"\nUses the selected SIM's carrier MMS provisioning.\nNo local MMS server is configured.\nSelect to open Android APN settings.",0,t("Select"),t("Back"));break;
            case LAYOUT:case RESIZE:case CREATION:drawChoices(c);break;
            case IMPORT_CONFIRM:ui.message(c,t("Creation mode"),"Picture exceeds 640 x 480. Some phones may not display it. Add anyway?",0,t("Yes"),t("No"));break;
            case SIZE:ui.list(c,t("Message size"),Arrays.asList("100 KB","300 KB","600 KB"),Math.min(row,2),t("Select"),t("Back"));break;
            case NOTICE:ui.message(c,t("Picture msg"),notice,scroll,t("OK"),t("Back"));break;
            case DELETE:ui.message(c,t("Delete message"),t("Delete message?"),0,t("Yes"),t("No"));break;
            case EXIT:ui.messageExit(c,Math.min(row,2),t("Select"),t("Back"));break;
            case BUSY:ui.message(c,t("Picture msg"),t("Please wait"),0,"","");break;
        }
    }
    private int encodedSize(){if(message==null)return 0;return (message.payloadBytes()+1023)/1024;}
    private void composer(Canvas c)throws IOException{
        MmsMessage.Slide s=current();paint.setColor(Color.rgb(223,223,227));c.drawRect(0,29,240,290,paint);paint.setColor(Color.rgb(170,170,174));c.drawRect(0,30,240,55,paint);ui.centered(c,(slide+1)+" / "+(message==null?1:message.slides.size()),48,18,Color.WHITE);ui.text(c,encodedSize()+" KB",190,48,18,Color.WHITE);
        paint.setColor(Color.rgb(240,240,244));c.drawRect(5,60,231,251,paint);if(s!=null){if(s.mime.startsWith("image/")&&s.media.length>0){if(picture==null)picture=decode(s.media,720);if(picture!=null){float scale=Math.min(150f/picture.getWidth(),122f/picture.getHeight());int w=(int)(picture.getWidth()*scale),h=(int)(picture.getHeight()*scale),y=s.textTop?126:59;c.drawBitmap(picture,null,new Rect((231-w)/2,y,(231+w)/2,y+h),paint);}}
            else if(s.media.length>0)c.drawBitmap(ui.artwork.icon(62153),104,103,paint);
            int y=s.textTop?65:188;paint.setColor(Color.WHITE);c.drawRect(5,y,226,y+63,paint);paint.setColor(Color.BLACK);paint.setStyle(Paint.Style.STROKE);c.drawRect(5,y,226,y+63,paint);paint.setStyle(Paint.Style.FILL);List<String> lines=ui.wrap(s.text,22,214);for(int i=0;i<Math.min(2,lines.size());i++)ui.text(c,lines.get(i),9,y+24+i*29,22,Color.BLACK);
        }
        int[] icons={62151,62157,62153,62149,62155,62160};paint.setColor(Color.rgb(192,192,197));c.drawRect(0,254,240,290,paint);for(int i=0;i<6;i++)c.drawBitmap(ui.artwork.icon(icons[i]),5+i*40,256,paint);if(page!=Page.PREVIEW){paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.STROKE);c.drawRect(tool*40+2,255,tool*40+38,287,paint);paint.setStyle(Paint.Style.FILL);}ui.softkeys(c,t(page==Page.PREVIEW?"Stop":editable()?"Continue":"Back"),t("More"));
    }
    static Bitmap decode(byte[] bytes,int edge)throws IOException{BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(o.outWidth<=0||o.outHeight<=0||o.outWidth>12000||o.outHeight>12000||((long)o.outWidth*o.outHeight)>40000000)throw new IOException("Image dimensions exceed safety limit");o.inJustDecodeBounds=false;o.inSampleSize=1;while(o.outWidth/o.inSampleSize>edge||o.outHeight/o.inSampleSize>edge)o.inSampleSize*=2;Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,o);if(b==null)throw new IOException("Image could not be decoded");return b;}
    private String readText(){if(message==null)return "";StringBuilder out=new StringBuilder();out.append(message.sender.isEmpty()?message.recipient:message.sender).append('\n').append(message.subject).append('\n').append(message.status).append('\n');if(message.declaredSize>0)out.append((message.declaredSize+1023)/1024).append(" KB\n");if(!message.error.isEmpty())out.append(message.error).append('\n');for(MmsMessage.Slide s:message.slides){out.append(s.text).append('\n');if(s.media.length>0)out.append(s.mime).append(" · ").append((s.media.length+1023)/1024).append(" KB\n");}if(message.status.equals("Download available"))out.append("Download uses mobile carrier data only after you select Download.");return out.toString();}
    private void edit(Page target,String text,boolean numeric,int max){back=page;page=target;editor.maximum=max;editor.numeric=numeric;editor.set(text);}
    private void preview(){if(current()==null)return;page=Page.PREVIEW;main.removeCallbacks(tick);playAudio();main.postDelayed(tick,current().seconds*1000L);}
    private void stopAudio(){if(audio!=null){audio.release();audio=null;}}
    private void playAudio(){stopAudio();MmsMessage.Slide s=current();if(s==null||!s.mime.startsWith("audio/")||s.media.length==0)return;final byte[] data=s.media;try{android.media.MediaPlayer player=new android.media.MediaPlayer();audio=player;player.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());player.setDataSource(new android.media.MediaDataSource(){@Override public int readAt(long position,byte[] buffer,int offset,int size){if(position<0||position>=data.length)return -1;int n=Math.min(size,data.length-(int)position);System.arraycopy(data,(int)position,buffer,offset,n);return n;}@Override public long getSize(){return data.length;}@Override public void close(){}});player.setOnPreparedListener(p->{if(active&&page==Page.PREVIEW&&audio==p)p.start();});player.setOnErrorListener((p,what,extra)->{if(audio==p){stopAudio();note("This audio attachment cannot be played on this Android device.",editable()?Page.COMPOSE:Page.READ);}return true;});player.prepareAsync();}catch(RuntimeException failed){stopAudio();note("Audio preview unavailable on this device.",editable()?Page.COMPOSE:Page.READ);}}
    @Override public boolean key(int key,int unicode,int repeat){
        if(destroyed||!active)return false;if(page==Page.BUSY)return true;
        boolean select=key==SELECT||key==LSK,previous=key==BACK||key==END;
        if(page==Page.TEXT||page==Page.NUMBER||page==Page.SUBJECT||page==Page.DURATION){if(previous||key==RSK){page=back;ui.invalidate();return true;}if(select){if(!editable())return true;switch(page){case TEXT:current().text=editor.text;break;case NUMBER:if(!MmsMessage.recipient(editor.text)){note("Enter one phone number (optional leading +).",Page.NUMBER);return true;}message.recipient=editor.text;break;case SUBJECT:message.subject=editor.text;break;case DURATION:try{int n=Integer.parseInt(editor.text);if(n<1||n>60)throw new NumberFormatException();current().seconds=n;}catch(NumberFormatException invalid){note("Duration must be between 1 and 60 seconds.",Page.DURATION);return true;}break;default:break;}Page next=page==Page.NUMBER?Page.REVIEW:Page.COMPOSE;persist(next);}else editor.key(key,unicode,repeat);ui.invalidate();return true;}
        if(page==Page.NOTICE){if(select||previous||key==RSK)page=noticeBack;else if(key==DOWN)scroll++;else if(key==UP)scroll=Math.max(0,scroll-1);ui.invalidate();return true;}
        if(page==Page.PREVIEW){if(select||previous||key==RSK){main.removeCallbacks(tick);stopAudio();page=editable()?Page.COMPOSE:Page.READ;}else if(key==LEFT||key==RIGHT){slide=(slide+(key==RIGHT?1:message.slides.size()-1))%message.slides.size();picture=null;playAudio();}ui.invalidate();return true;}
        if(page==Page.COMPOSE){if(previous){if(editable()){page=Page.EXIT;row=0;}else page=Page.READ;}else if(key==RSK||key==MENU){page=Page.MORE;row=0;}else if(key==LEFT||key==RIGHT)tool=(tool+(key==RIGHT?1:5))%6;else if(key==UP||key==DOWN){slide=(slide+(key==DOWN?1:message.slides.size()-1))%message.slides.size();picture=null;}else if(key==LSK){if(editable())edit(Page.NUMBER,message.recipient,true,21);else page=Page.READ;}else if(key==SELECT){if(!editable()){preview();}else switch(tool){case 0:if(current().media.length>0&&current().mime.startsWith("image/")){page=Page.PICTURE;row=0;}else pick(false);break;case 1:page=Page.SLIDE;row=0;break;case 2:pick(true);break;case 3:persist(Page.COMPOSE);ui.open("Camera",null);break;case 4:edit(Page.TEXT,current().text,false,MmsMessage.MAX_TEXT);break;case 5:preview();break;default:break;}}else if(editable()&&unicode>=32){edit(Page.TEXT,current().text,false,MmsMessage.MAX_TEXT);editor.key(key,unicode,repeat);}ui.invalidate();return true;}
        if(page==Page.IMPORT_CONFIRM){
            if(previous||key==RSK){proposed=null;page=Page.COMPOSE;}
            else if(select&&repeat==0&&proposed!=null){
                MmsMessage next=proposed;proposed=null;
                job(()->{MmsBackend.store(ui.activity).saveDraft(next,false);return ()->message=next;},Page.COMPOSE);
            }
            ui.invalidate();return true;
        }
        if(page==Page.CREATION&&key==RSK){
            note("Pictures over 640 x 480 after scaling: Unlimited allows them, Alert asks first, Limited refuses them. Message size limits still apply.",Page.CREATION);
            return true;
        }
        if(page==Page.READ&&key==RSK){page=Page.READ_MORE;row=0;ui.invalidate();return true;}
        if(previous||key==RSK){switch(page){case READ:refresh();break;case READ_MORE:page=Page.READ;break;case IMAGE_EDIT:page=Page.PICTURE;row=0;break;case MORE:case PICTURE:case SLIDE:case REVIEW:case EXIT:page=editable()?Page.COMPOSE:Page.READ;break;case DELETE:page=Page.READ;break;case RESIZE:case CREATION:case LAYOUT:closeChoices();break;case SIZE:page=back;break;case PROFILE:page=Page.SETTINGS;break;default:active=false;ui.exit();}ui.invalidate();return true;}
        int max=page==Page.MORE?9:page==Page.SLIDE||page==Page.READ_MORE?3:page==Page.PICTURE?5:page==Page.SETTINGS?7:page==Page.RESIZE?3:page==Page.CREATION?2:page==Page.LAYOUT?1:page==Page.SIZE||page==Page.EXIT||page==Page.IMAGE_EDIT?2:page==Page.INBOX?Math.max(0,messages.size()-1):0;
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
            case IMAGE_EDIT:if(row==0)transform(true);else if(row==1)transform(false);else{current().media=new byte[0];current().mime="";current().name="";persist(Page.COMPOSE);}break;
            case REVIEW:if(key!=LSK||repeat!=0||!reviewPresented||!editable())break;if(!enrollment())break;if(message.payloadBytes()>preferences.getInt("maximum",300*1024)){note("Message exceeds selected message-size limit.",Page.COMPOSE);break;}final String sendId=message.id;job(()->{new MmsOperations(MmsBackend.store(ui.activity),new MmsBackend(ui.activity)).send(sendId);return loaded(sendId);},Page.READ);break;
            case SETTINGS:switch(row){case 0:page=Page.PROFILE;break;case 1:note("Off\nDownloads are always manual. Select Download on a received notification to use carrier data.",Page.SETTINGS);break;case 2:choices(Page.LAYOUT,Page.SETTINGS);break;case 6:choices(Page.RESIZE,Page.SETTINGS);break;case 7:choices(Page.CREATION,Page.SETTINGS);break;case 3:back=Page.SETTINGS;page=Page.SIZE;row=1;break;case 4:drafts=true;row=0;refresh();break;case 5:drafts=false;row=0;refresh();break;default:break;}break;
            case PROFILE:try{ui.activity.startActivity(new Intent(android.provider.Settings.ACTION_APN_SETTINGS));}catch(RuntimeException unavailable){note("Android carrier APN settings unavailable.",Page.PROFILE);}break;
            case RESIZE:preferences.edit().putInt("scaling",row).apply();closeChoices();break;
            case CREATION:preferences.edit().putInt("creation",row).apply();closeChoices();break;
            case LAYOUT:if(back==Page.SETTINGS){preferences.edit().putBoolean("textTop",row==1).apply();closeChoices();}else if(editable()){current().textTop=row==1;persist(Page.COMPOSE);}break;
            case SIZE:preferences.edit().putInt("maximum",new int[]{100,300,600}[row]*1024).apply();page=Page.SETTINGS;break;
            case DELETE:if(message!=null){String id=message.id;delete(id);}break;
            case EXIT:if(row==0){persist(Page.INBOX);}else if(row==1){String id=message.id;delete(id);}else page=Page.COMPOSE;break;
            default:break;
        }ui.invalidate();return true;
    }
    private boolean enrollment(){if(MmsBackend.enrolled(ui.activity))return true;note("Complete messaging enrollment, then return and select Send or Download again.",Page.READ);Bundle b=new Bundle();b.putBoolean("mmsEnrollment",true);ui.open("Msg_Inbox",b);return false;}
    private void more(){if(!editable()){note("This message is read-only. Clear deletes it after confirmation.",Page.READ);return;}switch(row){case 0:edit(Page.NUMBER,message.recipient,true,21);break;case 1:pick(false);break;case 2:pick(true);break;case 3:edit(Page.TEXT,current().text,false,MmsMessage.MAX_TEXT);break;case 4:page=Page.SLIDE;row=0;break;case 5:choices(Page.LAYOUT,Page.COMPOSE);break;case 6:edit(Page.SUBJECT,message.subject,false,120);break;case 7:persist(Page.COMPOSE);break;case 8:preview();break;case 9:page=Page.DELETE;break;default:break;}}
    private void slideAction(){if(!editable())return;if(row==3){edit(Page.DURATION,String.valueOf(current().seconds),true,2);return;}if(row==2){if(message.slides.size()==1){note("A message must contain at least one slide.",Page.COMPOSE);return;}message.slides.remove(slide);slide=Math.min(slide,message.slides.size()-1);}else{if(message.slides.size()>=MmsMessage.MAX_SLIDES){note("Maximum 20 slides.",Page.COMPOSE);return;}if(row==1)slide++;MmsMessage.Slide s=new MmsMessage.Slide();s.textTop=preferences.getBoolean("textTop",false);message.slides.add(slide,s);}persist(Page.COMPOSE);}
    private void pictureAction(){if(!editable())return;switch(row){case 0:pick(false);break;case 1:edit(Page.DURATION,String.valueOf(current().seconds),true,2);break;case 2:transform(true);break;case 3:transform(false);break;case 4:page=Page.IMAGE_EDIT;row=0;break;case 5:BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(current().media,0,current().media.length,o);note(o.outWidth+"x"+o.outHeight+"\n"+(current().media.length+1023)/1024+" KB\n"+current().mime,Page.PICTURE);break;default:break;}}
    private void transform(boolean rotate){MmsMessage next=message.copy();MmsMessage.Slide s=next.slides.get(slide);byte[] raw=s.media;job(()->{Bitmap b=decode(raw,1600);Bitmap result;if(rotate){Matrix matrix=new Matrix();matrix.postRotate(90);result=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),matrix,false);}else{float ratio=Math.min(160f/Math.max(b.getWidth(),b.getHeight()),1f);result=Bitmap.createScaledBitmap(b,Math.max(1,(int)(b.getWidth()*ratio)),Math.max(1,(int)(b.getHeight()*ratio)),true);}ByteArrayOutputStream out=new ByteArrayOutputStream();if(!result.compress(Bitmap.CompressFormat.JPEG,85,out))throw new IOException("Picture conversion failed");s.media=out.toByteArray();s.mime="image/jpeg";if(result!=b)result.recycle();b.recycle();MmsBackend.store(ui.activity).saveDraft(next,false);return ()->message=next;},Page.COMPOSE);}
    private void pick(boolean audio){if(!editable())return;attachmentId=message.id;attachmentSlide=slide;attachmentRequest=audio?PICK_AUDIO:PICK_IMAGE;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(audio?"audio/*":"image/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);try{ui.activity.startActivityForResult(i,audio?PICK_AUDIO:PICK_IMAGE);}catch(RuntimeException unavailable){attachmentId="";note("Android document picker unavailable.",Page.COMPOSE);}}
    @Override public void activityResult(int request,int result,Intent data){if(destroyed||request!=attachmentRequest||attachmentId.isEmpty())return;
        if(page==Page.BUSY&&message==null&&result==Activity.RESULT_OK&&data!=null){deferredPicker=data;return;}
        String id=attachmentId;int index=attachmentSlide;attachmentId="";attachmentSlide=-1;if(result!=Activity.RESULT_OK||data==null||data.getData()==null||message==null||!id.equals(message.id)||index<0||index>=message.slides.size()||!editable())return;Uri uri=data.getData();if(!"content".equals(uri.getScheme())){note("Choose a document from Android's document picker.",Page.COMPOSE);return;}
        MmsMessage original=message.copy();
        int mode=request==PICK_IMAGE?scaling():0,creationMode=creation();
        int maximum=preferences.getInt("maximum",300*1024);
        job(()->{
            ContentResolver resolver=ui.activity.getContentResolver();
            String mime=resolver.getType(uri);
            if(!MmsPdu.allowed(mime)||!mime.startsWith(request==PICK_IMAGE?"image/":"audio/"))
                throw new IOException("Attachment type not supported");
            byte[] bytes;
            try(InputStream in=resolver.openInputStream(uri)){
                if(in==null)throw new IOException("Attachment unavailable");
                bytes=MmsStore.bounded(in,MmsPicture.sourceLimit(mode));
            }
            if(bytes.length==0)throw new IOException("Attachment is empty");
            MmsPicture.Decision decision=MmsPicture.Decision.ACCEPT;
            if(request==PICK_IMAGE){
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
            MmsBackend.store(ui.activity).saveDraft(next,false);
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
    @Override public void pause(){reviewPresented=false;main.removeCallbacks(tick);stopAudio();if(active&&page!=Page.BUSY&&editable()){if(page==Page.TEXT)current().text=editor.text;else if(page==Page.SUBJECT)message.subject=editor.text;else if(page==Page.NUMBER&&MmsMessage.recipient(editor.text))message.recipient=editor.text;final MmsMessage snapshot=message.copy();worker.execute(()->{try{MmsBackend.store(ui.activity).saveDraft(snapshot,false);}catch(IOException ignored){}});}active=false;}
    @Override public void resume(){active=true;if(page==Page.PREVIEW)page=editable()?Page.COMPOSE:Page.READ;if(page==Page.READ&&message!=null&&message.pending)load(message.id,Page.READ);ui.invalidate();}
    @Override public void destroy(){pause();destroyed=true;epoch++;worker.shutdown();main.removeCallbacksAndMessages(null);if(picture!=null)picture.recycle();picture=null;}
    @Override public Bundle save(){Bundle b=new Bundle();b.putBoolean("direct",direct);b.putString("page",page.name());b.putString("back",back.name());b.putString("id",message==null?"":message.id);b.putInt("slide",slide);b.putInt("tool",tool);b.putInt("row",row);b.putBoolean("drafts",drafts);b.putBundle("editor",editor.save());b.putString("attachmentId",attachmentId);b.putInt("attachmentSlide",attachmentSlide);b.putInt("attachmentRequest",attachmentRequest);return b;}
    @Override public void restore(Bundle b){if(b==null)return;epoch++;message=null;proposed=null;direct=b.getBoolean("direct");reviewPresented=false;active=true;slide=Math.max(0,Math.min(19,b.getInt("slide")));tool=Math.max(0,Math.min(5,b.getInt("tool")));row=0;drafts=b.getBoolean("drafts");attachmentId=b.getString("attachmentId","");attachmentSlide=b.getInt("attachmentSlide",-1);attachmentRequest=b.getInt("attachmentRequest",0);String id=b.getString("id","");editor.restore(b.getBundle("editor"));Page restored;try{restored=Page.valueOf(b.getString("page","INBOX"));back=Page.valueOf(b.getString("back","COMPOSE"));}catch(IllegalArgumentException bad){restored=Page.INBOX;}if(restored==Page.IMPORT_CONFIRM)restored=Page.COMPOSE;if(restored==Page.REVIEW||restored==Page.BUSY||restored==Page.PREVIEW||restored==Page.DELETE||restored==Page.EXIT||restored==Page.NOTICE)restored=Page.READ;final Page destination=restored;if(destination==Page.INBOX)refresh();else if(MmsMessage.validId(id))load(id,destination);else if(destination==Page.RESIZE||destination==Page.CREATION||destination==Page.LAYOUT&&back==Page.SETTINGS)choices(destination,Page.SETTINGS);else if(destination==Page.SETTINGS||destination==Page.PROFILE||destination==Page.SIZE)page=destination;else refresh();}
}
