package dev.k770.nativeui.codememo;

import java.io.*;
import java.util.*;

/** Bounded, explicitly erasable plaintext. Never persist this encoding by itself. */
public final class CodeMemoData implements AutoCloseable {
    public static final int MAX_RECORDS=100, MAX_NAME=100, MAX_CODE=512, MAX_CHECKWORD=100;
    public char[] checkword=new char[0];
    public final List<Record> records=new ArrayList<>();
    public static final class Record implements AutoCloseable {
        public char[] name,code;
        public Record(char[] name,char[] code){this.name=name.clone();this.code=code.clone();}
        Record copy(){return new Record(name,code);}
        @Override public void close(){Arrays.fill(name,'\0');Arrays.fill(code,'\0');}
    }
    public CodeMemoData copy(){CodeMemoData data=new CodeMemoData();data.checkword=checkword.clone();for(Record r:records)data.records.add(r.copy());return data;}
    public void validate()throws IOException {
        if(checkword.length<1||checkword.length>MAX_CHECKWORD||records.size()>MAX_RECORDS)throw new IOException("Invalid vault content");
        for(Record record:records)if(record.name.length<1||record.name.length>MAX_NAME||record.code.length<1||record.code.length>MAX_CODE)throw new IOException("Invalid vault record");
    }
    byte[] encode()throws IOException {
        validate();WipingBuffer buffer=new WipingBuffer();
        try{DataOutputStream out=new DataOutputStream(buffer);out.writeInt(1);write(out,checkword);out.writeInt(records.size());
            for(Record record:records){write(out,record.name);write(out,record.code);}out.flush();return buffer.toByteArray();
        }finally{buffer.wipe();}
    }
    static CodeMemoData decode(byte[] bytes)throws IOException {
        CodeMemoData data=new CodeMemoData();
        try{DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes));if(in.readInt()!=1)throw new IOException("Unsupported vault content");
            data.checkword=read(in,MAX_CHECKWORD);int count=in.readInt();if(count<0||count>MAX_RECORDS)throw new IOException("Invalid vault count");
            for(int i=0;i<count;i++){char[] name=null,code=null;try{name=read(in,MAX_NAME);code=read(in,MAX_CODE);data.records.add(new Record(name,code));}finally{wipe(name);wipe(code);}}
            if(in.available()!=0)throw new IOException("Trailing vault content");data.validate();return data;
        }catch(IOException|RuntimeException ex){data.close();throw ex;}
    }
    private static void write(DataOutputStream out,char[] value)throws IOException {out.writeInt(value.length);for(char c:value)out.writeChar(c);}
    private static char[] read(DataInputStream in,int max)throws IOException {
        int size=in.readInt();if(size<1||size>max||size>in.available()/2)throw new IOException("Invalid vault text length");
        char[] result=new char[size];try{for(int i=0;i<size;i++)result[i]=in.readChar();return result;}catch(IOException ex){wipe(result);throw ex;}
    }
    static void wipe(char[] value){if(value!=null)Arrays.fill(value,'\0');}
    @Override public void close(){wipe(checkword);checkword=new char[0];for(Record record:records)record.close();records.clear();}
    private static final class WipingBuffer extends ByteArrayOutputStream {void wipe(){Arrays.fill(buf,(byte)0);reset();}}
}
