package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Bundle;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.email.EmailData;
import dev.k770.nativeui.messages.MessagesContract;
import dev.k770.nativeui.writing.WritingSession;
import java.io.IOException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import android.graphics.Paint;
import java.util.List;
import java.util.Locale;
import static dev.k770.nativeui.SonyApp.*;

/** One in-memory editor. Only Save submits a copy, and callbacks belong to one open card. */
final class ContactPanel {
    interface Source {
        default BookOptions.Radio radio(){return null;}
        void contacts(PhoneData.Result<List<PhoneData.Contact>> result);
        void load(PhoneData.Contact who,PhoneData.Result<ContactCard> result);
        void media(PhoneData.Contact who,PhoneData.Result<ContactMedia> result);
        void save(ContactCard snapshot,PhoneData.Result<Boolean> result);
        boolean androidEdit(PhoneData.Contact who);
    }
    interface Host {
        boolean readable();
        boolean writable();
        void saveMine(ContactCard draft,PhoneData.Result<Boolean> result);
        void done(boolean saved);
        void send(PhoneData.Contact who);
        void dial(String value,boolean call);
        void voice(String value);
        boolean recorded(String value);
    }
    private enum Page { LOADING, MISSING, FORM, FIELD, TYPE, DATE, CLEAR_FIELD, CONFIRM, SAVING, READER, MORE, ANDROID }
    private static final String[] ADDRESS={"Street:","City:","State:","Zip code:","Country:"};
    private static final int[] TYPES={Phone.TYPE_MOBILE,Phone.TYPE_HOME,Phone.TYPE_WORK,Phone.TYPE_FAX_WORK,Phone.TYPE_OTHER};
    private static final String[] KIND={"Mobile:","Home:","Work:","Fax:","Other:"};
    private static final int[] ICONS={60268,60259,60305,60258,60272};
    private static final DateTimeFormatter DATE=DateTimeFormatter.ofPattern("dd-MMM-uuuu",Locale.ENGLISH);
    private final SonyUi ui;
    private final Host host;
    private final Source source;
    private final ContactLabels labels;
    private final ContactFieldView input;
    private final ContactCardView view;
    private final SonyEditor editor=new SonyEditor();
    private final WritingSession writing;
    private final List<String> fields=new ArrayList<>(),values=new ArrayList<>();
    private final List<Integer> icons=new ArrayList<>();
    private int[] imageIds;
    private PhoneData.Contact who;
    private ContactCard card,personalBefore;
    private ContactMedia media;
    private Page page,previous;
    private String notice="",pending="",digits="",reloadName="";
    private int tab,row,type,option,scroll,epoch,digit;
    private boolean limited,returnReader,reload,copyDraft,reviewed;
    private long initialPhone;
    ContactPanel(SonyUi ui,Host host,Source source){
        this.ui=ui;this.host=host;this.source=source;
        labels=new ContactLabels(ui);input=new ContactFieldView(ui);view=new ContactCardView(ui);
        writing=new WritingSession(ui,editor);
    }
    private String t(String key){return labels.t(key);}
    boolean writingKeys(){return notice.isEmpty()&&page==Page.FIELD&&!editor.numeric;}
    boolean saving(){return page==Page.SAVING;}
    boolean existing(){return who!=null;}
    void close(){
        epoch++;copyDraft=reviewed=false;card=personalBefore=null;who=null;media=null;page=null;notice=pending=digits=reloadName="";
        fields.clear();values.clear();icons.clear();editor.set("");reload=false;
    }
    void personal(ContactCard draft){imported(draft);copyDraft=false;personalBefore=draft.copy();}
    private boolean changed(){return personalBefore==null?card.changed():!card.sameFields(personalBefore);}
    void imported(ContactCard draft){
        close();limited=returnReader=false;tab=row=0;initialPhone=-1;
        card=draft;copyDraft=true;form();
    }
    void open(PhoneData.Contact contact,boolean edit,long phone){
        load(contact,edit,phone,0,0,false,false);
    }
    private void load(PhoneData.Contact contact,boolean edit,long phone,int currentTab,int currentRow,
                      boolean backToReader,boolean returning){
        close();who=contact;initialPhone=phone;tab=currentTab;row=currentRow;
        limited=false;returnReader=backToReader;
        if(who==null){card=new ContactCard();form();return;}
        int token=epoch;page=Page.LOADING;
        source.load(who,(loaded,error)->{
            if(token!=epoch)return;
            if(!host.readable()){host.done(false);return;}
            if(error!=null){
                page=Page.MISSING;ui.invalidate();return;
            }
            limited=loaded==null;
            if(limited){
                loaded=new ContactCard();loaded.name=who.name;
                for(PhoneData.Number n:who.numbers)loaded.numbers.add(new ContactCard.Tel(n.value,n.type,n.dataId));
            }
            card=loaded;
            if(returning)reloadName=card.name;
            if(edit&&!limited)form();
            else{reader();if(edit&&!returning)androidPrompt();}
            ui.invalidate();
            if(!limited)source.media(who,(value,failed)->{
                if(token!=epoch||!host.readable())return;
                media=value;
                if(page==Page.FORM&&tab==2)form();
                ui.invalidate();
            });
        });
    }
    void resume(){
        if(reload)load(who,page==Page.FORM,initialPhone,tab,row,returnReader,true);
    }
    private void alert(String text){notice=text;scroll=0;ui.invalidate();}
    private void begin(Page next){fields.clear();values.clear();icons.clear();page=next;}
    private void add(String field,String value,int icon){
        fields.add(field);values.add(value);icons.add(icon);
    }
    private void finish(){
        row=Math.max(0,Math.min(row,fields.size()-1));
        imageIds=new int[icons.size()];
        for(int i=0;i<icons.size();i++)imageIds[i]=icons.get(i);
        ui.invalidate();
    }
    private static int kind(int type){
        switch(type){
            case Phone.TYPE_MOBILE:case Phone.TYPE_WORK_MOBILE:return 0;
            case Phone.TYPE_HOME:return 1;
            case Phone.TYPE_WORK:case Phone.TYPE_COMPANY_MAIN:return 2;
            case Phone.TYPE_FAX_HOME:case Phone.TYPE_FAX_WORK:case Phone.TYPE_OTHER_FAX:return 3;
            default:return 4;
        }
    }
    private String name(){
        if(personalBefore!=null)return BookOptionLabels.text(ui,"My business card");
        if(who==null)return t("New contact");
        return reloadName.isEmpty()?who.name:reloadName;
    }
    private static String birthday(String value){
        if(value.isEmpty())return "";
        return value.startsWith("--")?MonthDay.parse(value).format(DateTimeFormatter.ofPattern("dd-MMM",Locale.ENGLISH)):
                LocalDate.parse(value).format(DATE);
    }
    private void phones(){
        for(ContactCard.Tel n:card.numbers)add(KIND[kind(n.type)],n.value,ICONS[kind(n.type)]);
    }
    void refreshVoice(){if(page==Page.FORM&&tab==2)form();}
    private void form(){
        reviewed=false;
        begin(Page.FORM);
        switch(tab){
            case 0:add("Name:",card.name,60269);phones();add("New number:","",0);break;
            case 1:add("Email:",card.email,60255);add("Web address:",card.web,60304);break;
            case 2:
                add("Picture",media!=null&&media.thumbnail!=null?t("Picture"):"",0);
                add("Ringtone",media==null?"":media.ringtone,0);
                for(ContactCard.Tel n:card.numbers)add("Voice command",CommandLabels.text(ui,host.recorded(n.value)?"recorded":"not recorded"),ICONS[kind(n.type)]);
                break;
            case 3:
                add("Title:",card.title,60305);add("Company:",card.company,60305);
                for(int i=0;i<5;i++)add(ADDRESS[i],card.work[i],60305);
                for(int i=0;i<5;i++)add(ADDRESS[i],card.home[i],60259);
                break;
            case 4:add("Info:",card.note,60265);add("Birthday:",birthday(card.birthday),60264);break;
        }
        finish();
    }
    private void detail(String label,String value,int icon){if(!value.isEmpty())add(label,value,icon);}
    private static String address(String[] parts){return String.join(" ",parts).trim().replaceAll(" +"," ");}
    private void reader(){
        begin(Page.READER);row=0;phones();
        for(int i=0;i<card.numbers.size();i++)if(card.numbers.get(i).rowId()==initialPhone)row=i;
        detail("Email:",card.email,60255);detail("Web address:",card.web,60304);
        detail("Title:",card.title,60305);detail("Company:",card.company,60305);
        detail("Work:",address(card.work),60305);detail("Home:",address(card.home),60259);
        detail("Birthday:",birthday(card.birthday),60264);detail("Info:",card.note,60265);
        if(fields.isEmpty())add("Name:",name(),60269);
        finish();
    }
    private boolean phoneRow(){return row<card.numbers.size();}
    private boolean numberField(){return tab==0&&row>0;}
    private boolean email(){return "Email:".equals(fields.get(row));}
    private void androidPrompt(){
        if(who==null||!limited&&card.changed()){alert("Save the contact first, then reopen it.");return;}
        previous=page;page=Page.ANDROID;
    }
    private void field(){
        if(tab==2){
            if(row>=2){
                if(who==null||card.changed())alert("Save the contact first, then reopen it.");
                else host.voice(card.numbers.get(row-2).value);
            }
            else androidPrompt();
            return;
        }
        if(tab==4&&row==1){
            String date=card.birthday;
            if(date.isEmpty())date=LocalDate.now().toString();
            if(date.startsWith("--"))date="????"+date.substring(1);
            digits=date.substring(8)+date.substring(5,7)+date.substring(0,4);
            digit=0;page=Page.DATE;return;
        }
        String value=values.get(row);
        editor.numeric=numberField();editor.maximum=editor.numeric?128:tab==4?4000:254;
        if(value.length()>editor.maximum){alert("This field is too long. Use Android Contacts.");return;}
        editor.sentenceCase=!editor.numeric&&tab!=1;
        editor.hashSeparators=!editor.numeric;
        editor.set(value);editor.resetCase();
        if(!editor.numeric)writing.reset();
        page=Page.FIELD;
    }
    private void apply(String value){
        if(tab==0){
            if(row==0)card.name=value;
            else if(value.isEmpty()){if(row<=card.numbers.size())card.numbers.remove(row-1);}
            else if(row>card.numbers.size()){card.numbers.add(new ContactCard.Tel(value,TYPES[type]));row++;}
            else{
                ContactCard.Tel n=card.numbers.get(row-1);n.value=value;
                if(kind(n.type)!=type)n.type=TYPES[type];
            }
        }else if(tab==1){if(row==0)card.email=value;else card.web=value;}
        else if(tab==3){
            if(row==0)card.title=value;else if(row==1)card.company=value;
            else if(row<7)card.work[row-2]=value;else card.home[row-7]=value;
        }else if(tab==4){if(row==0)card.note=value;else card.birthday=value;}
        editor.set("");form();
    }
    private void acceptField(){
        String value=editor.text.trim();
        if(value.isEmpty()&&!values.get(row).isEmpty()){page=Page.CLEAR_FIELD;return;}
        if(numberField()){
            if(value.isEmpty())return;
            if(personalBefore!=null&&PhoneLogic.historyNumber(value).isEmpty()){
                alert("Use a regular telephone number without service codes, pauses or waits.");return;
            }
            if(!PhoneLogic.hasNumber(PhoneLogic.dialable(value))){alert("Enter a telephone number.");return;}
            pending=value;type=row<=card.numbers.size()?kind(card.numbers.get(row-1).type):0;
            page=Page.TYPE;return;
        }
        if(email()&&!value.isEmpty()){
            try{EmailData.mailbox(value);}catch(IOException invalid){alert(invalid.getMessage());return;}
        }
        if(tab!=4&&value.matches("(?s).*[\\p{Cntrl}\\u2028\\u2029].*")){alert("Use a single line.");return;}
        apply(value);
    }
    private void save(){
        // A SIM or vCard copy can arrive fully populated. A queued softkey
        // must never save it before the user sees the form or confirmation.
        if(copyDraft&&!reviewed)return;
        page=Page.FORM;
        if(!changed()){leave();return;}
        if(card.empty()){
            if(personalBefore!=null)alert("Keep at least one field. Use Delete my card to remove it.");
            else if(who==null)host.done(false);
            else alert("Keep at least one field. Use Delete contact to remove this contact.");
            return;
        }
        if(personalBefore==null&&!host.writable())return;
        page=Page.SAVING;int token=epoch;
        PhoneData.Result<Boolean> completed=(ok,error)->{
            if(token!=epoch)return;
            if(error==null&&Boolean.TRUE.equals(ok))host.done(true);
            else{page=Page.FORM;alert(personalBefore!=null?"Cannot save this card. Reopen My business card and try again.":
                    "Unable to save. The contact may have changed or be read-only. Reopen it before trying again.");}
        };
        if(personalBefore!=null)host.saveMine(card.copy(),completed);else source.save(card.copy(),completed);
    }
    private void leave(){
        if(returnReader){returnReader=false;reader();}
        else host.done(false);
    }
    private List<String> more(){
        List<String> items=new ArrayList<>();
        if(phoneRow())items.add(t("Send message"));
        items.add(t("Edit contact"));items.add(t("Send contact"));items.add("Android Contacts");return items;
    }
    private void readKey(int key,boolean ok){
        if(key==BACK){host.done(false);return;}
        if(key==RSK){page=Page.MORE;option=0;return;}
        if(key==UP||key==DOWN){row=Math.floorMod(row+(key==UP?-1:1),values.size());return;}
        if(!ok&&key!=CALL)return;
        String value=values.get(row);
        if(phoneRow())host.dial(value,key!=SELECT);
        else if(key!=CALL){
            if(email()){
                Bundle b=new Bundle();
                try{b.putString("to",EmailData.mailbox(value));}
                catch(IOException invalid){alert(invalid.getMessage());return;}
                ui.open("Msg_Email_WriteNew",b);
            }else alert(value);
        }
    }
    private void optionKey(int key,boolean ok){
        if(key==BACK||key==RSK){page=Page.READER;return;}
        if(key==UP||key==DOWN)option=Math.floorMod(option+(key==UP?-1:1),more().size());
        if(!ok)return;
        int choice=option-(phoneRow()?1:0);page=Page.READER;
        if(choice<0){
            String number=PhoneLogic.historyNumber(values.get(row));
            if(number.isEmpty()){alert("No text message number.");return;}
            Bundle b=new Bundle();b.putString(MessagesContract.ADDRESS,number);ui.open("Msg_WriteNew",b);
        }else if(choice==0&&!limited){
            if(phoneRow())initialPhone=card.numbers.get(row).rowId();
            returnReader=true;tab=row=0;form();
        }else if(choice==1)host.send(who);
        else androidPrompt();
    }
    void key(int key,int unicode,int repeat){
        boolean ok=key==SELECT||key==LSK;
        boolean cancel=key==BACK||key==RSK;
        if(page==null||page==Page.SAVING)return;
        if(repeat!=0&&(ok||cancel||key==CALL))return;
        if(!notice.isEmpty()){
            if(ok||cancel)notice="";
            else if(key==UP||key==DOWN)scroll=Math.max(0,Math.min(ui.wrap(notice,20,230).size()-9,scroll+(key==UP?-1:1)));
            return;
        }
        switch(page){
            case MISSING:if(ok||cancel)host.done(false);break;
            case LOADING:if(cancel)host.done(false);break;
            case ANDROID:
                if(cancel)page=previous;
                else if(ok){
                    page=previous;
                    if(source.androidEdit(who))reload=true;
                    else alert("No Android Contacts editor is available.");
                }
                break;
            case READER:readKey(key,ok);break;
            case MORE:optionKey(key,ok);break;
            case CONFIRM:
                if(key==BACK){reviewed=false;page=Page.FORM;}
                else if(key==RSK)host.done(false);
                else if(ok)save();
                break;
            case CLEAR_FIELD:if(ok)apply("");else if(cancel)form();break;
            case TYPE:
                if(cancel)page=Page.FIELD;
                else if(key==UP||key==DOWN)type=Math.floorMod(type+(key==UP?-1:1),TYPES.length);
                else if(ok)apply(pending);
                break;
            case FIELD:
                if(writingKeys()&&writing.key(key,unicode,repeat))break;
                if(key==BACK){editor.set("");form();}
                else if(key==RSK){
                    if(!editor.numeric)writing.options();else form();
                }else if(ok)acceptField();
                else if(editor.numeric&&repeat>0&&unicode=='0'){
                    if(repeat==1&&editor.text.equals("0"))editor.set("+");
                }else if(!editor.numeric||repeat==0||unicode==0)editor.key(key,unicode,repeat);
                break;
            case DATE:
                if(cancel)form();
                else if(ok){
                    try{
                        String suffix="-"+digits.substring(2,4)+"-"+digits.substring(0,2);
                        if(digits.endsWith("????")){apply(MonthDay.parse("-"+suffix).toString());break;}
                        LocalDate d=LocalDate.parse(digits.substring(4)+suffix);
                        if(d.getYear()<1)throw new IllegalArgumentException();
                        apply(d.toString());
                    }catch(RuntimeException invalid){alert("Enter a valid day, month and year.");}
                }else if(key==LEFT||key==CLEAR)digit=(digit+7)%8;
                else if(key==RIGHT)digit=(digit+1)%8;
                else if(key==UP||key==DOWN||unicode>='0'&&unicode<='9'&&repeat==0){
                    boolean step=key==UP||key==DOWN;
                    int current=digits.charAt(digit)=='?'?0:digits.charAt(digit)-'0';
                    int value=step?(current+(key==UP?1:9))%10:unicode-'0';
                    digits=digits.substring(0,digit)+value+digits.substring(digit+1);
                    if(!step)digit=(digit+1)%8;
                }
                break;
            case FORM:
                if(key==BACK){if(changed()){reviewed=false;page=Page.CONFIRM;}else leave();}
                else if(key==RSK)save();
                else if(key==LEFT||key==RIGHT){int delta=key==LEFT?-1:1;
                    tab=Math.floorMod(tab+delta,5);
                    if(tab==2&&personalBefore!=null)tab+=delta;
                    row=0;form();}
                else if(key==UP||key==DOWN)row=Math.floorMod(row+(key==UP?-1:1),fields.size());
                else if(ok)field();
                else if(key==CLEAR&&repeat==0&&tab!=2&&!values.get(row).isEmpty())page=Page.CLEAR_FIELD;
                break;
            default:break;
        }
        ui.invalidate();
    }

