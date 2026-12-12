"""Run platform-free phone input/history domain regressions with the installed JDK.

No device, SDK, contact provider or telephone network is touched.
"""
from pathlib import Path
import subprocess
import tempfile


HARNESS = r'''
package dev.k770.nativeui.phone;
public final class PhoneDomainTest {
    static int checks;
    static void eq(Object expected,Object actual){
        checks++;if(!expected.equals(actual))throw new AssertionError("Expected "+expected+", got "+actual);
    }
    public static void main(String[] args){
        String[] groups={"ABC","DEF","GHI","JKL","MNO","PQRS","TUV","WXYZ"};
        for(int digit:new int[]{-1,0,1,10,'2','9'})eq(0,PhoneLogic.standbyKey(digit));
        for(int digit=2;digit<=9;digit++){
            int key=PhoneLogic.standbyKey(digit);
            String group=groups[digit-2];
            eq((int)('0'+digit),key);
            for(char letter:group.toCharArray()){
                String match=PhoneLogic.initial(String.valueOf(letter),key);
                eq(String.valueOf(letter),match);
                eq(group.substring(0,1),PhoneLogic.searchTitle(key,match));
            }
        }
        eq("",PhoneLogic.searchTitle('9',""));
        eq("E",PhoneLogic.searchTitle('e',"E"));
        eq("3",PhoneLogic.searchTitle('3',"3"));
        PhoneLogic.ContactSearch pending=new PhoneLogic.ContactSearch();
        pending.defer(PhoneLogic.standbyKey(3));
        PhoneLogic.ContactSearch restored=new PhoneLogic.ContactSearch();
        restored.defer(pending.pending());
        eq((int)'3',restored.take());
        eq(0,restored.take());
        pending.defer('2');
        eq((int)'2',pending.take());
        pending.defer('9');pending.cancel();eq(0,pending.take());
        pending.defer(-1);eq(0,pending.take());
        long[] rows={71,83,91};
        eq(3,PhoneLogic.contactRow(91,3,i->rows[i]));
        eq(1,PhoneLogic.contactRow(91,3,i->rows[2-i]));
        eq(0,PhoneLogic.contactRow(91,2,i->rows[i]));
        eq(0,PhoneLogic.contactRow(-1,3,i->rows[i]));
        eq(0,PhoneLogic.contactRow(91,0,i->rows[i]));
        String[] names={"A","E"};
        pending.defer(PhoneLogic.standbyKey(3));
        int key=pending.take(),row=PhoneLogic.jump(0,2,key,i->names[i]);
        eq(2,row);
        eq("D",PhoneLogic.searchTitle(key,PhoneLogic.initial(names[row-1],key)));
        eq(2,PhoneLogic.jump(1,2,'3',i->names[i]));
        eq(1,PhoneLogic.jump(2,2,'2',i->names[i]));
        eq(1,PhoneLogic.jump(0,2,'2',i->names[i]));
        eq(2,PhoneLogic.jump(2,2,'9',i->names[i]));
        eq(0,PhoneLogic.jump(0,0,'2',i->names[i]));
        String[] more={"","Amy","bob","Sam","Zoe","1st"};
        eq(3,PhoneLogic.jump(2,6,'2',i->more[i]));
        eq(2,PhoneLogic.jump(3,6,'2',i->more[i]));
        eq(4,PhoneLogic.jump(0,6,'7',i->more[i]));
        eq(5,PhoneLogic.jump(0,6,'9',i->more[i]));
        eq(6,PhoneLogic.jump(0,6,'1',i->more[i]));
        eq(3,PhoneLogic.jump(0,6,'B',i->more[i]));
        eq(2,PhoneLogic.jump(3,6,'a',i->more[i]));
        eq("A",PhoneLogic.initial("A",'2'));
        eq("E",PhoneLogic.initial("eva",'3'));
        eq("B",PhoneLogic.initial("bob",'B'));
        eq("7",PhoneLogic.initial("7th",'7'));
        eq("",PhoneLogic.initial("Eva",'2'));
        eq("",PhoneLogic.initial("",'3'));
        eq("",PhoneLogic.initial(null,'3'));
        eq(1,PhoneLogic.jump(1,1,'2',i->names[i]));
        eq(64,PhoneLogic.contactTop(0,1));
        eq(96,PhoneLogic.contactTop(1,1));
        eq(154,PhoneLogic.contactTop(2,1));
        eq(224,PhoneLogic.contactTop(10,10));
        eq(64,PhoneLogic.contactTop(5,10));
        eq(126,122+PhoneLogic.dividerOffset(47));
        eq(128,122+PhoneLogic.dividerOffset(63));
        eq(139,122+PhoneLogic.dividerOffset(172));
        eq(139,122+PhoneLogic.dividerOffset(5000));
        eq(false,PhoneLogic.speedDigit(0));
        eq(false,PhoneLogic.speedDigit(10));
        for(int slot=1;slot<=9;slot++){
            eq(true,PhoneLogic.speedDigit(slot));
            eq(slot,PhoneLogic.speedMove(PhoneLogic.speedMove(slot,1,0),-1,0));
            eq(slot,PhoneLogic.speedMove(PhoneLogic.speedMove(slot,0,-1),0,1));
        }
        eq(7,PhoneLogic.speedMove(1,0,-1));
        eq(1,PhoneLogic.speedMove(3,1,0));
        eq(9,PhoneLogic.speedMove(7,-1,0));
        eq(3,PhoneLogic.speedMove(9,0,1));
        eq("0",PhoneLogic.speedValue("0"));
        eq("+4001,23",PhoneLogic.speedValue("+40 (01)p23"));
        eq("",PhoneLogic.speedValue(null));
        eq("",PhoneLogic.speedValue("+"));
        eq("",PhoneLogic.speedValue("*123#"));
        eq("",PhoneLogic.speedValue("tel:123"));
        eq("A\n001",PhoneLogic.contactText("A","001"));
        eq("E",PhoneLogic.contactText("E",null));
        eq("+40 01",PhoneLogic.contactText("","+40 01"));
        eq("001",PhoneLogic.contactText("001","001"));
        eq("",PhoneLogic.contactText(null," "));
        long[] ids={42,17};
        eq(-1,PhoneLogic.preferredIndex(-1,0,i->ids[i]));
        eq(0,PhoneLogic.preferredIndex(-1,2,i->ids[i]));
        eq(1,PhoneLogic.preferredIndex(17,2,i->ids[i]));
        eq(0,PhoneLogic.preferredIndex(17,2,i->ids[1-i]));
        eq(0,PhoneLogic.preferredIndex(17,1,i->ids[i]));
        eq(0,PhoneLogic.preferredIndex(99,2,i->ids[i]));
        eq("",PhoneLogic.dialable(null));
        eq("",PhoneLogic.dialable(""));
        eq("+40123456789",PhoneLogic.dialable("+40 (123) 456-789"));
        eq("01234",PhoneLogic.dialable("01.23/4"));
        eq("123,45;6",PhoneLogic.dialable("123p45w6"));
        eq("123,45;6",PhoneLogic.dialable("123P45W6"));
        eq("*#06#",PhoneLogic.dialable("*#06#"));
        eq("",PhoneLogic.dialable("++40123"));
        eq("",PhoneLogic.dialable("123+456"));
        eq("",PhoneLogic.dialable("tel:123"));
        eq("",PhoneLogic.dialable("123?body=call"));
        eq("",PhoneLogic.dialable("123%0a456"));
        eq("",PhoneLogic.dialable("123@456"));
        eq("",PhoneLogic.dialable("1-800-CALL"));
        eq("",PhoneLogic.dialable("\uFF11\uFF12\uFF13"));
        StringBuilder longNumber=new StringBuilder();for(int i=0;i<128;i++)longNumber.append('1');
        eq(longNumber.toString(),PhoneLogic.dialable(longNumber.toString()));
        longNumber.append('1');eq("",PhoneLogic.dialable(longNumber.toString()));
        eq(false,PhoneLogic.hasNumber(null));
        eq(false,PhoneLogic.hasNumber("+"));
        eq(false,PhoneLogic.hasNumber("*#"));
        eq(true,PhoneLogic.hasNumber("+40123"));
        eq(true,PhoneLogic.serviceCode("*123#"));
        eq(false,PhoneLogic.serviceCode("+40123,45"));
        eq("00:00",PhoneLogic.duration(-1));
        eq("00:00",PhoneLogic.duration(0));
        eq("00:59",PhoneLogic.duration(59));
        eq("01:00",PhoneLogic.duration(60));
        eq("59:59",PhoneLogic.duration(3599));
        eq("1:00:00",PhoneLogic.duration(3600));
        eq("25:01:01",PhoneLogic.duration(90061));
        eq("+12025550144",PhoneLogic.historyNumber("+1 (202) 555-0144"));
        for(String invalid:new String[]{null,"","-1"," -2","-3","sip:a@b","123/4","123,45","123;45",
                "123p4","123w4","*123#","##21#","01+2","abc","+"})eq("",PhoneLogic.historyNumber(invalid));
        eq("Answered",PhoneLogic.callType(1));
        eq("Dialled",PhoneLogic.callType(2));
        eq("Missed calls",PhoneLogic.callType(3));
        eq("Voicemail",PhoneLogic.callType(4));
        eq("Rejected",PhoneLogic.callType(5));
        eq("Blocked",PhoneLogic.callType(6));
        eq("Calls",PhoneLogic.callType(999));
        CallActionTokens<Object> tokens=new CallActionTokens<>();
        // Distinct live Call identities must never share notification authority,
        // including the case where two call objects compare equal.
        Object first=new String("same-number"),second=new String("same-number");
        String a=tokens.issue(first),b=tokens.issue(second);
        eq(false,a.equals(b));
        eq(a,tokens.issue(first));
        eq(true,tokens.take("forged-token")==null);
        eq(true,tokens.take(null)==null);
        eq(true,tokens.take(a)==first);
        eq(true,tokens.take(a)==null);
        eq(true,tokens.take(b)==second);
        String stale=tokens.issue(first);tokens.forget(first);
        eq(true,tokens.take(stale)==null);
        String fresh=tokens.issue(second);tokens.clear();
        eq(true,tokens.take(fresh)==null);
        System.out.println("PASS: "+checks+" phone domain checks; no device or calls used");
    }
}
'''


def main():
    source_dir = Path(__file__).resolve().parents[1]
    with tempfile.TemporaryDirectory(prefix="sony-phone-domain-") as temp:
        out = Path(temp)
        harness = out / "PhoneDomainTest.java"
        harness.write_text(HARNESS, encoding="utf-8")
        subprocess.run(["javac", "-encoding", "UTF-8", "--release", "8", "-d", str(out), str(source_dir / "PhoneLogic.java"), str(source_dir / "CallActionTokens.java"), str(harness)], check=True)
        subprocess.run(["java", "-cp", str(out), "dev.k770.nativeui.phone.PhoneDomainTest"], check=True)


if __name__ == "__main__":
    main()
