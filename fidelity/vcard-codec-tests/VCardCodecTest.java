package dev.k770.nativeui.phone;

import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

public final class VCardCodecTest {
    private static void equal(Object expected,Object actual){
        if(!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);
    }

    interface Action { void run() throws IOException; }
    private static void reject(Action action){
        try{action.run();}
        catch(IOException e){equal(IOException.class,e.getClass());return;}
        throw new AssertionError("Expected IOException");
    }

    private static String repeat(String value,int count){
        StringBuilder text=new StringBuilder();
        for(int i=0;i<count;i++)text.append(value);
        return text.toString();
    }

    private static byte[] bytes(String value){return value.getBytes(StandardCharsets.UTF_8);}
    private static List<ContactCard> read(byte[] bytes)throws IOException{
        return VCardCodec.read(new ByteArrayInputStream(bytes));
    }
    private static String wrap(String body){
        return "BEGIN:VCARD\nVERSION:3.0\n"+body+"\nEND:VCARD\n";
    }
    private static ContactCard one(String body)throws IOException{
        return read(bytes(wrap(body))).get(0);
    }

    private static void roundTrip()throws IOException{
        ContactCard c=new ContactCard();
        c.name="Zoë, Şerban; \\N 😀";
        c.email="zoe+test@example.org";
        c.web="https://example.org/a;b,c?x=1";
        c.company="A;B, C\\";
        c.title="Design: Art";
        c.home=new String[]{"A\\;B","Iași","","123","RO"};
        c.work=new String[]{"Street, 7","","State","","FR"};
        c.note=repeat("a",69)+"😀"+repeat("ă中😀",45)+"\nEND:VCARD\nBEGIN:VCARD\nTEL:100\n\\n";
        c.birthday="--02-29";
        int[] types={Phone.TYPE_MOBILE,Phone.TYPE_HOME,Phone.TYPE_WORK,Phone.TYPE_FAX_WORK,
                Phone.TYPE_OTHER,Phone.TYPE_WORK_MOBILE,Phone.TYPE_OTHER_FAX,Phone.TYPE_FAX_HOME};
        for(int type:types)c.numbers.add(new ContactCard.Tel("+40 (123) 4-5."+type,type));
        byte[] encoded=VCardCodec.encode(c);
        String wire=new String(encoded,StandardCharsets.UTF_8);
        assert wire.startsWith("BEGIN:VCARD\r\nVERSION:3.0\r\nN:;");
        assert wire.endsWith("END:VCARD\r\n");
        assert wire.contains("ORG:A\\;B\\, C\\\\\r\n");
        assert wire.contains("ADR;TYPE=HOME:;;A\\\\\\;B;Iași;;123;RO\r\n");
        assert wire.contains("\r\n 😀");
        assert !wire.contains("\uFFFD");
        for(String line:wire.split("\r\n")){
            assert bytes(line).length<=75;
            assert !line.contains("\r")&&!line.contains("\n");
        }
        List<ContactCard> result=read(encoded);
        equal(1,result.size());
        assert c.sameFields(result.get(0));
        assert result.get(0).source()==null;

        ContactCard filtered=new ContactCard();
        filtered.numbers.add(new ContactCard.Tel("123",Phone.TYPE_MOBILE,456));
        byte[] numberOnly=VCardCodec.encode(filtered);
        equal("BEGIN:VCARD\r\nVERSION:3.0\r\nN:;;;;\r\nFN:\r\nTEL;TYPE=CELL:123\r\nEND:VCARD\r\n",
                new String(numberOnly,StandardCharsets.UTF_8));
        equal(0L,read(numberOnly).get(0).numbers.get(0).rowId());
        equal(456L,filtered.numbers.get(0).rowId());
        ContactCard note=new ContactCard();
        note.note="a\r\nTEL:001\rEND:VCARD";
        ContactCard decoded=read(VCardCodec.encode(note)).get(0);
        equal("a\nTEL:001\nEND:VCARD",decoded.note);
        equal(0,decoded.numbers.size());
    }

