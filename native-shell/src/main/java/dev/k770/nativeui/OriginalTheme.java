package dev.k770.nativeui;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/** Reads the actual Sony THM TAR and Theme.xml, without replacement art or renamed bindings. */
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
        return new String(bytes,offset,end-offset,StandardCharsets.UTF_8);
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
    /** The factory Aperture file contains one stray CA byte before Desktop_style.
     * Permit the correction only for that exact XML. Keep archived bytes intact. */
    public static OriginalTheme forDisplay(InputStream input)throws IOException {
        return parse(input,true);
    }
    private static OriginalTheme parse(InputStream input,boolean display)throws IOException {
        Map<String,byte[]> members=new LinkedHashMap<>();int total=0;boolean ended=false;
        byte[] header=new byte[512];
        while(true){
            fully(input,header);total+=512;if(total>LIMIT)throw new IOException("Original THM exceeds bounded archive size");
            if(zero(header)){ended=true;break;}
            long expected=octal(header,148,8),actual=0;
            for(int i=0;i<512;i++)actual+=(i>=148&&i<156)?32:(header[i]&255);
            if(expected!=actual)throw new IOException("Original THM TAR checksum mismatch");
            String name=text(header,0,100),prefix=text(header,345,155);
            if(!prefix.isEmpty())name=prefix+"/"+name;
            if(display&&name.startsWith("./"))name=name.substring(2);
            if(display&&header[156]=='5'&&octal(header,124,12)==0){
                if(name.isEmpty()||(!name.startsWith("/")&&!name.contains("..")&&name.indexOf(':')<0&&name.indexOf('\\')<0))continue;
                throw new IOException("Invalid theme directory");
            }
            if(name.isEmpty()||name.startsWith("/")||name.indexOf('\\')>=0||name.indexOf(':')>=0)
                throw new IOException("Unsupported original THM member name");
            for(String part:name.split("/",-1))if(part.equals("..")||part.isEmpty()||(display&&part.equals(".")))throw new IOException("Unsafe original THM member name");
            int type=header[156]&255;int size=(int)octal(header,124,12);
            if(members.size()>=512)throw new IOException("Too many theme members");
            if(type!=0&&type!='0')throw new IOException("Unsupported nonregular original THM member");
            if(size>LIMIT-total)throw new IOException("Original THM member exceeds bounded archive");
            byte[] data=new byte[size];fully(input,data);total+=size;
            int padding=(512-size%512)%512;byte[] pad=new byte[padding];fully(input,pad);total+=padding;
            if(members.put(name,data)!=null)throw new IOException("Duplicate original THM member: "+name);
        }
        if(!ended)throw new IOException("Missing original THM terminator");
        byte[] tail=new byte[512];int count;
        while((count=input.read(tail))!=-1){total+=count;if(total>LIMIT)throw new IOException("Original THM trailer exceeds bounds");for(int i=0;i<count;i++)if(tail[i]!=0)throw new IOException("Nonzero original THM trailer");}
        byte[] xml=members.get("Theme.xml");
        if(display && xml==null) for(String k:members.keySet()){
            if(k.equalsIgnoreCase("theme.xml") || k.equalsIgnoreCase("./theme.xml")){
                xml=members.get(k);break;
            }
        }
        if(xml==null)throw new IOException("Original Theme.xml unavailable");
        try {
            if(xml.length>256*1024)throw new IOException("Theme descriptor too large");
            if(display && xml.length==3960 && xml[160]==(byte)0xca){
                byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest(xml);
                if(new java.math.BigInteger(1,digest).toString(16).equals("61819be9ff45a58718986eae4222d0518918a7c3a9bbc3e3ef67dec877eac3fb")){
                    xml=xml.clone();xml[160]=32;
                }
            }
            String xmlText=StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(xml)).toString();
            if(xmlText.contains("<!DOCTYPE"))throw new IOException("DTD is not an original supported theme feature");
            DocumentBuilderFactory factory=DocumentBuilderFactory.newInstance();
            // Harmony on older Android does not expose every Xerces feature. The
            // UTF-8/DOCTYPE gate above and throwing resolver remain mandatory.
            feature(factory,"http://apache.org/xml/features/disallow-doctype-decl",true);
            feature(factory,"http://xml.org/sax/features/external-general-entities",false);
            feature(factory,"http://xml.org/sax/features/external-parameter-entities",false);
            factory.setExpandEntityReferences(false);
            javax.xml.parsers.DocumentBuilder builder=factory.newDocumentBuilder();
            builder.setEntityResolver((publicId,systemId)->{throw new SAXException("External theme entity refused");});
            Document document=builder.parse(new InputSource(new StringReader(xmlText.startsWith("\ufeff")?xmlText.substring(1):xmlText)));Element root=document.getDocumentElement();
            if(!root.getTagName().equals("Sony_Ericsson_theme"))throw new IOException("Unknown original theme root");
            Map<String,List<Map<String,String>>> properties=new LinkedHashMap<>();
            NodeList children=root.getChildNodes();
            for(int i=0;i<children.getLength();i++)if(children.item(i) instanceof Element){
                Element e=(Element)children.item(i);Map<String,String> attributes=new LinkedHashMap<>();
                NamedNodeMap attrs=e.getAttributes();for(int j=0;j<attrs.getLength();j++)attributes.put(attrs.item(j).getNodeName(),attrs.item(j).getNodeValue());
                properties.computeIfAbsent(e.getTagName(),key->new ArrayList<>()).add(Collections.unmodifiableMap(attributes));
            }
            for(Map.Entry<String,List<Map<String,String>>> entry:properties.entrySet())entry.setValue(Collections.unmodifiableList(entry.getValue()));
            return new OriginalTheme(members,root.getAttribute("version"),properties);
        } catch(IOException ex){throw ex;}catch(Exception ex){throw new IOException("Original theme XML requires format recovery; no silent repair applied",ex);}
    }
    private static void feature(DocumentBuilderFactory factory,String name,boolean value){
        try{factory.setFeature(name,value);}catch(javax.xml.parsers.ParserConfigurationException unavailable){/* portable DTD gate/resolver above */}
    }
}
