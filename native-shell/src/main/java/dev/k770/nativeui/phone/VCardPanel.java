package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.net.Uri;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import static dev.k770.nativeui.SonyApp.*;

/** A selection is a private snapshot. Only a drawn review can initiate an export. */
final class VCardPanel {
    interface Host {
        void finish(boolean files);
        void draft(ContactCard mine);
        void edit(ContactCard draft);
    }

    private enum Page { CLOSED, SEND, PICK, BUSY, WRITING, CHOOSE, FIELDS, REVIEW, CREATE, NOTICE }
    private static final String MIME="text/x-vcard";
    private static final AtomicInteger REQUESTS=new AtomicInteger(24000);
    private final SonyUi ui;
    private final PhoneData data;
    private final ContactPanel.Source book;
    private final Host host;
    private Page page=Page.CLOSED,after;
    private int epoch,request,method,person,row,scroll;
    private boolean importing,files,presented;
    private String body="";
    private List<ContactCard> cards;
    private final List<String> names=new ArrayList<>();
    private VCardFields fields;
    private PhoneData.Contact who;
    private ContactCard mine;
    private long preferred;
    private byte[] pending;

    VCardPanel(SonyUi ui,PhoneData data,ContactPanel.Source book,Host host){
        this.ui=ui;this.data=data;this.book=book;this.host=host;
    }
    private String t(String key){return VCardLabels.text(ui,key);}
    private void show(Page next){
        page=next;scroll=0;presented=false;ui.invalidate();
    }
    private void notice(String message,Page back){body=message;after=back;show(Page.NOTICE);}
    void close(){
        epoch++;page=Page.CLOSED;cards=null;names.clear();fields=null;pending=null;who=null;mine=null;
        presented=importing=files=false;request=method=person=row=scroll=0;body="";
    }
    private void leave(){
        boolean file=files;close();host.finish(file);
    }
    void interrupt(){presented=false;}
    boolean permitted(){
        return mine!=null||importing||ui.activity.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;
    }
    void resume(){
        if(page!=Page.CLOSED&&!permitted())leave();
    }
    void send(PhoneData.Contact contact,long phoneId){
        close();who=contact;preferred=phoneId;
        if(!permitted()){leave();return;}
        show(Page.SEND);
    }
    void sendMine(ContactCard card){
        close();mine=card.copy();preferred=-1;show(Page.SEND);
    }
    private void load(){
        if(mine!=null){select(mine);return;}
        int token=++epoch;
        body="Opening contact...";show(Page.BUSY);
        book.load(who,(source,error)->{
            if(token!=epoch)return;
            if(!permitted()){leave();return;}
            if(error!=null){notice("Contact unavailable. Reopen Contacts.",Page.CLOSED);return;}
            if(source==null){
                // Aggregated/read-only contacts expose only the same data as the list.
                source=new ContactCard();source.name=who.name;
                for(PhoneData.Number n:who.numbers)source.numbers.add(new ContactCard.Tel(n.value,n.type,n.dataId));
            }
            select(source);
        });
    }
    void pick(){
        close();importing=true;
        launch(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{MIME,"text/vcard",
                        "text/directory","application/vcard","application/octet-stream","text/plain"}),Page.PICK);
    }
    void fromFile(Uri uri){close();files=importing=true;read(uri);}
    private void launch(Intent intent,Page waiting){
        request=REQUESTS.getAndUpdate(value->value>=31999?24000:value+1);
        show(waiting);
        try{ui.activity.startActivityForResult(intent,request);}
        catch(RuntimeException missing){
            request=0;pending=null;notice("Android file picker unavailable.",importing?Page.CLOSED:Page.FIELDS);
        }
    }
    void result(int code,int result,Intent intent){
        if(request==0||code!=request||(page!=Page.PICK&&page!=Page.CREATE))return;
        request=0;
        if(!permitted()){leave();return;}
        Uri uri=result==Activity.RESULT_OK&&intent!=null?intent.getData():null;
        if(uri==null){
            pending=null;
            if(importing)leave();else show(Page.FIELDS);
        }else if(importing)read(uri);
        else write(uri);
    }
    private static boolean content(Uri uri){
        return uri!=null&&"content".equals(uri.getScheme())&&uri.getAuthority()!=null;
    }
    private void read(Uri uri){
        if(!content(uri)){notice("Choose a .vcf document.",Page.CLOSED);return;}
        body="Reading business cards...";show(Page.BUSY);
        int token=++epoch;
        data.submit(()->{
            try(InputStream input=ui.activity.getContentResolver().openInputStream(uri)){
                if(input==null)throw new IOException();
                return VCardCodec.read(input);
            }
        },(result,error)->{
            if(token!=epoch)return;
            if(error!=null||result==null||result.isEmpty()){
                notice("Cannot read this vCard. Choose a supported .vcf file up to 1 MB and 100 contacts.",Page.CLOSED);
                return;
            }
            cards=result;
            for(ContactCard item:cards){
                String line=!item.name.isEmpty()?item.name:!item.numbers.isEmpty()?item.numbers.get(0).value:
                        !item.email.isEmpty()?item.email:t("Business card");
                names.add((names.size()+1)+". "+line);
            }
            if(cards.size()==1)select(cards.get(0));else show(Page.CHOOSE);
        });
    }
    private void select(ContactCard card){
        fields=new VCardFields(card,preferred,importing);row=0;
        if(fields.size()==0)notice("No supported details.",previous());
        else show(Page.FIELDS);
    }
    private Page previous(){return !importing?Page.SEND:cards.size()>1?Page.CHOOSE:Page.CLOSED;}
    private void write(Uri uri){
        byte[] bytes=pending;pending=null;
        if(bytes==null||!content(uri)){
            notice("Choose a new document in Android Files.",Page.FIELDS);return;
        }
        int token=++epoch;
        body="Saving Contact.vcf...";show(Page.WRITING);
        data.submit(()->{
            if(!android.provider.DocumentsContract.isDocumentUri(ui.activity,uri)
                    ||ui.activity.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=PackageManager.PERMISSION_GRANTED)
                throw new IOException("Missing Android document grant");
            try(OutputStream out=ui.activity.getContentResolver().openOutputStream(uri,"wt")){
                if(out==null)throw new IOException();
                out.write(bytes);
            }
            return true;
        },(ok,error)->{
            if(token!=epoch)return;
            if(error==null)notice(t("Business card\nsaved"),Page.CLOSED);
            else notice("Could not save. Check the destination for an incomplete file.",Page.FIELDS);
        });
    }
    private void confirm(){
        if(importing){
            host.edit(fields.selected());
            return;
        }
        Uri uri=null;
        try{
            byte[] bytes=VCardCodec.encode(fields.selected());
            if(method==2){
                pending=bytes;
                launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(MIME).putExtra(Intent.EXTRA_TITLE,"Contact.vcf"),Page.CREATE);
                return;
            }
            uri=VCardProvider.grant(ui.activity,bytes);
            Intent share=new Intent(Intent.ACTION_SEND).setType(MIME).putExtra(Intent.EXTRA_STREAM,uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            share.setClipData(ClipData.newRawUri("Contact.vcf",uri));
            ui.activity.startActivity(Intent.createChooser(share,t("Send contact")));
            show(Page.SEND);fields=null;body="";
        }catch(IOException|RuntimeException unavailable){
            if(uri!=null)VCardProvider.cancel(uri);
            notice("Cannot export the selected fields. Check their values and try again.",Page.FIELDS);
        }
    }
    void editorClosed(boolean saved){
        if(saved){
            if(cards.size()>1){
                names.remove(person);cards=new ArrayList<>(cards);cards.remove(person);
                person=Math.min(person,names.size()-1);
                notice(t("Contact added"),Page.CHOOSE);
            }else notice(t("Contact added"),Page.CLOSED);
            fields=null;
        }else show(Page.FIELDS);
    }
    private void back(){
        if(page==Page.REVIEW)show(Page.FIELDS);
        else if(page==Page.FIELDS&&previous()!=Page.CLOSED){fields=null;show(previous());}
        else if(page==Page.NOTICE&&after!=Page.CLOSED)show(after);
        else leave();
    }
    void key(int key,int repeat){
        if(!permitted()){leave();return;}
        boolean step=key==UP||key==DOWN;
        if(repeat!=0&&!step)return;
        if(page==Page.WRITING)return;
        if(key==BACK||key==LEFT||key==RSK&&page!=Page.FIELDS){back();return;}
        if(step){
            int d=key==UP?-1:1;
            if(page==Page.SEND)method=Math.floorMod(method+d,3);
            else if(page==Page.FIELDS)row=Math.floorMod(row+d,fields.size());
            else if(page==Page.CHOOSE)person=Math.floorMod(person+d,cards.size());
            else if(page==Page.REVIEW||page==Page.NOTICE)
                scroll=Math.max(0,Math.min(scroll+d,ui.wrap(body,20,230).size()-9));
            presented=false;ui.invalidate();return;
        }
        if(!presented)return;
        boolean ok=key==LSK||key==SELECT;
        if(page==Page.SEND&&ok){
            if(method==0){ContactCard personal=mine;close();host.draft(personal);}else load();
        }else if(page==Page.CHOOSE&&ok)select(cards.get(person));
        else if(page==Page.FIELDS){
            if(ok){fields.toggle(row);presented=false;ui.invalidate();}
            else if(key==RSK||key==RIGHT){
                if(fields.count()==0){notice("Mark at least one field.",Page.FIELDS);return;}
                body=(importing?"Review in New contact. Save there to add a copy. Other fields are omitted.":
                        method==2?"Save only these details to a new .vcf file?":
                        "Share only these details with an Android app?")+"\n\n"+fields.summary(ui);
                show(Page.REVIEW);
            }
        }else if(page==Page.REVIEW&&ok)confirm();
        else if(page==Page.NOTICE&&ok)back();
    }
    void draw(Canvas c)throws IOException{
        String title=t("Business card"),back=t("Back");
        switch(page){
            case SEND:ui.list(c,t("Send contact"),Arrays.asList(t("As text message"),"Share vCard","Save to file"),method,t("Select"),back);break;
            case CHOOSE:ui.list(c,t("Incoming contacts"),names,person,t("Select"),back);break;
            case FIELDS:fields.draw(ui,c,row);break;
            case REVIEW:ui.message(c,title,body,scroll,t(importing?"Edit":method==2?"Save":"Send"),t("Cancel"));break;
            case NOTICE:ui.message(c,title,body,scroll,t("OK"),back);break;
            case PICK:case CREATE:ui.message(c,title,"Choose a file in Android.",0,"",back);break;
            case BUSY:case WRITING:ui.message(c,title,body,0,"",page==Page.WRITING?"":back);break;
            default:return;
        }
        presented=true;
    }
}