    private static void imports()throws IOException{
        String legacy="\ufeffBEGIN:VCARD\r\nVERSION:2.1\r\n"
                +"N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:Doe;Jos=C3=A9;M;Dr;Jr\r\n"
                +"TEL;CELL;PREF:123\r\nTEL;HOME;FAX:456\r\nEMAIL;INTERNET:a@example.org\r\n"
                +"ADR;WORK;ENCODING=QUOTED-PRINTABLE:;;A=3BB;Ia=C8=99i;;12;RO\r\n"
                +"NOTE;ENCODING=QUOTED-PRINTABLE;CHARSET=UTF-8:=C3=\r\n=A9=0D=0A=\r\n =E2=82=AC\r\n"
                +"PHOTO;ENCODING=BASE64;JPEG:\r\nAAAA\r\nAAAA\r\n\r\n"
                +"BDAY:20000229\r\nEND:VCARD\r\n";
        String modern="begin:vcard\nversion:4.0\nitem1.fn:First \n Last\nN:Other;Name;;;\n"
                +"item1.TEL;VALUE=uri;TYPE=\"work,voice\":tel:+1-202-555-0101\n"
                +"tel;type=work;type=cell:TEL:4567\n"
                +"ADR;LABEL=\"A:B; home\";TYPE=home:;Apt 5;Pine\\; Ave;A\\, B;NY;1;US\n"
                +"ORG:Company\\; Inc;Department\nTITLE:Pro\n\tfessor\nBDAY:--0229\n"
                +"EMAIL:a@example.org\nEMAIL:b@example.org\nPHOTO;VALUE=uri:content://private/pic\n"
                +"X-UNUSED;ENCODING=X:garbage\nKEY:https://invalid.invalid/\nend:vcard";
        List<ContactCard> cards=read(bytes(legacy+modern));
        equal(2,cards.size());
        ContactCard a=cards.get(0),b=cards.get(1);
        equal("Dr José M Doe Jr",a.name);
        equal("é\n€",a.note);
        equal("2000-02-29",a.birthday);
        equal("a@example.org",a.email);
        equal(Phone.TYPE_MOBILE,a.numbers.get(0).type);
        equal(Phone.TYPE_FAX_HOME,a.numbers.get(1).type);
        assert Arrays.equals(new String[]{"A;B","Iași","","12","RO"},a.work);
        equal("First Last",b.name);
        equal("+1-202-555-0101",b.numbers.get(0).value);
        equal(Phone.TYPE_WORK,b.numbers.get(0).type);
        equal(Phone.TYPE_WORK_MOBILE,b.numbers.get(1).type);
        assert Arrays.equals(new String[]{"Apt 5 Pine; Ave","A, B","NY","1","US"},b.home);
        equal("--02-29",b.birthday);
        equal("Professor",b.title);
        equal("Company; Inc",b.company);
        equal("a@example.org",b.email);
        equal("",b.web);
        equal("é",read(wrap("FN:\u00c3\r\n \u00a9").getBytes(StandardCharsets.ISO_8859_1)).get(0).name);
        equal("A\nTEL:112",one("NOTE:A\\nTEL:112").note);
        equal("C:\\new\\",one("NOTE;ENCODING=QUOTED-PRINTABLE:=43=3A=5C=6E=65=77=5C").note);
        equal("Café",one("FN;ENCODING=\n QUOTED-PRINTABLE:Caf=C3=A9").name);
    }

