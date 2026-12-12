package dev.k770.nativeui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Reads Sony THM archives. Display imports resolve image paths without changing archived bytes. */
public final class OriginalTheme {
    private static final int LIMIT = 8 * 1024 * 1024;
    public final String version;
    private final Map<String, byte[]> members;
    private final Map<String, List<Map<String,String>>> properties;

    private OriginalTheme(Map<String,byte[]> members, String version,
                          Map<String,List<Map<String,String>>> properties) {
        this.members = Collections.unmodifiableMap(members); this.version = version;
        this.properties = Collections.unmodifiableMap(properties);
    }
    public Set<String> memberNames() { return members.keySet(); }
    public Set<String> propertyNames() { return properties.keySet(); }
    public byte[] member(String name) throws IOException {
        byte[] value = members.get(name);
        if(value == null) throw new FileNotFoundException("Original THM member unavailable: " + name);
        return value.clone();
    }
    public List<Map<String,String>> declarations(String name) {
        List<Map<String,String>> values=properties.get(name);
        return values==null?Collections.emptyList():values;
    }
    public Map<String,String> unique(String name) throws IOException {
        List<Map<String,String>> values=declarations(name);
        if(values.size()!=1)throw new IOException("Original theme property missing or ambiguous: "+name);
        return values.get(0);
    }
    public byte[] image(String property) throws IOException {
        String source=unique(property).get("Source");
        if(source==null)throw new IOException("Original property has no image source: "+property);
        return member(source);
    }
    public int rgb(String property) throws IOException {
        String value=unique(property).get("Color");
        if(value!=null&&value.matches("#[0-9a-fA-F]{6}"))value="0x"+value.substring(1);
        if(value==null||!value.matches("0[xX][0-9a-fA-F]{6}"))
            throw new IOException("Original theme color syntax not established: "+property);
        return 0xff000000|Integer.parseInt(value.substring(2),16);
    }
    private static String text(byte[] bytes,int offset,int size)throws IOException {
        int end=offset;while(end<offset+size&&bytes[end]!=0)end++;
        for(int i=offset;i<end;i++)if((bytes[i]&255)<32)throw new IOException("Control byte in original TAR name");
        return StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes,offset,end-offset)).toString();
    }
    private static long octal(byte[] bytes,int offset,int size)throws IOException {
        long value=0;boolean digits=false;
        for(int i=offset;i<offset+size;i++){
            int c=bytes[i]&255;if(c==0||c==32){if(digits)break;continue;}
            if(c<'0'||c>'7')throw new IOException("Unsupported original TAR numeric field");
            digits=true;value=value*8+c-'0';if(value>LIMIT*2L)throw new IOException("Original TAR field exceeds bounds");
        }
        return value;
    }
    private static boolean zero(byte[] block){for(byte b:block)if(b!=0)return false;return true;}
    private static void fully(InputStream input,byte[] block)throws IOException {
        int at=0;while(at<block.length){int n=input.read(block,at,block.length-at);if(n<0)throw new EOFException("Truncated original THM");if(n==0){int c=input.read();if(c<0)throw new EOFException();block[at++]=(byte)c;}else at+=n;}
    }
    public static OriginalTheme read(InputStream input)throws IOException {
        return parse(input,false);
    }
    /** Accept repacked themes and the pinned factory Aperture XML correction. */
    public static OriginalTheme forDisplay(InputStream input)throws IOException {
        PushbackInputStream source=new PushbackInputStream(input,2);
        byte[] magic=new byte[2];
        fully(source,magic);
        source.unread(magic);
        if((magic[0]&255)!=0x1f||(magic[1]&255)!=0x8b)return parse(source,true);
        // Bound the compressed input separately from the expanded TAR budget in parse().
        // The caller still owns input, including when decompression fails.
        InputStream bounded=new FilterInputStream(source){
            private int remaining=LIMIT;
            @Override public int read()throws IOException {
                int b=super.read();
                if(b!=-1&&--remaining<0)throw new IOException("Compressed THM exceeds bounds");
                return b;
            }
            @Override public int read(byte[] b,int off,int len)throws IOException {
                int n=super.read(b,off,Math.min(len,remaining+1));
                if(n>0&&(remaining-=n)<0)throw new IOException("Compressed THM exceeds bounds");
                return n;
            }
        };
        return gzipTheme(new PushbackInputStream(bounded,8192));
    }

    // Exactly one RFC 1952 member. GZIPInputStream can silently consume trailing
    // garbage or concatenate streams, depending on how much it read ahead.
    private static OriginalTheme gzipTheme(PushbackInputStream input)throws IOException {
        CRC32 crc=new CRC32();
        DataInputStream header=new DataInputStream(new CheckedInputStream(input,crc));
        if(header.readUnsignedShort()!=0x1f8b||header.readUnsignedByte()!=8)
            throw new IOException("Unsupported gzip method");
        int flags=header.readUnsignedByte();
        if((flags&0xe0)!=0)throw new IOException("Reserved gzip flags");
        header.readFully(new byte[6]); // timestamp, extra flags, OS
        if((flags&4)!=0){
            int length=header.readUnsignedByte()|(header.readUnsignedByte()<<8);
            header.readFully(new byte[length]);
        }
        for(int flag:new int[]{8,16})if((flags&flag)!=0){
            while(header.readUnsignedByte()!=0){ /* ignore original name and comment */ }
        }
        if((flags&2)!=0){
            int expected=(int)crc.getValue()&65535;
            if((header.readUnsignedByte()|(header.readUnsignedByte()<<8))!=expected)
                throw new IOException("Bad gzip header checksum");
        }
        crc.reset();
        Inflater inflater=new Inflater(true);
        try{
            class Payload extends InflaterInputStream {
                Payload(){super(input,inflater,8192);}
                void restoreTrailer()throws IOException {
                    if(!inf.finished())throw new IOException("Incomplete compressed THM");
                    int remaining=inf.getRemaining();
                    input.unread(buf,len-remaining,remaining);
                }
            }
            Payload payload=new Payload();
            OriginalTheme theme=parse(new CheckedInputStream(payload,crc),true);
            payload.restoreTrailer();
            DataInputStream trailer=new DataInputStream(input);
            if(Integer.reverseBytes(trailer.readInt())!=(int)crc.getValue()
                    ||Integer.reverseBytes(trailer.readInt())!=inflater.getBytesWritten()
                    ||trailer.read()!=-1)throw new IOException("Invalid gzip trailer");
            return theme;
        }finally{inflater.end();}
    }
    private static String path(String name,boolean display,boolean directory)throws IOException {
        if(name.isEmpty()||name.startsWith("/")||name.indexOf('\\')>=0||name.indexOf(':')>=0)
            throw new IOException("Unsupported original THM member name");
        if(directory&&name.endsWith("/"))name=name.substring(0,name.length()-1);
        StringBuilder result=new StringBuilder();
        for(String part:name.split("/",-1)){
            if(part.isEmpty()||part.equals(".."))throw new IOException("Unsafe original THM member name");
            if(display&&part.equals("."))continue;
            if(result.length()>0)result.append('/');
            result.append(part);
        }
        if(display&&!directory&&(name.equals(".")||name.endsWith("/.")))
            throw new IOException("Directory used as theme file");
        return result.toString();
    }

    private static String displayDescriptor(Set<String> names)throws IOException {
        String found=null;
        for(String name:names){
            if(!name.substring(name.lastIndexOf('/')+1).equalsIgnoreCase("Theme.xml"))continue;
            if(found!=null)throw new IOException("Ambiguous Theme.xml descriptors");
            found=name;
        }
        if(found==null)throw new IOException("Original Theme.xml unavailable");
        return found;
    }

    private static String displayImage(String base,String source,Set<String> names)throws IOException {
        // XML from Windows editors can use backslashes. TAR names remain POSIX paths.
        String relative=path(source.replace('\\','/'),true,false);
        String target=base+relative;
        if(names.contains(target))return target;
        String match=null;
        for(String name:names){
            if(!name.equalsIgnoreCase(target))continue;
            if(match!=null)throw new IOException("Ambiguous theme image: "+target);
            match=name;
        }
        // Missing files remain missing, even if a different directory contains a namesake.
        return match==null?target:match;
    }

    // Modern tar writers emit a local PAX header even for a fractional mtime.
    // Accept only timestamps and a short UTF-8 path. Never ignore size/link overrides.
    private static String paxPath(byte[] data)throws IOException {
        for(byte b:data)if(b==0)throw new IOException("NUL in PAX metadata");
        String path="";
        for(int start=0;start<data.length;){
            int i=start,length=0;
            while(i<data.length&&data[i]>='0'&&data[i]<='9'){
                length=length*10+data[i++]-'0';
                if(length>data.length-start)throw new IOException("Oversized PAX record");
            }
            int end=start+length;
            if(i+2>=end||data[i++]!=' '||data[end-1]!='\n')throw new IOException("Invalid PAX record");
            int size=end-1-i;
            String field=text(data,i,size);
            if(field.startsWith("path=")&&path.isEmpty()&&size>5&&size-5<=256){
                path=field.substring(5);
            }else if(!field.matches("[mac]time=-?[0-9]+(\\.[0-9]+)?")){
                throw new IOException("Unsupported theme PAX metadata");
            }
            start=end;
        }
        return path;
    }

    private static String gnuPath(byte[] data)throws IOException {
        int length=data.length-1;
        if(length<1||data[length]!=0)throw new IOException("Missing GNU long name or terminator");
        for(int i=0;i<length;i++)if(data[i]==0)throw new IOException("Embedded NUL in GNU long name");
        return text(data,0,length);
    }

    private static String headerName(byte[] header,boolean display,boolean directory,String pendingPath)throws IOException {
        // Old GNU headers store timestamps at the USTAR prefix offset.
        boolean gnu=display&&"ustar  \0".equals(new String(header,257,8,StandardCharsets.US_ASCII));
        String prefix=gnu?"":text(header,345,155);
        String effective=null;
        if(pendingPath!=null&&!pendingPath.isEmpty()){
            effective=path(pendingPath,true,directory);
            // A 100-byte placeholder may end inside a UTF-8 character or at a slash.
            // Accept that only when it is the literal prefix of the validated path.
            byte[] encoded=pendingPath.getBytes(StandardCharsets.UTF_8);
            if(prefix.isEmpty()&&encoded.length>100&&Arrays.equals(Arrays.copyOf(encoded,100),Arrays.copyOf(header,100)))
                return effective;
        }
        String name=text(header,0,100);
        String literal=path(prefix.isEmpty()?name:prefix+"/"+name,display,directory);
        return effective==null?literal:effective;
    }

    private static void normalizeAttribute(Map<String,String> attrs,String canonical)throws IOException {
        String match=null;
        for(String key:attrs.keySet()){
            if(!key.equalsIgnoreCase(canonical))continue;
            if(match!=null)throw new IOException("Ambiguous theme attribute: "+canonical);
            match=key;
        }
        if(match!=null&&!match.equals(canonical))attrs.put(canonical,attrs.remove(match));
    }

    private static Map<String,String> attributes(Element element){
        NamedNodeMap nodes=element.getAttributes();
        Map<String,String> result=new LinkedHashMap<>();
        for(int i=0;i<nodes.getLength();i++)result.put(nodes.item(i).getNodeName(),nodes.item(i).getNodeValue());
        return result;
    }

    private static OriginalTheme parse(InputStream input,boolean display)throws IOException {
        Map<String,byte[]> members=new LinkedHashMap<>();int total=0;
        String pendingPath=null;
        byte[] header=new byte[512];
        while(true){
            fully(input,header);total+=512;if(total>LIMIT)throw new IOException("Original THM exceeds bounded archive size");
            if(zero(header))break;
            long expected=octal(header,148,8),actual=0;
            for(int i=0;i<512;i++)actual+=(i>=148&&i<156)?32:(header[i]&255);
            if(expected!=actual)throw new IOException("Original THM TAR checksum mismatch");
            int type=header[156]&255;int size=(int)octal(header,124,12);
            boolean directory=display&&type=='5'&&size==0;
            boolean pax=display&&type=='x'&&size>0&&size<=4096;
            boolean longName=display&&type=='L'&&size>0&&size<=257;
            boolean metadata=pax||longName;
            if(metadata&&pendingPath!=null)throw new IOException("Chained TAR metadata");
            String name=headerName(header,display,directory,pendingPath);
            pendingPath=null;
            if(directory)continue;
            if(!metadata&&members.size()>=512)throw new IOException("Too many theme members");
            if(!metadata&&type!=0&&type!='0')throw new IOException("Unsupported nonregular original THM member");
            if(size>LIMIT-total)throw new IOException("Original THM member exceeds bounded archive");
            byte[] data=new byte[size];fully(input,data);total+=size;
            int padding=(512-size%512)%512;byte[] pad=new byte[padding];fully(input,pad);total+=padding;
            if(metadata){
                pendingPath=pax?paxPath(data):gnuPath(data);
                continue;
            }
            if(members.put(name,data)!=null)throw new IOException("Duplicate original THM member: "+name);
        }
        if(pendingPath!=null)throw new IOException("Orphan TAR metadata");
        byte[] tail=new byte[512];int count;
        while((count=input.read(tail))!=-1){total+=count;if(total>LIMIT)throw new IOException("Original THM trailer exceeds bounds");for(int i=0;i<count;i++)if(tail[i]!=0)throw new IOException("Nonzero original THM trailer");}
        String descriptor=display?displayDescriptor(members.keySet()):"Theme.xml";
        String base=descriptor.substring(0,descriptor.lastIndexOf('/')+1);
        byte[] xml=members.get(descriptor);
        if(xml==null)throw new IOException("Original Theme.xml unavailable");
        try {
            if(xml.length>256*1024)throw new IOException("Theme descriptor too large");
            if(display && xml.length==3960 && xml[160]==(byte)0xca){
                byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(xml);
                if(new java.math.BigInteger(1,digest).toString(16).equals("61819be9ff45a58718986eae4222d0518918a7c3a9bbc3e3ef67dec877eac3fb")){
                    xml=xml.clone();xml[160]=32;
                }
            }
            int bom=xml.length<2?0:((xml[0]&255)<<8)|(xml[1]&255);
            boolean utf16=display&&(bom==0xfffe||bom==0xfeff);
            String xmlText=(utf16?StandardCharsets.UTF_16:StandardCharsets.UTF_8).newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(xml)).toString();
            if(xmlText.contains("<!DOCTYPE"))throw new IOException("DTD is not an original supported theme feature");
            DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
            // Harmony on older Android does not expose every Xerces feature. The
            // decoded-text DOCTYPE gate above and throwing resolver remain mandatory.
            feature(factory,"http://apache.org/xml/features/disallow-doctype-decl",true);
            feature(factory,"http://xml.org/sax/features/external-general-entities",false);
            feature(factory,"http://xml.org/sax/features/external-parameter-entities",false);
            factory.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder builder=factory.newDocumentBuilder();
            builder.setEntityResolver((publicId,systemId)->{throw new SAXException("External theme entity refused");});
            Document document=builder.parse(new InputSource(new StringReader(xmlText.startsWith("\ufeff")?xmlText.substring(1):xmlText)));Element root=document.getDocumentElement();
            String tag=root.getTagName();
            if(!(display?tag.equalsIgnoreCase("Sony_Ericsson_theme"):tag.equals("Sony_Ericsson_theme")))
                throw new IOException("Unknown original theme root");
            Map<String,List<Map<String,String>>> properties=new LinkedHashMap<>();
            NodeList children=root.getChildNodes();
            for(int i=0;i<children.getLength();i++)if(children.item(i) instanceof Element){
                Element e=(Element)children.item(i);
                Map<String,String> attributes=attributes(e);
                if(display){
                    normalizeAttribute(attributes,"Source");
                    normalizeAttribute(attributes,"Color");
                    String color=attributes.get("Color");
                    if(color!=null){
                        color=color.trim();
                        attributes.put("Color",color.matches("[0-9a-fA-F]{6}")?"#"+color:color);
                    }
                }
                // Desktop_style names are external firmware bindings, never image aliases.
                String source=attributes.get("Source");
                if(display&&e.getTagName().endsWith("_image")&&source!=null&&!source.isEmpty())
                    attributes.put("Source",displayImage(base,source,members.keySet()));
                properties.computeIfAbsent(e.getTagName(),key->new ArrayList<>()).add(Collections.unmodifiableMap(attributes));
            }
            for(Map.Entry<String,List<Map<String,String>>> entry:properties.entrySet())entry.setValue(Collections.unmodifiableList(entry.getValue()));
            String version=root.getAttribute("version");
            if(display){
                Map<String,String> attrs=attributes(root);
                normalizeAttribute(attrs,"version");
                if(attrs.containsKey("version"))version=attrs.get("version");
            }
            return new OriginalTheme(members,version,properties);
        } catch(IOException ex){throw ex;}catch(Exception ex){throw new IOException("Original theme XML requires format recovery; no silent repair applied",ex);}
    }
    private static void feature(DocumentBuilderFactory factory,String name,boolean value){
        try{factory.setFeature(name,value);}catch(javax.xml.parsers.ParserConfigurationException unavailable){/* portable DTD gate/resolver above */}
    }
}
