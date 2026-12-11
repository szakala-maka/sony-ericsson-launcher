package dev.k770.nativeui;

import java.io.*;

/** Original 24-bit name hash and sorted MAIN {LE32 hash, LE32 ID} table. */
public final class OriginalSymbolTable {
    private final byte[] original;
    public final String provenance;
    public OriginalSymbolTable(byte[] originalRecords,String provenance)throws IOException{
        if(originalRecords==null||originalRecords.length==0||originalRecords.length%8!=0||originalRecords.length>1024*1024)
            throw new IOException("Original resource lookup table has invalid bounds");
        if(provenance==null||provenance.isEmpty())throw new IOException("Original table provenance required");
        original=originalRecords.clone();this.provenance=provenance;
        long previous=-1;
        for(int i=0;i<size();i++){
            long value=u32(i*8);if(value>0xffffffL||value<previous)throw new IOException("Original name-hash table is not sorted");previous=value;
        }
    }
    private long u32(int offset){return (original[offset]&255L)|((original[offset+1]&255L)<<8)|((original[offset+2]&255L)<<16)|((original[offset+3]&255L)<<24);}
    public int size(){return original.length/8;}
    public byte[] originalBytes(){return original.clone();}
    public static int nameHash(String originalSymbol){
        if(originalSymbol==null||originalSymbol.isEmpty())throw new IllegalArgumentException("Original symbol required");
        int hash=0;
        for(int i=0;i<originalSymbol.length();i++){
            char c=originalSymbol.charAt(i);
            int n=c=='_'?36:c>='A'&&c<='Z'?c-55:c>='0'&&c<='9'?c-48:c>='a'&&c<='z'?c-60:63;
            hash=(((hash<<6)|n)^((hash>>>18)&63))&0xffffff;
        }
        return hash;
    }
    /** A collision remains unresolved until the original collision table is supplied. */
    public long primaryId(String symbol)throws IOException{
        int wanted=nameHash(symbol),low=0,high=size()-1;
        while(low<=high){
            int middle=(low+high)>>>1;long value=u32(middle*8);
            if(value<wanted)low=middle+1;
            else if(value>wanted)high=middle-1;
            else {
                if((middle>0&&u32((middle-1)*8)==wanted)||(middle+1<size()&&u32((middle+1)*8)==wanted))
                    throw new IOException("Original hash collision requires exact collision-name lookup: "+symbol);
                return u32(middle*8+4);
            }
        }
        throw new FileNotFoundException("Original resource symbol is absent: "+symbol);
    }
}