    private static void limits()throws IOException{
        equal(1048576,VCardCodec.MAX_BYTES);
        String hundred=repeat(wrap("FN:N"),100);
        equal(100,read(bytes(hundred)).size());
        reject(()->read(bytes(hundred+wrap("FN:N"))));
        String withMedia=wrap("FN:A\nPHOTO;ENCODING=b:");
        byte[] full=bytes(wrap("FN:A\nPHOTO;ENCODING=b:"+repeat("A",VCardCodec.MAX_BYTES-withMedia.length())));
        equal(VCardCodec.MAX_BYTES,full.length);
        equal("A",read(full).get(0).name);
        byte[] oversized=Arrays.copyOf(full,full.length+1);
        oversized[full.length]='\n';
        reject(()->read(oversized));
        ByteArrayInputStream stream=new ByteArrayInputStream(bytes(wrap("FN:Test"))){
            @Override public int available(){return 0;}
            @Override public int read(byte[] b,int off,int len){return super.read(b,off,Math.min(3,len));}
            @Override public void close(){throw new AssertionError("Closed caller's stream");}
        };
        equal("Test",VCardCodec.read(stream).get(0).name);
        reject(()->VCardCodec.read(new InputStream(){
            @Override public int read(){throw new AssertionError();}
            @Override public int read(byte[] b,int off,int len){return 0;}
        }));

        ContactCard c=one("FN:"+repeat("😀",127)+"\nNOTE:"+repeat("a",4000)+"\nTEL:"+repeat("9",128));
        assert c.sameFields(read(VCardCodec.encode(c)).get(0));
        c.name+="!";
        reject(()->VCardCodec.encode(c));
        c.name="ok";
        c.note+="!";
        reject(()->VCardCodec.encode(c));
        c.note="";
        c.numbers.get(0).value+="0";
        reject(()->VCardCodec.encode(c));
        for(String key:new String[]{"FN","TITLE","ORG","EMAIL","URL","N"})
            reject(()->one(key+":"+repeat("a",255)));
        reject(()->one("ADR:;;"+repeat("x",255)+";;;;"));
        reject(()->one("NOTE:"+repeat("x",4001)));
        reject(()->one("TEL:"+repeat("1",129)));
        reject(()->one("N:"+repeat("x",128)+";"+repeat("y",128)));
        reject(()->one(repeat("TEL:1\n",101)));
    }

    private static void malformed(){
        for(String input:new String[]{"","not a card","BEGIN:VCARD\nFN:No version\nEND:VCARD",
                "BEGIN:VCARD\nVERSION:3.0\nFN:No end",wrap("FN:A")+"junk",
                wrap("FN:A")+wrap("FN:B\nBDAY:2023-02-29"),"END:VCARD\n",
                "BEGIN:VCARD\nVERSION:1.0\nFN:A\nEND:VCARD",wrap(""),wrap("PHOTO:https://example.org")})
            reject(()->read(bytes(input)));
        for(String body:new String[]{"VERSION:4.0","BEGIN:VCARD","END:VCARD\nEND:VCARD","broken",
                "FN;TYPE=\"unclosed:a","FN;ENCODING=QUOTED-PRINTABLE:=ZZ","FN;ENCODING=QUOTED-PRINTABLE:=C0",
                "FN;ENCODING=QUOTED-PRINTABLE:=0D=0ATEL:123","FN:Name\\nTEL:123","ADR:;;a\\nTEL:3;;;;",
                "TITLE:X\u2028TEL:0","FN:Name\0","FN:A\rTEL:0","EMAIL:bad@@mail","NOTE:abc\\",
                "BDAY:20210229","BDAY:--0132","BDAY:0000-01-01","BDAY:--02-30","BDAY:2022-1-2"})
            reject(()->one("FN:A\n"+body));
        reject(()->read(wrap("FN:\u00ff").getBytes(StandardCharsets.ISO_8859_1)));
        for(String number:new String[]{"*123#","#21#","123;4","123,4","123p4","123W4","+","-1",
                "123@domain","123/4","tel:","tel:+1;ext=2","tel:%2A123%23","12+34","123\\nFN:X","12\t34"}){
            reject(()->one("FN:A\nTEL:"+number));
            ContactCard c=new ContactCard();
            c.numbers.add(new ContactCard.Tel(number,Phone.TYPE_HOME));
            reject(()->VCardCodec.encode(c));
        }
        reject(()->VCardCodec.encode(null));
        reject(()->VCardCodec.read(null));
        ContactCard c=new ContactCard();
        reject(()->VCardCodec.encode(c));
        c.name="Name\r\nTEL:123";
        reject(()->VCardCodec.encode(c));
        c.name="\ud800";
        reject(()->VCardCodec.encode(c));
        c.name="ok";
        c.home[0]="A\nEND:VCARD";
        reject(()->VCardCodec.encode(c));
        c.home[0]="";
        c.email="bad";
        reject(()->VCardCodec.encode(c));
        c.email="";
        c.birthday="2023-02-29";
        reject(()->VCardCodec.encode(c));
    }

    public static void main(String[] args)throws IOException{
        roundTrip();
        imports();
        limits();
        malformed();
        System.out.println("PASS VCardCodec Java 8 / API 35 round trips, imports, bounds, unsafe and malformed data");
    }
}