    private void drawForm(Canvas c)throws IOException{
        ArrayList<String> translated=new ArrayList<>(fields.size());
        for(String field:fields)translated.add(t(field));
        String action=tab==2?(row>=2?t("Edit"):"Android"):t(values.get(row).isEmpty()?"Add":"Edit");
        view.form(c,name(),tab,translated,values,imageIds,row,action,t("Save"));
        if(tab==2&&media!=null&&media.thumbnail!=null&&(values.size()<=3||row<=1)){
            int side=Math.min(media.thumbnail.getWidth(),media.thumbnail.getHeight());
            int x=(media.thumbnail.getWidth()-side)/2,y=(media.thumbnail.getHeight()-side)/2;
            c.drawBitmap(media.thumbnail,new Rect(x,y,x+side,y+side),new Rect(174,103,219,148),null);
        }
    }
    void draw(Canvas c)throws IOException{
        if(!notice.isEmpty()){ui.message(c,t("Contacts"),notice,scroll,t("OK"),"");return;}
        if(page==null)return;
        switch(page){
            case MISSING:ui.message(c,t("Contacts"),"Contact unavailable. Reopen Contacts to refresh.",0,t("OK"),"");break;
            case LOADING:case SAVING:
                ui.message(c,t("Contacts"),page==Page.LOADING?"Loading...":"Saving...",0,"","");break;
            case FIELD:
                input.editor(c,fields.get(row),editor,editor.numeric?"Back":"More");
                if(!editor.numeric)writing.draw(c,true);
                break;
            case TYPE:input.types(c,type,pending);break;
            case DATE:
                String value=digits.substring(0,2)+"-"+digits.substring(2,4)+"-"+digits.substring(4);
                input.birthday(c,value);
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setTypeface(ui.artwork.regular);paint.setTextSize(25);
                paint.setColor(ui.artwork.color("Input_text"));
                int offset=digit+(digit>=2?1:0)+(digit>=4?1:0);
                float left=120-paint.measureText(value)/2;
                c.drawRect(left+paint.measureText(value,0,offset),207,
                        left+paint.measureText(value,0,offset+1),209,paint);
                ui.centered(c,"( DD-MM-YYYY )",255,23,paint.getColor());
                break;
            case CONFIRM:case CLEAR_FIELD:
                int layer=c.save();c.clipRect(0,28,240,290);drawForm(c);c.restoreToCount(layer);
                if(page==Page.CLEAR_FIELD){
                    ui.messageDelete(c,t(fields.get(row)),t("Delete?"),t("Yes"),t("No"));break;
                }
                ui.dimMessages(c);
                c.drawBitmap(ui.artwork.themeImage("Popup_image"),13,41,null);
                List<String> lines=ui.wrap(t("Changes have\nbeen made"),23,194);
                for(int i=0;i<Math.min(4,lines.size());i++)
                    ui.centered(c,lines.get(i),136+i*29,23,ui.artwork.color("Popup_text"));
                ui.centered(c,t("Save before exit?"),255,23,ui.artwork.color("Popup_text"));
                ui.softkeys(c,t("Yes"),t("No"));reviewed=true;break;
            case ANDROID:
                ui.message(c,t("Contacts"),"Open this contact in Android Contacts? Picture and ringtone options depend on the phone.",0,t("Yes"),t("No"));break;
            case READER:case MORE:
                view.reader(c,name(),values,imageIds,row,phoneRow()?t("Call"):email()?t("Send to"):t("Open"),t("More"));
                if(page==Page.MORE){ui.dimMessages(c);ui.messageMore(c,more(),option,t("Select"),t("Back"),1<<(phoneRow()?2:1));}
                break;
            case FORM:drawForm(c);reviewed=true;break;
        }
    }
}
