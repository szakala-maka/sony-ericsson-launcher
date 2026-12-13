package dev.k770.nativeui.phone;

import android.provider.ContactsContract.CommonDataKinds.Phone;
import dev.k770.nativeui.email.EmailData;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Local text interchange only. No provider identities, media, or URI resolution. */
final class VCardCodec {
    static final int MAX_BYTES=1048576;
    private static final int MAX_CARDS=100, MAX_PHONES=100;
    private static final int FIELD=254, NUMBER=128, NOTE=4000;

    private VCardCodec(){}

    private static IOException invalid(){return new IOException("Invalid or unsupported vCard.");}

    // Match ContactPanel's UTF-16 limits. Never let a control disappear through trim().
    private static String check(String text,int limit)throws IOException{
        if(text==null||text.length()>limit)throw invalid();
        for(int i=0;i<text.length();){
            int ch=text.codePointAt(i);
            if(limit==NOTE&&(ch=='\r'||ch=='\n'||ch=='\t')){i++;continue;}
            if(Character.isISOControl(ch)||ch==0x2028||ch==0x2029||
                    Character.getType(ch)==Character.SURROGATE)throw invalid();
            i+=Character.charCount(ch);
        }
        return text;
    }

    private static String birthday(String value)throws IOException{
        if(value.isEmpty())return "";
        if(value.matches("[0-9]{8}"))
            value=value.substring(0,4)+"-"+value.substring(4,6)+"-"+value.substring(6);
        if(value.matches("--[0-9]{4}"))value=value.substring(0,4)+"-"+value.substring(4);
        try{
            if(value.startsWith("--")&&MonthDay.parse(value).toString().equals(value))return value;
            if(value.length()==10&&LocalDate.parse(value).getYear()>0)return value;
        }catch(DateTimeException e){throw invalid();}
        throw invalid();
    }

    private static void validate(ContactCard card)throws IOException{
        if(card==null||card.numbers.size()>MAX_PHONES)throw invalid();
        check(card.name,FIELD);
        check(card.web,FIELD);
        check(card.company,FIELD);
        check(card.title,FIELD);
        check(card.note,NOTE);
        if(!check(card.email,FIELD).isEmpty())EmailData.mailbox(card.email);
        birthday(check(card.birthday,10));
        for(String[] address:new String[][]{card.home,card.work}){
            if(address==null||address.length!=5)throw invalid();
            for(String part:address)check(part,FIELD);
        }
        for(ContactCard.Tel tel:card.numbers){
            if(tel==null||PhoneLogic.historyNumber(check(tel.value,NUMBER)).isEmpty())throw invalid();
        }
        if(card.empty())throw invalid();
    }

    static byte[] encode(ContactCard card)throws IOException{
        validate(card);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        line(out,"BEGIN:VCARD");
        line(out,"VERSION:3.0");
        // Both properties are mandatory. Never synthesize a missing name from another field.
        line(out,"N:;"+escape(card.name)+";;;");
        line(out,"FN:"+escape(card.name));
        for(ContactCard.Tel tel:card.numbers)line(out,"TEL;TYPE="+type(tel.type)+":"+tel.value);
        if(!card.email.isEmpty())line(out,"EMAIL;TYPE=INTERNET:"+escape(card.email));
        if(!card.web.isEmpty())line(out,"URL:"+escape(card.web));
        if(!card.company.isEmpty())line(out,"ORG:"+escape(card.company));
        if(!card.title.isEmpty())line(out,"TITLE:"+escape(card.title));
        address(out,"HOME",card.home);
        address(out,"WORK",card.work);
        if(!card.note.isEmpty())line(out,"NOTE:"+escape(card.note));
        if(!card.birthday.isEmpty())line(out,"BDAY:"+birthday(card.birthday));
        line(out,"END:VCARD");
        return out.toByteArray();
    }

