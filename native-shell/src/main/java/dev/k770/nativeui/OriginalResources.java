package dev.k770.nativeui;

import android.content.res.AssetManager;
import org.json.*;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;

/** Native resource resolver backed by actual MAIN tables, compressed LNG and icon records. */
public final class OriginalResources implements OriginalMenu.OriginalResources {
    private final AssetManager assets;
    private final OriginalLanguage language;
    private final byte[] languageBytes;
    private final OriginalSymbolTable text,icons;
    private final Map<String,Integer> collisions=new HashMap<>();
    private final Map<String,JSONObject> hashes=new HashMap<>();
    private final Map<Integer,String> iconProvenance=new HashMap<>();
    private static final int BANK_SIZE=1926, RECORD_BYTES=40;
    private final java.nio.ByteBuffer lookup;
    private final byte[] englishIndex;

    public OriginalResources(AssetManager assets)throws IOException {
        this.assets=assets;
        try{
            JSONObject manifest=new JSONObject(new String(read("sony/linked/provenance.json",2*1024*1024),java.nio.charset.StandardCharsets.UTF_8));
            JSONArray files=manifest.getJSONArray("files");
            for(int i=0;i<files.length();i++){
                JSONObject record=files.getJSONObject(i);hashes.put(record.getString("path"),record);
                if(record.has("id"))iconProvenance.put(record.getInt("id"),"MAIN@0x"+Long.toHexString(record.getLong("original_address"))+" SHA256 "+record.getString("sha256"));
            }
            // lookup.bin is the build-time projection of these two exact documents.
            if(!sha(verified("symbol-descriptors.json")).equals("cabdbf5ca891020e101abd6a66385cbad72e33f05f7de3207d1891777b40bedb")
                    ||!sha(read("sony/bank/provenance.json",2*1024*1024)).equals("3e2d346c9b6575e8b2449a03c37c3cc3bc39f6c5cc4528551ee410d9d3cd69fc"))
                throw new IOException("Unexpected Sony lookup sources");
            byte[] index=read("lookup.bin",77384);
            if(!sha(index).equals("8e76501a1f032bab856fcd0eddc3694568dcd010ef6a2659e395b20724d51d9f"))
                throw new IOException("Invalid factory lookup index");
            lookup=java.nio.ByteBuffer.wrap(index).asReadOnlyBuffer();
            int offset=BANK_SIZE*RECORD_BYTES;
            DataInputStream names=new DataInputStream(new ByteArrayInputStream(index,offset,index.length-offset));
            for(int i=0;i<12;i++){
                int hash=names.readInt(),id=names.readInt();
                String symbol=names.readUTF();
                if(OriginalSymbolTable.nameHash(symbol)!=hash||collisions.put(symbol,id)!=null)
                    throw new IOException("Invalid original collision record");
            }
            if(names.read()!=-1)throw new IOException("Trailing lookup data");
            text=new OriginalSymbolTable(verified("text.tbl"),"MAIN original text descriptor0x458f4f94");
            icons=new OriginalSymbolTable(verified("icons.tbl"),"MAIN original icon descriptor0x458bc36c");
            languageBytes=read("sony/fs/tpa/preset/system/language/en.lng",1024*1024);
            if(!sha(languageBytes).equals("f6ad4f76546461c451d80c7e34ed957c8b1328ce2e284ffd29b9e8117056108c"))throw new IOException("Original compressed English bytes changed");
            language=OriginalLanguage.parse(languageBytes);
            englishIndex=read("sony/english/slots.tbl",128*1024);
            if(englishIndex.length!=8898*8||!sha(englishIndex).equals("65fb24c42adc7d6c106d5605115007c3cb1e003c57f6841ce8bcf2dd3429adf9"))throw new IOException("Original English slot index changed");
        }catch(JSONException ex){throw new IOException("Invalid original-resource provenance pack",ex);}
    }
    private byte[] read(String asset,int maximum)throws IOException{
        try(InputStream input=assets.open(asset)){
            ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
            while((n=input.read(buffer))!=-1){if(data.size()+n>maximum)throw new IOException("Original asset exceeds bounds");data.write(buffer,0,n);}return data.toByteArray();
        }
    }
    static String sha(byte[] data)throws IOException{
        char[] result=new char[64];
        String hex="0123456789abcdef";
        int pos=0;
        for(byte b:digest(data)){
            result[pos++]=hex.charAt((b&255)>>>4);
            result[pos++]=hex.charAt(b&15);
        }
        return new String(result);
    }
    static byte[] digest(byte[] data)throws IOException{
        try{return MessageDigest.getInstance("SHA-256").digest(data);}
        catch(java.security.NoSuchAlgorithmException ex){throw new IOException(ex);}
    }
    private byte[] verified(String name)throws IOException{
        JSONObject expected=hashes.get(name);if(expected==null)throw new FileNotFoundException("Original packed resource unavailable: "+name);
        byte[] value=read("sony/linked/"+name,4*1024*1024);
        try{if(value.length!=expected.getInt("bytes")||!sha(value).equals(expected.getString("sha256")))throw new IOException("Original packed bytes changed: "+name);}
        catch(JSONException ex){throw new IOException("Invalid source resource hash record",ex);}return value;
    }
    public int textId(String originalSymbol)throws IOException{
        Integer exact=collisions.get(originalSymbol);
        return exact!=null?exact:(int)text.primaryId(originalSymbol);
    }
    public int iconId(String originalSymbol)throws IOException{return (int)icons.primaryId(originalSymbol);}
    public String text(String originalSymbol)throws IOException{return language.slot(textId(originalSymbol)).text;}
    public OriginalLanguage language(){return language;}
    public String textSlot(int originalId)throws IOException{return language.slot(originalId).text;}
    private static long little32(byte[] b,int at){return (b[at]&255L)|((b[at+1]&255L)<<8)|((b[at+2]&255L)<<16)|((b[at+3]&255L)<<24);}
    /** Derived hash accelerates lookup; actual original compressed text is always rechecked. */
    public int englishSlot(String exactText)throws IOException{
        long hash=exactText.hashCode()&0xffffffffL;int low=0,high=englishIndex.length/8;
        while(low<high){int middle=(low+high)>>>1;if(little32(englishIndex,middle*8)<hash)low=middle+1;else high=middle;}
        for(int at=low*8;at<englishIndex.length&&little32(englishIndex,at)==hash;at+=8){int id=(int)little32(englishIndex,at+4);if(exactText.equals(textSlot(id)))return id;}
        throw new FileNotFoundException("Exact original English resource absent: "+exactText);
    }
    /** Actual original numeric ID; no substitute image if it is absent. */
    public byte[] iconOriginalBytes(int originalId)throws IOException{
        int low=0, high=BANK_SIZE;
        while(low<high){
            int mid=(low+high)>>>1;
            if(lookup.getInt(mid*RECORD_BYTES)<originalId)low=mid+1;else high=mid;
        }
        int at=low*RECORD_BYTES;
        if(low==BANK_SIZE||lookup.getInt(at)!=originalId)
            throw new FileNotFoundException("Original icon ID unavailable: "+originalId);
        byte[] value=read("sony/bank/"+originalId+".icn",4*1024*1024);
        byte[] actual=digest(value);
        boolean valid=value.length==lookup.getInt(at+4);
        for(int i=0;i<actual.length;i++)valid&=actual[i]==lookup.get(at+8+i);
        if(!valid)throw new IOException("Original icon bytes changed: "+originalId);
        return value;
    }
    public OriginalIcon icon(int originalId)throws IOException{return OriginalIcon.decode(iconOriginalBytes(originalId));}
    public OriginalIcon icon(String originalSymbol)throws IOException{return OriginalIcon.decode(verified("icons/"+iconId(originalSymbol)+".icn"));}
    @Override public OriginalMenu.ResourceData findText(String textId)throws IOException{
        int id=textId(textId);OriginalLanguage.Slot slot=language.slot(id);
        return new OriginalMenu.ResourceData(languageBytes,"/tpa/preset/system/language/en.lng resource "+id+" bits "+slot.bitStart+".."+slot.bitEnd,slot.text);
    }
    @Override public OriginalMenu.ResourceData findIcon(String source,String identifier,String position)throws IOException{
        if(!"internal".equals(source))throw new IOException("Original external icon resolution requires its recovered path: "+source);
        int id=iconId(identifier);byte[] record=verified("icons/"+id+".icn");
        return new OriginalMenu.ResourceData(record,iconProvenance.get(id)+" symbol "+identifier+" pos="+position,null);
    }
}
