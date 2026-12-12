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
        long integer()throws IOException{int n=octet();if(n>=128)return n&127;if(n<1||n>8)throw bad();long v=0;for(int i=0;i<n;i++){int x=octet();if(v>(Long.MAX_VALUE-x)/256)throw bad();v=v*256+x;}return v;}
        String encoded()throws IOException{if(peek()>31)return utf8(text().getBytes(StandardCharsets.ISO_8859_1));Cursor c=slice(length());long charset=c.integer();byte[] value=c.text().getBytes(StandardCharsets.ISO_8859_1);if(c.remaining()!=0)throw bad();if(charset==106)return utf8(value);if(charset==3||charset==4)return new String(value,charset==3?StandardCharsets.US_ASCII:StandardCharsets.ISO_8859_1);if(charset==1000){try{return StandardCharsets.UTF_16.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(value)).toString();}catch(CharacterCodingException ex){throw bad();}}throw bad();}
        void skip()throws IOException{int n=peek();if(n<=31)slice(length());else if(n>=128)octet();else text();}
    }
    private static final int MAX_STRING=16384;
    private static String utf8(byte[] value)throws IOException{try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(value)).toString();}catch(CharacterCodingException ex){throw bad();}}
    private static String media(Cursor c)throws IOException{
        int n=c.peek();if(n<128)return c.text().toLowerCase(Locale.ROOT);n=c.octet()&127;
        switch(n){case 3:return "text/plain";case 0x1b:return "image/jpeg";case 0x1c:return "image/tiff";case 0x1d:return "image/png";case 0x1e:return "image/vnd.wap.wbmp";case 0x1a:return "image/gif";case 0x23:return "application/vnd.wap.multipart.mixed";case 0x33:return "application/vnd.wap.multipart.related";case 0x3e:return "application/vnd.wap.mms-message";default:return "application/octet-stream";}
    }
    private static String content(Cursor c)throws IOException{
        if(c.peek()>31)return media(c);Cursor value=c.slice(c.length());String type=media(value);while(value.remaining()>0){int param=value.peek();if(param>=128){value.octet();value.skip();}else{value.text();value.skip();}}return type;
    }
    public static Decoded decode(byte[] bytes)throws IOException{
        if(bytes==null||bytes.length==0||bytes.length>MmsMessage.MAX_BYTES)throw bad();Cursor c=new Cursor(bytes);Decoded d=new Decoded();int headers=0;boolean body=false,version=false;
        while(c.remaining()>0){if(++headers>128)throw bad();int h=c.octet();if(h<128)throw bad();
            switch(h){
                case 0x8c:if(d.type!=0)throw bad();d.type=c.octet();break;
                case 0x98:d.transaction=c.text();break;
                case 0x8d:if((c.octet()&0xf0)!=0x90)throw bad();version=true;break;
                case 0x89:{Cursor f=c.slice(c.length());int token=f.octet();if(token==128)d.from=f.encoded();else if(token!=129)throw bad();if(f.remaining()!=0)throw bad();break;}
                case 0x97:d.to=c.encoded();break;
                case 0x96:d.subject=c.encoded();break;
                case 0x83:d.location=c.text();break;
                case 0x8e:d.size=c.integer();break;
                case 0x92:d.response=c.octet();break;
                case 0x99:d.retrieve=c.octet();break;
                case 0x84:d.contentType=content(c);body=true;break;
                default:c.skip();
            }
            if(body)break;
        }
        if(!version||d.type==0)throw bad();
        if(d.type==NOTIFICATION&&(d.location.isEmpty()||d.transaction.isEmpty()||d.size<=0))throw bad();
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
    private static void text(ByteArrayOutputStream o,String s)throws IOException{byte[] b=s.getBytes(StandardCharsets.UTF_8);if(b.length>MAX_STRING||s.indexOf(0)>=0)throw bad();if(b.length>0&&(b[0]&255)>=128)o.write(127);o.write(b);o.write(0);}
    private static void encoded(ByteArrayOutputStream o,String s)throws IOException{ByteArrayOutputStream v=new ByteArrayOutputStream();v.write(0xea);text(v,s);len(o,v.size());o.write(v.toByteArray());}
    private static String xml(String s){return s.replace("&","&amp;").replace("<","&lt;").replace("\"","&quot;");}
    public static byte[] send(MmsMessage m,String transaction)throws IOException{
        if(!MmsMessage.recipient(m.recipient)||m.slides.isEmpty()||m.slides.size()>MmsMessage.MAX_SLIDES||m.payloadBytes()>MmsMessage.MAX_BYTES)throw new IOException("MMS requires a phone number and bounded message content");
        List<Part> parts=new ArrayList<>();StringBuilder smil=new StringBuilder("<smil><head><layout><root-layout width=\"240\" height=\"240\"/><region id=\"Image\" left=\"0\" top=\"0\" width=\"240\" height=\"160\" fit=\"meet\"/><region id=\"Text\" left=\"0\" top=\"160\" width=\"240\" height=\"80\"/><region id=\"TopText\" left=\"0\" top=\"0\" width=\"240\" height=\"80\"/><region id=\"BottomImage\" left=\"0\" top=\"80\" width=\"240\" height=\"160\" fit=\"meet\"/></layout></head><body>");
        for(int i=0;i<m.slides.size();i++){MmsMessage.Slide s=m.slides.get(i);if(s.seconds<1||s.seconds>60||s.text.length()>MmsMessage.MAX_TEXT)throw bad();smil.append("<par dur=\"").append(s.seconds).append("s\">");
            if(s.media.length>0){if(!allowed(s.mime))throw new IOException("Attachment type not supported");String name="media"+i+extension(s.mime);Part p=new Part();p.id=name;p.name=name;p.mime=s.mime;p.data=s.media;parts.add(p);smil.append(s.mime.startsWith("image/")?"<img":"<audio").append(" src=\"").append(xml(name)).append("\" region=\"").append(s.textTop?"BottomImage":"Image").append("\"/>");}
            if(!s.text.isEmpty()){Part p=new Part();p.id=p.name="text"+i+".txt";p.mime="text/plain";p.data=s.text.getBytes(StandardCharsets.UTF_8);parts.add(p);smil.append("<text src=\"").append(p.name).append("\" region=\"").append(s.textTop?"TopText":"Text").append("\"/>");}smil.append("</par>");
        }
        smil.append("</body></smil>");Part root=new Part();root.id=root.name="presentation.smil";root.mime="application/smil";root.data=smil.toString().getBytes(StandardCharsets.UTF_8);parts.add(0,root);
        ByteArrayOutputStream o=new ByteArrayOutputStream();o.write(0x8c);o.write(SEND_REQ);o.write(0x98);text(o,transaction);o.write(0x8d);o.write(0x92);o.write(0x89);o.write(1);o.write(0x81);o.write(0x97);encoded(o,m.recipient+"/TYPE=PLMN");if(!m.subject.isEmpty()){o.write(0x96);encoded(o,m.subject);}o.write(0x8a);o.write(0x80);o.write(0x86);o.write(0x81);o.write(0x90);o.write(0x81);o.write(0x84);
        ByteArrayOutputStream ct=new ByteArrayOutputStream();ct.write(0xb3);ct.write(0x8a);text(ct,"<presentation.smil>");ct.write(0x89);text(ct,"application/smil");len(o,ct.size());o.write(ct.toByteArray());uint(o,parts.size());
        for(Part p:parts){ByteArrayOutputStream h=new ByteArrayOutputStream();if(p.mime.equals("text/plain")){h.write(3);h.write(0x83);h.write(0x81);h.write(0xea);}else text(h,p.mime);h.write(0xc0);h.write(34);text(h,"<"+p.id+">");h.write(0x8e);text(h,p.name);uint(o,h.size());uint(o,p.data.length);o.write(h.toByteArray());o.write(p.data);}
        if(o.size()>MmsMessage.MAX_BYTES)throw new IOException("Encoded MMS exceeds 600 KB safety limit");return o.toByteArray();
    }
    public static boolean allowed(String mime){return Arrays.asList("image/jpeg","image/png","image/gif","audio/amr","audio/3gpp","audio/mp4","audio/mpeg","audio/aac").contains(mime);}
    private static String extension(String mime){if(mime.equals("image/jpeg"))return ".jpg";if(mime.equals("image/png"))return ".png";if(mime.equals("image/gif"))return ".gif";if(mime.equals("audio/amr"))return ".amr";if(mime.equals("audio/3gpp"))return ".3gp";if(mime.equals("audio/mp4"))return ".m4a";if(mime.equals("audio/mpeg"))return ".mp3";return ".aac";}
    public static void presentation(Decoded d,MmsMessage m)throws IOException{
        m.sender=d.from;m.recipient=d.to;m.subject=d.subject;final Map<String,Part> references=new HashMap<>();Part smil=null;
        for(Part p:d.parts){String id=p.id;if(id.startsWith("\""))id=id.substring(1);if(id.startsWith("<")&&id.endsWith(">"))id=id.substring(1,id.length()-1);if(!id.isEmpty())references.put(id,p);if(!p.name.isEmpty())references.put(p.name,p);if(p.mime.equals("application/smil")||p.mime.equals("application/smil+xml")){if(smil!=null||p.data.length>32768)throw bad();smil=p;}}
        m.slides.clear();if(smil!=null){try{
            String xmlText=utf8(smil.data);if(xmlText.contains("<!"))throw bad();
            SAXParserFactory f=SAXParserFactory.newInstance();f.setNamespaceAware(true);
            // Android's Expat does not expose Xerces' disallow-doctype feature.
            // Strict UTF-8 conversion and rejecting markup declarations precede parsing.
            for(String feature:new String[]{"http://xml.org/sax/features/external-general-entities","http://xml.org/sax/features/external-parameter-entities"})try{f.setFeature(feature,false);}catch(javax.xml.parsers.ParserConfigurationException|SAXNotRecognizedException|SAXNotSupportedException unavailable){}
            f.newSAXParser().parse(new InputSource(new StringReader(xmlText)),new DefaultHandler(){MmsMessage.Slide slide;int depth,elements;
                @Override public InputSource resolveEntity(String publicId,String systemId)throws SAXException{throw new SAXException("External entities refused");}
                @Override public void startElement(String uri,String local,String q,Attributes a)throws SAXException{if(++depth>16||++elements>512)throw new SAXException("SMIL bounds");String tag=local.isEmpty()?q:local;
                    if(tag.equals("par")){if(slide!=null||m.slides.size()>=MmsMessage.MAX_SLIDES)throw new SAXException("SMIL slides");slide=new MmsMessage.Slide();String dur=a.getValue("dur");try{if(dur!=null){double seconds=dur.endsWith("ms")?Double.parseDouble(dur.substring(0,dur.length()-2))/1000:Double.parseDouble(dur.replace("s",""));if(!Double.isFinite(seconds)||seconds<1||seconds>60)throw new NumberFormatException();slide.seconds=(int)seconds;}}catch(NumberFormatException e){throw new SAXException("SMIL duration");}m.slides.add(slide);}
                    if(slide!=null&&(tag.equals("img")||tag.equals("text")||tag.equals("audio"))){String src=a.getValue("src");Part p=references.get(src!=null&&src.startsWith("cid:")?src.substring(4):src);if(p==null)throw new SAXException("Missing local MMS part");try{if(tag.equals("text")&&p.mime.equals("text/plain")){slide.text=utf8(p.data);if(slide.text.length()>MmsMessage.MAX_TEXT)throw bad();slide.textTop="TopText".equals(a.getValue("region"));}else if(allowed(p.mime)&&slide.media.length==0){slide.mime=p.mime;slide.name=p.name;slide.media=p.data;}}catch(IOException ex){throw new SAXException(ex);}}
                }
                @Override public void endElement(String uri,String local,String q){if((local.isEmpty()?q:local).equals("par"))slide=null;depth--;}
            });
        }catch(Exception invalid){m.slides.clear();throw new IOException("MMS presentation could not be decoded; original parts preserved");}}
        if(m.slides.isEmpty()){for(Part p:d.parts){if(p.mime.equals("text/plain")||allowed(p.mime)){if(m.slides.size()>=MmsMessage.MAX_SLIDES)throw bad();MmsMessage.Slide s=new MmsMessage.Slide();if(p.mime.equals("text/plain")){s.text=utf8(p.data);if(s.text.length()>MmsMessage.MAX_TEXT)throw bad();}else{s.mime=p.mime;s.name=p.name;s.media=p.data;}m.slides.add(s);}}}
    }
}