    private static String type(int type){
        switch(type){
            case Phone.TYPE_MOBILE:return "CELL";
            case Phone.TYPE_WORK_MOBILE:return "WORK,CELL";
            case Phone.TYPE_HOME:return "HOME";
            case Phone.TYPE_WORK:case Phone.TYPE_COMPANY_MAIN:return "WORK";
            case Phone.TYPE_FAX_HOME:return "HOME,FAX";
            case Phone.TYPE_FAX_WORK:return "WORK,FAX";
            case Phone.TYPE_OTHER_FAX:return "FAX";
            default:return "OTHER";
        }
    }

    private static void address(ByteArrayOutputStream out,String type,String[] parts){
        StringBuilder text=new StringBuilder("ADR;TYPE=").append(type).append(":;");
        boolean present=false;
        for(String part:parts){
            present|=!part.isEmpty();
            text.append(';').append(escape(part));
        }
        if(present)line(out,text.toString());
    }

    private static String escape(String text){
        return text.replace("\\","\\\\").replace(",","\\,").replace(";","\\;")
                .replace("\r\n","\n").replace('\r','\n').replace("\n","\\n");
    }

    private static void line(ByteArrayOutputStream out,String value){
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);
        for(int start=0;start<bytes.length;){
            if(start!=0)out.write(' ');
            int end=Math.min(start+(start==0?75:74),bytes.length);
            while(end<bytes.length&&(bytes[end]&0xc0)==0x80)end--;
            out.write(bytes,start,end-start);
            out.write('\r');
            out.write('\n');
            start=end;
        }
    }

    /** Leaves the caller's stream open. Reject the whole file if any card is invalid. */
    static List<ContactCard> read(InputStream input)throws IOException{
        if(input==null)throw invalid();
        Lines lines=new Lines(input);
        List<ContactCard> result=new ArrayList<>();
        Draft draft=null;
        boolean binary=false;
        String line;
        while((line=lines.next())!=null){
            if(line.isEmpty()){binary=false;continue;}
            // v2.1 inline base64 may continue on unindented lines until a blank.
            if(binary&&line.indexOf(':')<0&&line.matches("[A-Za-z0-9+/=]+"))continue;
            binary=false;
            if(line.equalsIgnoreCase("BEGIN:VCARD")){
                if(draft!=null||result.size()>=MAX_CARDS)throw invalid();
                draft=new Draft();
            }else if(line.equalsIgnoreCase("END:VCARD")){
                if(draft==null||!draft.version)throw invalid();
                if(draft.card.name.isEmpty())draft.card.name=draft.structuredName;
                validate(draft.card);
                result.add(draft.card);
                draft=null;
            }else{
                if(draft==null)throw invalid();
                Property p=new Property(line);
                binary=p.encoding.equals("BASE64")||p.encoding.equals("B");
                draft.add(p,line.substring(p.start));
            }
        }
        if(draft!=null||result.isEmpty())throw invalid();
        return result;
    }

    private static String utf8(byte[] bytes,int start,int length)throws IOException{
        try{
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes,start,length)).toString();
        }catch(CharacterCodingException bad){throw invalid();}
    }

    /** Unfold bytes in place before decoding, including senders folding inside UTF-8. */
    private static final class Lines {
        final byte[] bytes=new byte[MAX_BYTES+1];
        int pos,size;

        Lines(InputStream input)throws IOException{
            while(size<bytes.length){
                int n=input.read(bytes,size,bytes.length-size);
                if(n<0)break;
                if(n==0||n>MAX_BYTES-size)throw invalid();
                size+=n;
            }
            if(size>=3&&bytes[0]==(byte)0xef&&bytes[1]==(byte)0xbb&&bytes[2]==(byte)0xbf)pos=3;
        }

        String next()throws IOException{
            if(pos>=size)return null;
            int start=pos,end=pos;
            if(bytes[pos]==' '||bytes[pos]=='\t')throw invalid();
            Boolean qp=null;
            while(true){
                while(pos<size&&bytes[pos]!='\r'&&bytes[pos]!='\n'){
                    if(bytes[pos]==0)throw invalid();
                    bytes[end++]=bytes[pos++];
                }
                if(pos==size)break;
                if(bytes[pos++]=='\r'&&(pos==size||bytes[pos++]!='\n'))throw invalid();
                if(pos==size||end==start)break;
                boolean folded=bytes[pos]==' '||bytes[pos]=='\t';
                // Android 2.1 also emits soft breaks without a continuation space.
                if(bytes[end-1]=='='&&qp==null){
                    String prefix=new String(bytes,start,Math.min(end-start,MAX_HEADER+1),
                            StandardCharsets.ISO_8859_1);
                    if(colon(prefix)>=0)qp=new Property(prefix).qp();
                    else if(end-start>MAX_HEADER)qp=false;
                }
                if(bytes[end-1]=='='&&Boolean.TRUE.equals(qp))end--;
                else if(!folded)break;
                if(folded)pos++;
            }
            return utf8(bytes,start,end-start);
        }
    }

    private static final int MAX_HEADER=4096;

    // A quoted parameter (e.g. LABEL or ALTID) may itself contain a colon or semicolon.
    private static int colon(String line){
        boolean quoted=false;
        for(int i=0;i<line.length()&&i<=MAX_HEADER;i++){
            char ch=line.charAt(i);
            if(ch=='"')quoted=!quoted;
            if(!quoted&&ch==':')return i;
        }
        return -1;
    }

    private static final class Property {
        final String key;
        final int start;
        String encoding="",charset="";
        boolean home,work,cell,fax;

        Property(String line)throws IOException{
            int end=colon(line);
            if(end<=0)throw invalid();
            start=end+1;
            String header=line.substring(0,end).toUpperCase(Locale.ROOT);
            int i=header.indexOf(';');
            String name=i<0?header:header.substring(0,i);
            if(!name.matches("(?:[A-Z0-9_-]+\\.)?[A-Z0-9_-]+"))throw invalid();
            key=name.substring(name.indexOf('.')+1);
            while(i>=0){
                int from=++i;
                boolean quoted=false;
                while(i<header.length()){
                    char ch=header.charAt(i);
                    if(ch=='"')quoted=!quoted;
                    if(!quoted&&ch==';')break;
                    i++;
                }
                String param=header.substring(from,i).trim();
                int eq=param.indexOf('=');
                String label=eq<0?"TYPE":param.substring(0,eq).trim();
                String value=param.substring(eq+1).replace("\"","").trim();
                if(label.isEmpty()||value.isEmpty())throw invalid();
                if(label.equals("ENCODING"))encoding=value;
                else if(label.equals("CHARSET"))charset=value;
                else if(label.equals("TYPE")){
                    for(String token:value.split(",")){
                        switch(token.trim()){
                            case "HOME":home=true;break;
                            case "WORK":work=true;break;
                            case "CELL":case "MOBILE":cell=true;break;
                            case "FAX":fax=true;break;
                        }
                    }
                }
                if(i==header.length())break;
            }
        }

        boolean qp(){return encoding.equals("QUOTED-PRINTABLE");}

        int phoneType(){
            if(fax)return home?Phone.TYPE_FAX_HOME:work?Phone.TYPE_FAX_WORK:Phone.TYPE_OTHER_FAX;
            if(cell)return work?Phone.TYPE_WORK_MOBILE:Phone.TYPE_MOBILE;
            return home?Phone.TYPE_HOME:work?Phone.TYPE_WORK:Phone.TYPE_OTHER;
        }
    }

    private static final class Draft {
        final ContactCard card=new ContactCard();
        String structuredName="";
        boolean version;

        void add(Property p,String raw)throws IOException{
            switch(p.key){
                case "BEGIN":case "END":throw invalid();
                case "VERSION":
                    if(version||p.start!=8||!("2.1".equals(raw)||"3.0".equals(raw)||"4.0".equals(raw)))
                        throw invalid();
                    version=true;
                    return;
                case "FN":case "N":case "ADR":case "ORG":case "TITLE":case "NOTE":
                case "TEL":case "EMAIL":case "URL":case "BDAY":break;
                default:return;
            }
            if(!p.charset.isEmpty()&&!p.charset.equals("UTF-8")&&!p.charset.equals("UTF8")
                    &&!p.charset.equals("US-ASCII"))throw invalid();
            if(!p.encoding.isEmpty()&&!p.qp()&&!p.encoding.equals("7BIT")&&!p.encoding.equals("8BIT"))
                throw invalid();

            if(p.key.equals("N")){
                String[] n=parts(raw,p,5);
                if(structuredName.isEmpty())structuredName=join(n[3],n[1],n[2],n[0],n[4]);
                return;
            }
            if(p.key.equals("ADR")){
                String[] adr=parts(raw,p,7);
                String[] target=p.work?card.work:card.home;
                for(String part:target)if(!part.isEmpty())return;
                target[0]=join(adr[0],adr[1],adr[2]);
                System.arraycopy(adr,3,target,1,4);
                return;
            }
            if(p.key.equals("ORG")){
                String company=parts(raw,p,1)[0];
                if(card.company.isEmpty())card.company=company;
                return;
            }
            String value=decode(raw,p);
            if(p.key.equals("TEL")&&value.regionMatches(true,0,"tel:",0,4)){
                value=value.substring(4);
                if(value.isEmpty())throw invalid();
            }
            check(value,p.key.equals("NOTE")?NOTE:p.key.equals("TEL")?NUMBER:FIELD);
            if(value.isEmpty())return;
            // Keep the first nonempty value per single-value editor, in file order.
            switch(p.key){
                case "FN":if(card.name.isEmpty())card.name=value;break;
                case "TITLE":if(card.title.isEmpty())card.title=value;break;
                case "NOTE":if(card.note.isEmpty())card.note=value;break;
                case "URL":if(card.web.isEmpty())card.web=value;break;
                case "BDAY":
                    String date=birthday(value);
                    if(card.birthday.isEmpty())card.birthday=date;
                    break;
                case "EMAIL":
                    EmailData.mailbox(value);
                    if(card.email.isEmpty())card.email=value;
                    break;
                case "TEL":
                    if(card.numbers.size()>=MAX_PHONES)throw invalid();
                    card.numbers.add(new ContactCard.Tel(value,p.phoneType()));
                    break;
            }
        }
    }

    private static String join(String... parts)throws IOException{
        StringBuilder text=new StringBuilder();
        for(String part:parts){
            if(part.isEmpty())continue;
            if(text.length()>0)text.append(' ');
            text.append(part);
        }
        return check(text.toString(),FIELD);
    }

    // Split before unescaping or decoding =3B, so literal semicolons stay in their field.
    private static String[] parts(String raw,Property p,int count)throws IOException{
        String[] result=new String[count];
        int from=0,index=0;
        for(int i=0;i<=raw.length();i++){
            if(i<raw.length()){
                if(raw.charAt(i)=='\\'&&i+1<raw.length()){i++;continue;}
                if(raw.charAt(i)!=';')continue;
            }
            result[index++]=check(decode(raw.substring(from,i),p),FIELD);
            if(index==count)break;
            from=i+1;
        }
        while(index<count)result[index++]="";
        return result;
    }

    private static String decode(String raw,Property p)throws IOException{
        // Android 2.1 can quote every byte. A quoted =5C is literal data, even before 'n'.
        if(raw.indexOf('\\')>=0)raw=unescape(raw);
        if(p.qp()){
            byte[] data=raw.getBytes(StandardCharsets.UTF_8);
            int length=0;
            for(int i=0;i<data.length;i++){
                if(data[i]!='='){data[length++]=data[i];continue;}
                if(i+2>=data.length)throw invalid();
                int a=Character.digit(data[++i],16),b=Character.digit(data[++i],16);
                if(a<0||b<0)throw invalid();
                data[length++]=(byte)(a*16+b);
            }
            raw=utf8(data,0,length);
        }
        return raw.replace("\r\n","\n").replace('\r','\n');
    }

    private static String unescape(String raw)throws IOException{
        StringBuilder text=new StringBuilder();
        for(int i=0;i<raw.length();i++){
            char ch=raw.charAt(i);
            if(ch=='\\'){
                if(++i==raw.length())throw invalid();
                ch=raw.charAt(i);
                if(ch=='n'||ch=='N')ch='\n';
                else if("\\;,:".indexOf(ch)<0)text.append('\\');
            }
            text.append(ch);
        }
        return text.toString();
    }
}
