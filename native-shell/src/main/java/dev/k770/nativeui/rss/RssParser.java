package dev.k770.nativeui.rss;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.ext.DefaultHandler2;

/** Streaming RSS 2 / Atom parser; never evaluates markup, DTDs or entities. */
public final class RssParser {
    public static final int MAX_DOCUMENT_BYTES=1024*1024;
    private static final String ATOM="http://www.w3.org/2005/Atom";
    public static final class Result {
        public String title="";
        public final List<RssData.Item> items=new ArrayList<>();
    }
    private RssParser(){}
    public static Result parse(byte[] bytes,String base)throws IOException {
        if(bytes.length>MAX_DOCUMENT_BYTES)throw new IOException("Feed exceeds 1 MiB.");
        return parse(new ByteArrayInputStream(bytes),base);
    }
    public static Result parse(InputStream input,String base)throws IOException {
        RssUrls.require(base);
        try{
            SAXParserFactory factory=SAXParserFactory.newInstance();factory.setNamespaceAware(true);factory.setValidating(false);
            XMLReader reader=factory.newSAXParser().getXMLReader();
            // Expat (Android) does not implement every Xerces feature. The mandatory
            // lexical handler rejects every DTD, including internal entity declarations.
            reader.setFeature("http://xml.org/sax/features/external-general-entities",false);
            reader.setFeature("http://xml.org/sax/features/external-parameter-entities",false);
            Handler handler=new Handler(base);reader.setContentHandler(handler);reader.setErrorHandler(handler);reader.setEntityResolver(handler);
            reader.setProperty("http://xml.org/sax/properties/lexical-handler",handler);
            reader.parse(new InputSource(new LimitedInput(input)));
            if(!handler.validRoot)throw new IOException("This is not an RSS 2 or Atom feed.");
            return handler.result;
        }catch(IOException bad){throw bad;}catch(Exception bad){throw new IOException("Cannot read feed: invalid or unsafe XML.",bad);}
    }
    static final class LimitedInput extends java.io.FilterInputStream {
        int count;
        LimitedInput(InputStream in){super(in);}
        private void add(int n)throws IOException{if(n>0){count+=n;if(count>MAX_DOCUMENT_BYTES)throw new IOException("Feed exceeds 1 MiB.");}}
        @Override public int read()throws IOException{int n=super.read();add(n<0?0:1);return n;}
        @Override public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,Math.min(len,MAX_DOCUMENT_BYTES-count+1));add(n);return n;}
    }
    private static final class Handler extends DefaultHandler2 {
        final String base;final Result result=new Result();final Set<String> ids=new HashSet<>();
        boolean validRoot,atom;int depth,nodes,characters,itemDepth,captureDepth;
        RssData.Item item;String field="";final StringBuilder capture=new StringBuilder();
        Handler(String base){this.base=base;}
        @Override public void startDTD(String n,String pub,String sys)throws SAXException{throw new SAXException("DTDs disabled");}
        @Override public InputSource resolveEntity(String pub,String sys)throws SAXException{throw new SAXException("External entities disabled");}
        @Override public InputSource resolveEntity(String n,String pub,String baseUri,String sys)throws SAXException{throw new SAXException("External entities disabled");}
        @Override public void skippedEntity(String name)throws SAXException{throw new SAXException("Entities disabled");}
        @Override public void error(org.xml.sax.SAXParseException e)throws SAXException{throw e;}
        @Override public void fatalError(org.xml.sax.SAXParseException e)throws SAXException{throw e;}
        @Override public void startElement(String uri,String local,String q,Attributes attrs)throws SAXException {
            depth++;if(depth>32||++nodes>20000)throw new SAXException("Feed structure limit");
            String n=local.isEmpty()?q:local;
            if(depth==1){atom=n.equals("feed")&&uri.equals(ATOM);validRoot=atom||n.equals("rss")&&uri.isEmpty()&&"2.0".equals(attrs.getValue("version"));if(!validRoot)throw new SAXException("Unsupported feed");}
            if(item==null&&result.items.size()<RssData.MAX_ITEMS&&((atom&&depth==2&&n.equals("entry")&&uri.equals(ATOM))||(!atom&&depth==3&&n.equals("item")&&uri.isEmpty()))){item=new RssData.Item();itemDepth=depth;}
            if(captureDepth>0){if(n.equals("br")||n.equals("p")||n.equals("div"))append("\n");return;}
            boolean direct=item!=null&&depth==itemDepth+1;
            if(atom&&direct&&n.equals("link")){
                String rel=attrs.getValue("rel"),type=attrs.getValue("type");
                if((rel==null||rel.isEmpty()||rel.equals("alternate"))&&(type==null||type.isEmpty()||type.equals("text/html")||type.equals("application/xhtml+xml"))&&item.link.isEmpty())item.link=RssUrls.optional(base,attrs.getValue("href"));
            }
            String next="";
            if(direct){
                if(n.equals("title"))next="title";
                else if(atom&&(n.equals("id")))next="id";
                else if(!atom&&n.equals("guid"))next="id";
                else if(!atom&&n.equals("link"))next="link";
                else if(n.equals("pubDate")||n.equals("published")||n.equals("updated")||n.equals("date"))next="date";
                else if(n.equals("encoded")||n.equals("content"))next="content";
                else if(n.equals("description")||n.equals("summary"))next="summary";
            }else if(item==null&&n.equals("title")&&((atom&&depth==2)||(!atom&&depth==3)))next="feedtitle";
            if(!next.isEmpty()){field=next;captureDepth=depth;capture.setLength(0);}
        }
        void append(String value){if(capture.length()<16000)capture.append(value,0,Math.min(value.length(),16000-capture.length()));}
        @Override public void characters(char[] ch,int start,int length)throws SAXException{
            characters+=length;if(characters>MAX_DOCUMENT_BYTES)throw new SAXException("Feed text limit");
            if(captureDepth>0&&capture.length()<16000)capture.append(ch,start,Math.min(length,16000-capture.length()));
        }
        @Override public void endElement(String uri,String local,String q){
            if(depth==captureDepth){String value=plain(capture.toString());
                if(field.equals("feedtitle"))result.title=RssData.bound(value,RssData.MAX_TITLE);
                else if(item!=null)switch(field){
                    case "title":item.title=RssData.bound(value,RssData.MAX_TITLE);break;
                    case "id":item.id=RssData.bound(value,RssData.MAX_ID);break;
                    case "link":item.link=RssUrls.optional(base,value);break;
                    case "date":if(item.date.isEmpty()||!local.equals("updated"))item.date=RssData.bound(value,RssData.MAX_DATE);break;
                    case "content":item.body=RssData.bound(value,RssData.MAX_BODY);break;
                    case "summary":if(item.body.isEmpty())item.body=RssData.bound(value,RssData.MAX_BODY);break;
                    default:break;
                }
                captureDepth=0;field="";capture.setLength(0);
            }
            if(item!=null&&depth==itemDepth){
                if(item.title.isEmpty())item.title="Untitled";
                if(item.id.isEmpty())item.id=RssData.bound(item.link.isEmpty()?item.title+"\n"+item.date:item.link,RssData.MAX_ID);
                if(ids.add(item.id))result.items.add(item);item=null;itemDepth=0;
            }
            depth--;
        }
    }
    /** A plain-text projection only. Never hand feed-controlled markup to a renderer. */
    public static String plain(String value){
        String s=value.replaceAll("(?is)<(script|style)\\b[^>]*>.*?</\\1\\s*>","")
            .replaceAll("(?i)<(?:br\\s*/?|/p|/div)\\s*>","\n").replaceAll("(?s)<[^>]{0,4096}>","");
        s=s.replace("&nbsp;"," ").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&apos;","'").replace("&amp;","&");
        return s.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").replaceAll("[ \\t]+"," ").replaceAll(" *\n *","\n").trim();
    }
}
