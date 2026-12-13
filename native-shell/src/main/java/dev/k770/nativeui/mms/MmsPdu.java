package dev.k770.nativeui.mms;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Bounded WAP MMS Encapsulation / WSP multipart codec; never follows references. */
public final class MmsPdu {
    public static final int SEND_REQ=128,SEND_CONF=129,NOTIFICATION=130,RETRIEVE=132;
    public static final class Part {public String mime="",id="",name="";public byte[] data=new byte[0];}
    public static final class Decoded {
        public int type, response=-1, retrieve=-1; public long size; public String transaction="",from="",to="",subject="",location="",contentType="";
        /** Seconds from receipt if relative, otherwise Unix seconds. -1 means absent. */
        public long expirySeconds=-1;
        public boolean relativeExpiry;
        public String messageClass="";
        public final List<Part> parts=new ArrayList<>();
    }
    private MmsPdu(){}
    private static IOException bad(){return new IOException("Malformed or unsupported MMS PDU; original payload preserved");}
    private static final class Cursor {
        final byte[] b; int p;final int end;
        Cursor(byte[] b){this(b,0,b.length);} Cursor(byte[] b,int p,int end){this.b=b;this.p=p;this.end=end;}
        int remaining(){return end-p;} int peek()throws IOException{if(p>=end)throw bad();return b[p]&255;}
        int octet()throws IOException{int n=peek();p++;return n;}
        int uint()throws IOException{long n=0;for(int i=0;i<5;i++){int v=octet();n=(n<<7)|(v&127);if(n>Integer.MAX_VALUE)throw bad();if((v&128)==0)return (int)n;}throw bad();}
        int length()throws IOException{int n=octet();if(n==31)return uint();if(n>30)throw bad();return n;}
        Cursor slice(int n)throws IOException{if(n<0||n>remaining())throw bad();Cursor c=new Cursor(b,p,p+n);p+=n;return c;}
        byte[] bytes(int n)throws IOException{Cursor c=slice(n);return Arrays.copyOfRange(b,c.p,c.end);}
        String text()throws IOException{if(peek()==127)p++;int start=p;while(octet()!=0){if(p-start>MAX_STRING)throw bad();}return new String(b,start,p-start-1,StandardCharsets.ISO_8859_1);}
        long integer()throws IOException{return peek()>=128?octet()&127:longInteger();}
        long longInteger()throws IOException{
            int n=octet();
            if(n<1||n>8||(n>1&&peek()==0))throw bad();
            long v=0;
            for(int i=0;i<n;i++){
                int x=octet();
                if(v>(Long.MAX_VALUE-x)/256)throw bad();
                v=v*256+x;
            }
            return v;
        }
        String encoded()throws IOException{if(peek()>31)return utf8(text().getBytes(StandardCharsets.ISO_8859_1));Cursor c=slice(length());long charset=c.integer();byte[] value=c.text().getBytes(StandardCharsets.ISO_8859_1);if(c.remaining()!=0)throw bad();if(charset==106)return utf8(value);if(charset==3||charset==4)return new String(value,charset==3?StandardCharsets.US_ASCII:StandardCharsets.ISO_8859_1);if(charset==1000){try{return StandardCharsets.UTF_16.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(value)).toString();}catch(CharacterCodingException ex){throw bad();}}throw bad();}
        void skip()throws IOException{int n=peek();if(n<=31)slice(length());else if(n>=128)octet();else text();}
    }
    private static final int MAX_STRING=16384;
    private static final String[] CLASSES={"personal","advertisement","informational","auto"};
    private static String classToken(String token)throws IOException{
        // WSP Token-text excludes controls, non-ASCII and HTTP separators.
        if(token==null||token.isEmpty()||token.length()>MAX_STRING)throw bad();
        for(int i=0;i<token.length();i++){
            char ch=token.charAt(i);
            if(ch<=32||ch>=127||"()<>@,;:\\\"/[]?={}".indexOf(ch)>=0)throw bad();
        }
        return token.toLowerCase(Locale.ROOT);
    }
    private static String messageClass(Cursor c)throws IOException{
        if(c.peek()<127)return classToken(c.text());
        int index=c.octet()-128;
        if(index<0||index>=CLASSES.length)throw bad();
        return CLASSES[index];
    }
    private static void expiry(Cursor c,Decoded d)throws IOException{
        // A token and an Integer-value fitting a Java long always fit a Short-length.
        int length=c.octet();
        if(length<2||length>10)throw bad();
        Cursor value=c.slice(length);
        int token=value.octet();
        if(token!=0x80&&token!=0x81)throw bad();
        boolean relative=token==0x81;
        // Date-value requires Long-integer. Delta-seconds also permits Short-integer.
        long seconds=relative?value.integer():value.longInteger();
        if(value.remaining()!=0)throw bad();
        if(d.expirySeconds!=-1&&(d.expirySeconds!=seconds||d.relativeExpiry!=relative))throw bad();
        d.expirySeconds=seconds;
        d.relativeExpiry=relative;
    }
    private static String single(String previous,String value,boolean duplicate)throws IOException{
        if(duplicate&&!previous.equals(value))throw bad();
        return value;
    }
    private static String utf8(byte[] value)throws IOException{try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(value)).toString();}catch(CharacterCodingException ex){throw bad();}}
    private static String media(Cursor c)throws IOException{
        int n=c.peek();if(n<128)return c.text().toLowerCase(Locale.ROOT);n=c.octet()&127;
        switch(n){case 3:return "text/plain";case 0x1b:return "image/jpeg";case 0x1c:return "image/tiff";case 0x1d:return "image/png";case 0x1e:return "image/vnd.wap.wbmp";case 0x1a:return "image/gif";case 0x23:return "application/vnd.wap.multipart.mixed";case 0x33:return "application/vnd.wap.multipart.related";case 0x3e:return "application/vnd.wap.mms-message";default:return "application/octet-stream";}
    }
    private static String content(Cursor c)throws IOException{
        if(c.peek()>31)return media(c);Cursor value=c.slice(c.length());String type=media(value);while(value.remaining()>0){int param=value.peek();if(param>=128){value.octet();value.skip();}else{value.text();value.skip();}}return type;
    }
    public static Decoded decode(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length==0||bytes.length>MmsMessage.MAX_BYTES)throw bad();Cursor c=new Cursor(bytes);Decoded d=new Decoded();int headers=0,version=-1;boolean body=false;
        boolean[] seen=new boolean[128];
        while(c.remaining()>0){if(++headers>128)throw bad();int h=c.octet();if(h<128)throw bad();
            boolean duplicate=seen[h-128];
            seen[h-128]=true;
            switch(h){
                case 0x8c:if(duplicate)throw bad();d.type=c.octet();break;
                case 0x98:d.transaction=single(d.transaction,c.text(),duplicate);break;
                case 0x8d:{int v=c.octet();if((v&0xf0)!=0x90||(duplicate&&v!=version))throw bad();version=v;break;}
                case 0x89:{
                    Cursor f=c.slice(c.length());int token=f.octet();
                    if(token!=128&&token!=129)throw bad();
                    d.from=single(d.from,token==128?f.encoded():"",duplicate);
                    if(f.remaining()!=0)throw bad();break;
                }
                case 0x97:d.to=c.encoded();break;
                case 0x96:d.subject=single(d.subject,c.encoded(),duplicate);break;
                case 0x83:d.location=single(d.location,c.text(),duplicate);break;
                case 0x8e:{long size=c.integer();if(duplicate&&d.size!=size)throw bad();d.size=size;break;}
                case 0x88:expiry(c,d);break;
                case 0x8a:d.messageClass=single(d.messageClass,messageClass(c),duplicate);break;
                case 0x92:d.response=c.octet();break;
                case 0x99:d.retrieve=c.octet();break;
                case 0x84:d.contentType=content(c);body=true;break;
                default:c.skip();
            }
            if(body)break;
        }
        if(version<0||d.type==0)throw bad();
        if(d.type==NOTIFICATION&&(body||d.location.isEmpty()||d.transaction.isEmpty()||d.size<=0))throw bad();
        if(d.type==SEND_CONF&&(d.response<128||d.transaction.isEmpty()))throw bad();
        if(body){
            if(d.contentType.equals("application/vnd.wap.multipart.related")||d.contentType.equals("application/vnd.wap.multipart.mixed")){
                int count=c.uint();if(count<1||count>MmsMessage.MAX_PARTS)throw bad();
                for(int i=0;i<count;i++){int hl=c.uint(),dl=c.uint();Cursor partHeader=c.slice(hl);Part part=new Part();part.mime=content(partHeader);int fields=0;
                    while(partHeader.remaining()>0){if(++fields>32)throw bad();int h=partHeader.peek();if(h<128){String name=partHeader.text();String value=partHeader.text();if(name.equalsIgnoreCase("Content-ID"))part.id=value;else if(name.equalsIgnoreCase("Content-Location"))part.name=value;}
                        else{partHeader.octet();if(h==0xc0)part.id=partHeader.text();else if(h==0x8e)part.name=partHeader.text();else partHeader.skip();}}
                    part.data=c.bytes(dl);d.parts.add(part);
                }
            }else{Part p=new Part();p.mime=d.contentType;p.data=c.bytes(c.remaining());d.parts.add(p);}
        }
        if(c.remaining()!=0||((d.type==SEND_REQ||d.type==RETRIEVE)&&!body&&d.retrieve<=128))throw bad();return d;
    }
    private static void uint(ByteArrayOutputStream o,int v){int shift=0;while((v>>>shift)>127)shift+=7;for(;shift>0;shift-=7)o.write(((v>>>shift)&127)|128);o.write(v&127);}
    private static void len(ByteArrayOutputStream o,int n){if(n<31)o.write(n);else{o.write(31);uint(o,n);}}
    private static void writeExpiry(ByteArrayOutputStream o,long seconds,boolean relative)throws IOException{
        if(seconds<0)throw new IOException("Negative MMS expiry");
        if(relative&&seconds==0)return;
        o.write(0x88);
        if(relative&&seconds<=127){
            len(o,2);o.write(0x81);o.write(0x80|(int)seconds);
            return;
        }
        int bytes=1;
        for(long n=seconds;n>255;n>>>=8)bytes++;
        len(o,bytes+2);
        o.write(relative?0x81:0x80);
        o.write(bytes);
        for(int shift=(bytes-1)*8;shift>=0;shift-=8)o.write((int)(seconds>>>shift));
    }
    private static void writeMessageClass(ByteArrayOutputStream o,String value)throws IOException{
        String token=classToken(value);
        o.write(0x8a);
        for(int i=0;i<CLASSES.length;i++){
            if(token.equals(CLASSES[i])){o.write(128+i);return;}
        }
        text(o,token);
    }
    private static void text(ByteArrayOutputStream o,String s)throws IOException{byte[] b=s.getBytes(StandardCharsets.UTF_8);if(b.length>MAX_STRING||s.indexOf(0)>=0)throw bad();if(b.length>0&&(b[0]&255)>=128)o.write(127);o.write(b);o.write(0);}
    private static void encoded(ByteArrayOutputStream o,String s)throws IOException{ByteArrayOutputStream v=new ByteArrayOutputStream();v.write(0xea);text(v,s);len(o,v.size());o.write(v.toByteArray());}
    private static String color(int value){return String.format(Locale.ROOT,"#%06x",value&0xffffff);}
    private static void background(StringBuilder smil,int value){
        if(value!=0)smil.append(" background-color=\"").append(color(value)).append("\"");
    }
    private static void attachment(List<Part> parts,StringBuilder smil,String stem,String mime,byte[] data,boolean textTop)throws IOException{
        if(!allowed(mime))throw new IOException("Attachment type not supported");
        Part p=new Part();p.id=p.name=stem+extension(mime);p.mime=mime;p.data=data;
        parts.add(p);
        // Only generated ASCII part names appear in SMIL, never a local file name.
        if(mime.startsWith("image/")){
            smil.append("<img src=\"").append(p.name).append("\" region=\"").append(textTop?"BottomImage":"Image").append("\"/>");
        }else smil.append("<audio src=\"").append(p.name).append("\"/>");
    }
    public static byte[] send(MmsMessage m,String transaction)throws IOException{
        return send(m,transaction,0);
    }
    /** Relative expiry in seconds, or zero to leave expiry to the MMSC. */
    public static byte[] send(MmsMessage m,String transaction,long expirySeconds)throws IOException{
        return send(m,transaction,expirySeconds,true,"personal");
    }
    /** Absolute expiry uses Unix seconds. Only a zero relative expiry omits the header. */
    public static byte[] send(MmsMessage m,String transaction,long expirySeconds,boolean relativeExpiry,String messageClass)throws IOException{
        if(!MmsMessage.recipient(m.recipient)||m.slides.isEmpty())throw new IOException("MMS requires a phone number and bounded message content");
        m.validateSlides();
        int sharedBackground=m.slides.get(0).background;
        for(MmsMessage.Slide s:m.slides)if(s.background!=sharedBackground){sharedBackground=0;break;}
        List<Part> parts=new ArrayList<>();
        StringBuilder smil=new StringBuilder("<smil><head><layout><root-layout width=\"240\" height=\"240\"");
        background(smil,sharedBackground);
        smil.append("/><region id=\"Image\" left=\"0\" top=\"0\" width=\"240\" height=\"160\" fit=\"meet\"/>")
            .append("<region id=\"Text\" left=\"0\" top=\"160\" width=\"240\" height=\"80\"/>")
            .append("<region id=\"TopText\" left=\"0\" top=\"0\" width=\"240\" height=\"80\"/>")
            .append("<region id=\"BottomImage\" left=\"0\" top=\"80\" width=\"240\" height=\"160\" fit=\"meet\"/></layout></head><body>");
        for(int i=0;i<m.slides.size();i++){
            MmsMessage.Slide s=m.slides.get(i);
            smil.append("<par dur=\"").append(s.durationMs()).append("ms\"");
            if(sharedBackground==0)background(smil,s.background);
            smil.append(">");
            if(s.media.length>0)attachment(parts,smil,"media"+i,s.mime,s.media,s.textTop);
            if(s.audio.length>0)attachment(parts,smil,"audio"+i,s.audioMime,s.audio,false);
            if(!s.text.isEmpty()){
                Part p=new Part();p.id=p.name="text"+i+".txt";p.mime="text/plain";
                p.data=s.text.getBytes(StandardCharsets.UTF_8);parts.add(p);
                smil.append("<text src=\"").append(p.name).append("\" region=\"").append(s.textTop?"TopText":"Text").append("\"");
                if(s.foreground==0)smil.append("/>");
                else smil.append("><param name=\"foreground-color\" value=\"").append(color(s.foreground)).append("\"/></text>");
            }
            smil.append("</par>");
        }
        smil.append("</body></smil>");Part root=new Part();root.id=root.name="presentation.smil";root.mime="application/smil";root.data=smil.toString().getBytes(StandardCharsets.UTF_8);parts.add(0,root);
        ByteArrayOutputStream o=new ByteArrayOutputStream();o.write(0x8c);o.write(SEND_REQ);o.write(0x98);text(o,transaction);o.write(0x8d);o.write(0x92);o.write(0x89);o.write(1);o.write(0x81);o.write(0x97);encoded(o,m.recipient+"/TYPE=PLMN");if(!m.subject.isEmpty()){o.write(0x96);encoded(o,m.subject);}
        writeMessageClass(o,messageClass);
        writeExpiry(o,expirySeconds,relativeExpiry);
        o.write(0x86);o.write(0x81);o.write(0x90);o.write(0x81);o.write(0x84);
        ByteArrayOutputStream ct=new ByteArrayOutputStream();ct.write(0xb3);ct.write(0x8a);text(ct,"<presentation.smil>");ct.write(0x89);text(ct,"application/smil");len(o,ct.size());o.write(ct.toByteArray());uint(o,parts.size());
        for(Part p:parts){ByteArrayOutputStream h=new ByteArrayOutputStream();if(p.mime.equals("text/plain")){h.write(3);h.write(0x83);h.write(0x81);h.write(0xea);}else text(h,p.mime);h.write(0xc0);h.write(34);text(h,"<"+p.id+">");h.write(0x8e);text(h,p.name);uint(o,h.size());uint(o,p.data.length);o.write(h.toByteArray());o.write(p.data);}
        if(o.size()>MmsMessage.MAX_BYTES)throw new IOException("Encoded MMS exceeds 600 KB safety limit");return o.toByteArray();
    }
    public static boolean allowed(String mime){return MmsMessage.allowedMedia(mime);}
    private static String extension(String mime){if(mime.equals("image/jpeg"))return ".jpg";if(mime.equals("image/png"))return ".png";if(mime.equals("image/gif"))return ".gif";if(mime.equals("audio/amr"))return ".amr";if(mime.equals("audio/3gpp"))return ".3gp";if(mime.equals("audio/mp4"))return ".m4a";if(mime.equals("audio/mpeg"))return ".mp3";return ".aac";}
    private static int parseColor(String value)throws SAXException{
        if(value==null||!value.startsWith("#"))return 0;
        if(!value.matches("#[0-9a-fA-F]{6}"))throw new SAXException("SMIL color");
        return 0xff000000|Integer.parseInt(value.substring(1),16);
    }
    private static void duration(MmsMessage.Slide slide,String value)throws SAXException{
        if(value==null)return;
        int ms;
        if(value.matches("[0-9]{1,5}ms")){
            ms=Integer.parseInt(value.substring(0,value.length()-2));
        }else if(value.matches("[0-9]{1,2}(\\.[0-9]{1,3})?s?")){
            String seconds=value.endsWith("s")?value.substring(0,value.length()-1):value;
            ms=new java.math.BigDecimal(seconds).movePointRight(3).intValueExact();
        }else throw new SAXException("SMIL duration");
        if(ms<1000||ms>60000)throw new SAXException("SMIL duration");
        slide.seconds=ms/1000;slide.extraMillis=ms%1000;
    }
    private static void addMedia(MmsMessage.Slide slide,String tag,Part p)throws SAXException{
        boolean image=tag.equals("img");
        if(p.data.length==0||!allowed(p.mime)||!p.mime.startsWith(image?"image/":"audio/"))
            throw new SAXException("Invalid SMIL media");
        if(slide.media.length>0){
            if(slide.audio.length>0||image==slide.mime.startsWith("image/"))throw new SAXException("Duplicate SMIL media");
            if(!image){
                slide.audio=p.data;slide.audioMime=p.mime;slide.audioName=p.name;
                return;
            }
            // Audio first. Keep standalone sound in the legacy slot until an image arrives.
            slide.audio=slide.media;slide.audioMime=slide.mime;slide.audioName=slide.name;
        }
        slide.media=p.data;slide.mime=p.mime;slide.name=p.name;
    }
    public static void presentation(Decoded d,MmsMessage m)throws IOException{
        m.sender=d.from;m.recipient=d.to;m.subject=d.subject;final Map<String,Part> references=new HashMap<>();Part smil=null;
        for(Part p:d.parts){String id=p.id;if(id.startsWith("\""))id=id.substring(1);if(id.startsWith("<")&&id.endsWith(">"))id=id.substring(1,id.length()-1);if(!id.isEmpty())references.put(id,p);if(!p.name.isEmpty())references.put(p.name,p);if(p.mime.equals("application/smil")||p.mime.equals("application/smil+xml")){if(smil!=null||p.data.length>32768)throw bad();smil=p;}}
        m.slides.clear();if(smil!=null){try{
            String xmlText=utf8(smil.data);if(xmlText.contains("<!"))throw bad();
            SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);
            // Android's Expat does not expose Xerces' disallow-doctype feature.
            // Strict UTF-8 conversion and rejecting markup declarations precede parsing.
            for(String feature:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities"})try{f.setFeature(feature,false);}catch(javax.xml.parsers.ParserConfigurationException|SAXNotRecognizedException|SAXNotSupportedException unavailable){}
            f.newSAXParser().parse(new InputSource(new StringReader(xmlText)),new DefaultHandler(){
                MmsMessage.Slide slide;
                int depth,elements,rootBackground,textDepth;
                @Override public InputSource resolveEntity(String publicId,String systemId)throws SAXException{throw new SAXException("External entities refused");}
                @Override public void startElement(String uri,String local,String q,Attributes a)throws SAXException{
                    if(++depth>16||++elements>512)throw new SAXException("SMIL bounds");
                    String tag=local.isEmpty()?q:local;
                    if(tag.equals("root-layout")&&slide==null){
                        rootBackground=parseColor(a.getValue("background-color"));
                    }else if(tag.equals("par")){
                        if(slide!=null||m.slides.size()>=MmsMessage.MAX_SLIDES)throw new SAXException("SMIL slides");
                        slide=new MmsMessage.Slide();
                        duration(slide,a.getValue("dur"));
                        String bg=a.getValue("background-color");
                        slide.background=bg==null?rootBackground:parseColor(bg);
                        m.slides.add(slide);
                    }else if(slide!=null&&tag.equals("param")&&textDepth!=0&&depth==textDepth+1
                            &&"foreground-color".equals(a.getValue("name"))){
                        slide.foreground=parseColor(a.getValue("value"));
                    }else if(slide!=null&&(tag.equals("img")||tag.equals("text")||tag.equals("audio"))){
                        String src=a.getValue("src");
                        Part p=references.get(src!=null&&src.startsWith("cid:")?src.substring(4):src);
                        if(p==null)throw new SAXException("Missing local MMS part");
                        if(tag.equals("text")){
                            if(!p.mime.equals("text/plain")||textDepth!=0)throw new SAXException("Invalid SMIL text");
                            try{slide.text=utf8(p.data);}catch(IOException ex){throw new SAXException(ex);}
                            if(slide.text.length()>MmsMessage.MAX_TEXT)throw new SAXException("SMIL text bounds");
                            slide.textTop="TopText".equals(a.getValue("region"));textDepth=depth;
                        }else addMedia(slide,tag,p);
                    }
                }
                @Override public void endElement(String uri,String local,String q){
                    if((local.isEmpty()?q:local).equals("par"))slide=null;
                    if(depth==textDepth)textDepth=0;
                    depth--;
                }
            });
            // Repeated references must also fit the private store's aggregate byte limit.
            m.validateSlides();
        }catch(Exception invalid){m.slides.clear();throw new IOException("MMS presentation could not be decoded; original parts preserved");}}
        if(m.slides.isEmpty()){for(Part p:d.parts){if(p.mime.equals("text/plain")||allowed(p.mime)){if(m.slides.size()>=MmsMessage.MAX_SLIDES)throw bad();MmsMessage.Slide s=new MmsMessage.Slide();if(p.mime.equals("text/plain")){s.text=utf8(p.data);if(s.text.length()>MmsMessage.MAX_TEXT)throw bad();}else{s.mime=p.mime;s.name=p.name;s.media=p.data;}m.slides.add(s);}}}
    }
}
