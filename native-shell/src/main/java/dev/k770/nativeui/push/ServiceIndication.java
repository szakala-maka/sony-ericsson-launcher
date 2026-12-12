package dev.k770.nativeui.push;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** Restricted WAP SI 1.0 WBXML reader. Returns inert text only. */
final class ServiceIndication {
    private final byte[] bytes;
    private int pos;
    private ServiceIndication(byte[] bytes){this.bytes=bytes;}
    private int take()throws IOException{
        if(pos>=bytes.length)throw new IOException("Incomplete SI");
        return bytes[pos++]&255;
    }
    private void expect(int token)throws IOException{
        if(take()!=token)throw new IOException("Unsupported SI");
    }
    private String inline()throws IOException{
        int start=pos;
        while(take()!=0)if(pos-start>1024)throw new IOException("Long string");
        String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes,start,pos-start-1)).toString();
        return text.replaceAll("[\\p{Cc}\\p{Cf}]"," ");
    }
    static String read(byte[] raw)throws IOException{
        if(raw==null||raw.length<8||raw.length>4096)throw new IOException("Invalid size");
        return new ServiceIndication(raw).parse();
    }
    private String parse()throws IOException{
        int version=take();
        if(version<1||version>3)throw new IOException("Unsupported WBXML version");
        expect(5);expect(106);expect(0); // SI, UTF-8, no string table
        expect(0x45);
        int indication=take();
        if((indication&63)!=6)throw new IOException("Expected indication");
        StringBuilder href=new StringBuilder(),label=new StringBuilder();
        if((indication&128)!=0){
            String[] prefixes={"","http://","http://www.","https://","https://www."};
            String[] suffixes={".com/",".edu/",".net/",".org/"};
            boolean url=false,seen=false;
            for(int t=take();t!=1;t=take()){
                if(t>=5&&t<=8)url=false;
                else if(t>=11&&t<=15&&!seen){seen=url=true;href.append(prefixes[t-11]);}
                else if(t==3&&url)href.append(inline());
                else if(t>=0x85&&t<=0x88&&url)href.append(suffixes[t-0x85]);
                else if(t==10||t==16){
                    url=false;expect(0xc3);int n=take();
                    if(n<4||n>7)throw new IOException("Invalid date");
                    for(int i=0;i<n;i++)take();
                }else if(t==17||t==18){url=false;expect(3);inline();}
                else throw new IOException("Unsupported attribute");
                if(href.length()>1024)throw new IOException("Long address");
            }
        }
        if((indication&64)!=0){
            for(int t=take();t!=1;t=take()){
                if(t!=3)throw new IOException("Unsupported SI content");
                label.append(inline());
                if(label.length()>1024)throw new IOException("Long text");
            }
        }
        expect(1);
        if(pos!=bytes.length)throw new IOException("Extra content");
        String text=(label.toString().trim()+"\n"+href.toString().trim()).trim();
        if(text.isEmpty())throw new IOException("Empty indication");
        return text;
    }
}
